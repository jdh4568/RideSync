package com.example.ridemate_api_test.feature.ride.data.repository

import com.example.ridemate_api_test.core.location.*
import com.example.ridemate_api_test.core.network.AuthenticatedSession
import com.example.ridemate_api_test.core.network.UnauthorizedRequest
import com.example.ridemate_api_test.core.websocket.*
import com.example.ridemate_api_test.feature.ride.data.remote.*
import com.example.ridemate_api_test.feature.ride.domain.model.*
import com.example.ridemate_api_test.feature.ride.domain.repository.RideRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

/** App-owned runtime. All commands and callbacks are serialized on the main scope. */
class RideRepositoryImpl(
    private val api: RideApi,
    private val session: AuthenticatedSession,
    private val socket: RideSocket,
    private val locations: RideLocationSource,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val ownerIsCurrent: (RideOwner) -> Boolean = { true },
    private val retryDelays: List<Long> = listOf(1_000, 2_000, 4_000),
    private val onFinished: (RideOwner) -> Unit = {},
    private val receivedAt: () -> Instant = Instant::now,
) : RideRepository {
    private val mutableState = MutableStateFlow(RideRuntime())
    override val state = mutableState.asStateFlow()
    private val mutableRecords = MutableStateFlow<List<RideRecordEntry>>(emptyList())
    override val records = mutableRecords.asStateFlow()
    private val mutableCompletion = MutableStateFlow<RideOwner?>(null)
    override val completion = mutableCompletion.asStateFlow()
    private val recordJobs = mutableMapOf<RideOwner, Job>()
    private var finishJob: Job? = null
    private var foreground = false
    private var generation = 0L
    private var socketGeneration = 0L
    private var locationGeneration = 0L
    private var connection: SocketConnection? = null
    private var connectJob: Job? = null
    private var retryJob: Job? = null
    private var infoJob: Job? = null
    private var clockJob: Job? = null
    private var stopLocation: (() -> Unit)? = null
    private var retries = 0
    private var measurement = RideMeasurement()

    private fun valid(ticket: Long): Boolean = ticket == generation && state.value.owner?.let(ownerIsCurrent) == true
    private fun running(): Boolean = foreground && state.value.owner?.let(ownerIsCurrent) == true && !state.value.finished &&
        state.value.connection != RideConnection.BLOCKED

    override fun bind(owner: RideOwner?) {
        mutableRecords.update { entries -> entries.filter { ownerIsCurrent(it.owner) } }
        recordJobs.keys.filterNot(ownerIsCurrent).toList().forEach { recordJobs.remove(it)?.cancel() }
        if (mutableCompletion.value?.let(ownerIsCurrent) == false) mutableCompletion.value = null
        if (owner == state.value.owner) return
        generation++
        finishJob?.cancel()
        finishJob = null
        stopSocket()
        stopMeasurement()
        infoJob?.cancel()
        infoJob = null
        retries = 0
        measurement = RideMeasurement()
        mutableState.value = RideRuntime(owner = owner, foreground = foreground, locationAccess = locations.access())
        if (owner != null && running()) {
            retryInfo()
            connect()
            refreshLocation()
        }
    }

    override fun setForeground(value: Boolean) {
        if (foreground == value) {
            if (value) refreshLocation()
            return
        }
        foreground = value
        mutableState.update { it.copy(foreground = value) }
        if (!value) {
            stopSocket()
            infoJob?.cancel()
            infoJob = null
            stopMeasurement()
            mutableState.update { it.copy(infoLoading = false, metrics = measurement.metrics,
                measurementInterrupted = it.measurementInterrupted || it.metrics.hasFix,
                connection = if (it.connection == RideConnection.BLOCKED) it.connection else RideConnection.DISCONNECTED) }
        } else if (running()) {
            retries = 0
            retryInfo()
            connect()
            refreshLocation()
        }
    }

    override fun retryInfo() {
        val owner = state.value.owner ?: return
        if (!running() || infoJob?.isActive == true) return
        val ticket = generation
        mutableState.update { it.copy(infoLoading = true, infoProblem = null) }
        infoJob = scope.launch {
            try {
                val result = session.authenticated { api.info(it, owner.destination.rideSessionId) }
                ensureActive()
                if (valid(ticket)) mutableState.update { it.copy(info = result, infoLoading = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (valid(ticket)) {
                    val problem = (failure as? RideFailure)?.problem ?: RideProblem.NETWORK
                    mutableState.update { it.copy(infoLoading = false, infoProblem = problem) }
                    if (problem in setOf(RideProblem.FORBIDDEN, RideProblem.NOT_FOUND)) block(problem)
                }
            }
        }
    }

    override fun retryConnection() {
        if (!running() || state.value.connection in setOf(RideConnection.CONNECTED, RideConnection.CONNECTING, RideConnection.RECONNECTING)) return
        retries = 0
        connect()
    }

    private fun connect() {
        if (!running()) return
        stopSocket()
        val owner = state.value.owner ?: return
        val ticket = generation
        val socketTicket = socketGeneration
        mutableState.update { it.copy(connection = if (retries == 0) RideConnection.CONNECTING else RideConnection.RECONNECTING,
            socketProblem = null) }
        connectJob = scope.launch {
            try {
                val handle = session.authenticated { token ->
                    socket.connect(token, owner.destination.rideSessionId) { event ->
                        scope.launch {
                            if (valid(ticket) && socketTicket == socketGeneration && running()) onSocketEvent(event)
                        }
                    }
                }
                if (valid(ticket) && socketTicket == socketGeneration && running()) connection = handle else handle.cancel()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (valid(ticket) && socketTicket == socketGeneration) disconnected(RideProblem.NETWORK) }
        }
    }

    private fun onSocketEvent(event: RideSocketEvent) {
        when (event) {
            RideSocketEvent.Open -> {
                mutableState.update { it.copy(connection = RideConnection.CONNECTED, socketProblem = null) }
                retryInfo()
            }
            is RideSocketEvent.Text -> when (val message = parseRideMessage(event.text)) {
                is RideMessage.Signal -> if (state.value.owner?.destination?.role == RideRole.MEMBER) {
                    val signal = RideSignal.entries.firstOrNull { it.name == message.value.signal }
                    if (signal != null) {
                        val at = receivedAt()
                        val elapsed = now()
                        mutableState.update {
                            val receipt = RideSignalReceipt((it.recentSignals.firstOrNull()?.sequence ?: 0) + 1,
                                signal, at, elapsed)
                            it.copy(lastSignal = message.value, recentSignals = (listOf(receipt) + it.recentSignals).take(5))
                        }
                    }
                }
                is RideMessage.Finished -> if (message.rideId == state.value.owner?.destination?.rideSessionId)
                    state.value.owner?.let(::confirmFinished)
                is RideMessage.Error -> when (message.code) {
                    "FORBIDDEN" -> block(RideProblem.FORBIDDEN)
                    "RIDE_SESSION_NOT_FOUND" -> block(RideProblem.NOT_FOUND)
                    "RIDE_NOT_ACTIVE" -> block(RideProblem.NOT_ACTIVE)
                    else -> mutableState.update { it.copy(socketProblem = RideProblem.SERVER_MESSAGE) }
                }
                null -> Unit
            }
            is RideSocketEvent.Failed -> when (event.httpStatus) {
                401 -> {
                    block(RideProblem.FORBIDDEN)
                    scope.launch { try { session.authenticated<Unit> { throw UnauthorizedRequest() } } catch (_: Exception) { } }
                }
                403 -> block(RideProblem.FORBIDDEN)
                else -> disconnected(RideProblem.NETWORK)
            }
            is RideSocketEvent.Closed -> if (event.code == 1008) block(RideProblem.SERVER_MESSAGE)
                else disconnected(RideProblem.NETWORK)
        }
    }

    private fun block(problem: RideProblem) {
        stopSocket()
        stopMeasurement()
        mutableState.update { it.copy(connection = RideConnection.BLOCKED, socketProblem = problem, metrics = measurement.metrics) }
    }

    override fun finish() {
        val owner = state.value.owner ?: return
        if (!ownerIsCurrent(owner) || !state.value.canFinish) return
        val ticket = generation
        mutableState.update { it.copy(finishBusy = true, finishProblem = null) }
        finishJob = scope.launch {
            try {
                session.authenticated { api.finish(it, owner.destination.rideSessionId) }
                ensureActive()
                if (valid(ticket)) confirmFinished(owner)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (valid(ticket) && !state.value.finished) {
                    val problem = (failure as? RideFailure)?.problem ?: RideProblem.NETWORK
                    mutableState.update { it.copy(finishBusy = false, finishProblem = problem,
                        finishUncertain = (failure as? RideFailure)?.uncertain ?: true) }
                    if (problem in setOf(RideProblem.FORBIDDEN, RideProblem.NOT_FOUND, RideProblem.NOT_ACTIVE)) block(problem)
                }
            }
        }
    }

    private fun confirmFinished(owner: RideOwner) {
        if (state.value.owner != owner || !ownerIsCurrent(owner) || state.value.finished) return
        val finalMetrics = measurement.metrics
        val interrupted = state.value.measurementInterrupted
        stopSocket()
        stopMeasurement()
        infoJob?.cancel()
        infoJob = null
        mutableState.update { it.copy(finished = true, finishBusy = false, finishUncertain = false,
            finishProblem = null, infoLoading = false, connection = RideConnection.IDLE,
            metrics = measurement.metrics, socketProblem = null, lastSignal = null, recentSignals = emptyList()) }
        if (records.value.none { it.owner == owner }) {
            val record = runCatching { RideRecord.from(finalMetrics) }.getOrNull()
            mutableRecords.update { it + RideRecordEntry(owner, record,
                if (record == null) RideRecordPhase.FAILED else RideRecordPhase.SAVING,
                finalMetrics.measuredMillis > 0, interrupted,
                if (record == null) RideProblem.INVALID_RECORD else null) }
            if (record != null) saveRecord(owner)
        }
        mutableCompletion.value = owner
        onFinished(owner)
    }

    private fun saveRecord(owner: RideOwner) {
        val entry = records.value.firstOrNull { it.owner == owner } ?: return
        val payload = entry.record ?: return
        if (!ownerIsCurrent(owner) || recordJobs[owner]?.isActive == true) return
        recordJobs[owner] = scope.launch {
            try {
                session.authenticated { api.saveRecord(it, owner.destination.rideSessionId, payload) }
                ensureActive()
                if (ownerIsCurrent(owner)) mutableRecords.update { entries -> entries.map {
                    if (it.owner == owner) it.copy(phase = RideRecordPhase.SAVED, problem = null) else it
                } }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (ownerIsCurrent(owner)) mutableRecords.update { entries -> entries.map {
                    if (it.owner == owner) it.copy(phase = RideRecordPhase.FAILED,
                        problem = (failure as? RideFailure)?.problem ?: RideProblem.NETWORK) else it
                } }
            }
        }
    }

    override fun retryRecord(rideId: Long) {
        val entry = records.value.firstOrNull { it.owner.destination.rideSessionId == rideId } ?: return
        if (!foreground || !ownerIsCurrent(entry.owner) || entry.phase != RideRecordPhase.FAILED || entry.record == null ||
            entry.problem in setOf(RideProblem.INVALID_RECORD, RideProblem.FORBIDDEN, RideProblem.NOT_FOUND)) return
        mutableRecords.update { entries -> entries.map { if (it.owner == entry.owner) it.copy(phase = RideRecordPhase.SAVING, problem = null) else it } }
        saveRecord(entry.owner)
    }

    override fun consumeCompletion(owner: RideOwner) {
        if (completion.value == owner) mutableCompletion.value = null
    }

    private fun disconnected(problem: RideProblem) {
        stopSocket()
        mutableState.update { it.copy(connection = RideConnection.DISCONNECTED, socketProblem = problem) }
        if (!running() || retries >= retryDelays.size) return
        val wait = retryDelays[retries++]
        val ticket = generation
        retryJob = scope.launch { delay(wait); if (valid(ticket) && running()) connect() }
    }

    private fun stopSocket() {
        socketGeneration++
        retryJob?.cancel()
        retryJob = null
        connectJob?.cancel()
        connectJob = null
        connection?.cancel()
        connection = null
    }

    override fun sendSignal(signal: RideSignal): Boolean {
        if (!running() || !state.value.canSend) return false
        val sent = try { connection?.send("""{"type":"RIDE_SIGNAL","signal":"${signal.name}"}""") == true }
            catch (_: Exception) { false }
        if (!sent) disconnected(RideProblem.SEND_FAILED)
        else mutableState.update { it.copy(socketProblem = null) }
        return sent
    }

    override fun refreshLocation() {
        stopMeasurement()
        mutableState.update { it.copy(locationAccess = locations.access(), metrics = measurement.metrics) }
        if (!running()) return
        val ticket = generation
        val locationTicket = locationGeneration
        stopLocation = locations.start(onFix = { fix ->
            if (valid(ticket) && locationTicket == locationGeneration && running() && state.value.locationAccess == LocationAccess.PRECISE) {
                if (measurement.add(fix, now())) mutableState.update { it.copy(metrics = measurement.metrics) }
            }
        }, onAccess = { access ->
            if (valid(ticket) && locationTicket == locationGeneration && running()) {
                if (access != LocationAccess.PRECISE) measurement.pause()
                mutableState.update { it.copy(locationAccess = access, metrics = measurement.metrics,
                    measurementInterrupted = it.measurementInterrupted || access != LocationAccess.PRECISE && it.metrics.hasFix) }
            }
        })
        clockJob = scope.launch {
            while (isActive && valid(ticket) && running()) {
                delay(1_000)
                val hadSpeed = measurement.metrics.speedKmh != null
                measurement.expire(now())
                mutableState.update { it.copy(metrics = measurement.metrics,
                    measurementInterrupted = it.measurementInterrupted || hadSpeed && measurement.metrics.speedKmh == null) }
            }
        }
    }

    private fun stopMeasurement() {
        locationGeneration++
        stopLocation?.invoke()
        stopLocation = null
        clockJob?.cancel()
        clockJob = null
        measurement.pause()
    }
}
