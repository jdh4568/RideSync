package com.example.ridemate_api_test

import com.example.ridemate_api_test.core.location.*
import com.example.ridemate_api_test.core.network.*
import com.example.ridemate_api_test.core.websocket.*
import com.example.ridemate_api_test.feature.ride.data.remote.*
import com.example.ridemate_api_test.feature.ride.data.repository.RideRepositoryImpl
import com.example.ridemate_api_test.feature.ride.domain.model.*
import com.example.ridemate_api_test.feature.ride.presentation.RideViewModel
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class RideRuntimeContractTest {
    private class Session : AuthenticatedSession {
        var expired = false
        override suspend fun <T> authenticated(request: suspend (String) -> T): T = try { request("fixture-token") }
            catch (e: UnauthorizedRequest) { expired = true; throw e }
    }
    private class Socket : RideSocket {
        inner class Link(val callback: (RideSocketEvent) -> Unit) : SocketConnection {
            var cancelled = false
            override fun cancel() { cancelled = true }
            override fun send(text: String): Boolean { if (!accept) return false; sent += text; return true }
        }
        val links = mutableListOf<Link>()
        val sent = mutableListOf<String>()
        var accept = true
        override fun connect(token: String, rideId: Long, onEvent: (RideSocketEvent) -> Unit): SocketConnection {
            assertEquals("fixture-token", token)
            assertTrue(rideId > 0)
            return Link(onEvent).also { links += it }
        }
    }
    private class Locations : RideLocationSource {
        var status = LocationAccess.PRECISE
        var stopped = 0
        val fixes = mutableListOf<(RideLocationFix) -> Unit>()
        val accesses = mutableListOf<(LocationAccess) -> Unit>()
        override fun access() = status
        override fun start(onFix: (RideLocationFix) -> Unit, onAccess: (LocationAccess) -> Unit): () -> Unit {
            fixes += onFix; accesses += onAccess; onAccess(status)
            return { stopped++ }
        }
    }
    private class Fixture(val scope: CoroutineScope, val retries: List<Long> = emptyList()) {
        val session = Session()
        val socket = Socket()
        val locations = Locations()
        var clock = 0L
        var wallClock = Instant.parse("2026-11-25T00:32:00Z")
        var gets = 0
        var api: suspend () -> RideInfo = { RideInfo("실제 그룹", 2) }
        var authenticated = true
        var finishes = 0
        var completed = 0
        val puts = mutableListOf<Pair<Long, RideRecord>>()
        var finishApi: suspend () -> Unit = {}
        var recordApi: suspend (Long, RideRecord) -> Unit = { _, _ -> }
        var afterFinish: (RideOwner) -> Unit = {}
        val owner = RideOwner(1, 1, RideDestination(10, 2, RideRole.LEADER))
        val repository = RideRepositoryImpl(object : RideApi {
            override suspend fun info(token: String, rideId: Long): RideInfo { gets++; return api() }
            override suspend fun finish(token: String, rideId: Long) { finishes++; finishApi() }
            override suspend fun saveRecord(token: String, rideId: Long, record: RideRecord) {
                puts += rideId to record; recordApi(rideId, record)
            }
        }, session, socket, locations, scope, now = { clock }, retryDelays = retries,
            ownerIsCurrent = { authenticated }, onFinished = { completed++; afterFinish(it) }, receivedAt = { wallClock })
        val model = RideViewModel(testScope = scope, now = { clock }, repository = repository)
        fun start(role: RideRole = RideRole.LEADER) {
            repository.setForeground(true)
            repository.bind(owner.copy(destination = owner.destination.copy(role = role)))
            socket.links.last().callback(RideSocketEvent.Open)
        }
        fun text(text: String) = socket.links.last().callback(RideSocketEvent.Text(text))
        fun signal(signal: String) = text("""{"type":"RIDE_SIGNAL","senderId":1,"signal":"$signal"}""")
        fun fix(at: Long, meters: Double) {
            clock = at
            locations.fixes.last()(RideLocationFix(0.0, meters / 111194.9266, at, 2.0, 5.0))
        }
    }
    private fun scenario(retries: List<Long> = emptyList(), block: suspend Fixture.() -> Unit) = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val f = Fixture(scope, retries)
        try { f.block() } finally { f.repository.bind(null); scope.cancel() }
    }

    @Test fun bindIsIdempotentAndEveryControlSendsOneExactMessageAndBlinksOnlyOnQueueAcceptance() = scenario {
        start()
        val count = gets
        repository.bind(owner)
        assertEquals(1, socket.links.size)
        assertEquals(count, gets)
        assertEquals("실제 그룹", model.uiState.value.groupName)
        for (signal in RideSignal.entries) model.onSignalPressed(signal)
        assertEquals(8, socket.sent.size)
        assertEquals(RideSignal.entries.map { it.name }, socket.sent.map { JSONObject(it).getString("signal") })
        assertTrue(socket.sent.all { JSONObject(it).getString("type") == "RIDE_SIGNAL" })
        assertEquals(RideSignal.entries.toSet(), model.uiState.value.highlightedSignals)
        assertTrue(model.uiState.value.finishEnabled)
    }

    @Test fun failedQueueDoesNotBlinkAndOfflinePressesAreNotReplayed() = scenario {
        start()
        socket.accept = false
        model.onSignalPressed(RideSignal.STOP)
        assertTrue(model.uiState.value.highlightedSignals.isEmpty())
        assertEquals(RideProblem.SEND_FAILED, repository.state.value.socketProblem)
        model.onSignalPressed(RideSignal.LEFT)
        assertTrue(socket.sent.isEmpty())
        repository.retryConnection()
        socket.links.last().callback(RideSocketEvent.Open)
        assertTrue(socket.sent.isEmpty())
    }

    @Test fun memberReceivesLatestSignalButCannotTransmitOrFinishAndWrongFinishedIdIsIgnored() = scenario {
        start(RideRole.MEMBER)
        assertFalse(repository.sendSignal(RideSignal.LEFT))
        text("""{"type":"RIDE_SIGNAL","senderId":1,"signal":"LEFT"}""")
        text("""{"type":"RIDE_SIGNAL","senderId":1,"signal":"STOP"}""")
        assertEquals("STOP", repository.state.value.lastSignal?.signal)
        text("""{"type":"RIDE_FINISHED","rideSessionId":99}""")
        assertFalse(repository.state.value.finished)
        text("""{"type":"RIDE_FINISHED","rideSessionId":10}""")
        assertTrue(repository.state.value.finished)
        assertTrue(socket.links.last().cancelled)
        assertFalse(model.uiState.value.finishEnabled)
    }

    @Test fun followerKeepsFiveReceiptsIncludingRepeatedSignalsAndUsesArrivalOrderEvenIfWallClockChanges() = scenario {
        start(RideRole.MEMBER)
        model.setRideScreenActive(true)
        val sent = listOf("LEFT", "RIGHT", "STOP", "SLOW", "ROAD_HAZARD", "STOP", "STOP")
        sent.forEachIndexed { index, kind ->
            clock = index * 10L
            if (index == 6) wallClock = wallClock.minusSeconds(120)
            signal(kind)
        }
        val history = repository.state.value.recentSignals
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), history.map { it.sequence })
        assertEquals(sent.takeLast(5).reversed(), history.map { it.signal.name })
        assertEquals(listOf(60L, 50L, 40L, 30L, 20L), history.map { it.elapsedMillis })
        assertEquals(wallClock, history.first().receivedAt)
        assertTrue(history.first().receivedAt < history[1].receivedAt)
        assertEquals(history.map { it.signal }, model.uiState.value.follower.recentSignals.map { it.signal })
        assertEquals(history.map { it.receivedAt }, model.uiState.value.follower.recentSignals.map { it.receivedAt })
        assertTrue(model.uiState.value.follower.signalHighlighted)
        assertTrue(socket.sent.isEmpty())
        assertEquals(0, finishes)
    }

    @Test fun followerDisplaysAllEightKindsButIgnoresLeaderChangeAndMalformedMessages() = scenario {
        start(RideRole.MEMBER)
        model.setRideScreenActive(true)
        for (kind in RideSignal.entries) {
            signal(kind.name)
            assertEquals(kind, model.uiState.value.follower.recentSignals.first().signal)
        }
        val before = repository.state.value
        for (invalid in listOf(
            """{"type":"RIDE_SIGNAL","senderId":1,"signal":"LEADER_CHANGE"}""",
            """{"type":"RIDE_SIGNAL","senderId":1,"signal":"UNKNOWN"}""",
            """{"type":"RIDE_SIGNAL","senderId":0,"signal":"LEFT"}""",
            """{"type":"RIDE_SIGNAL","senderId":"1","signal":"LEFT"}""", "{")) text(invalid)
        assertEquals(before, repository.state.value)
        repository.bind(owner)
        signal("LEFT") // Leader cannot acquire follower display history.
        assertTrue(repository.state.value.recentSignals.isEmpty())
    }

    @Test fun newReceiveImmediatelyReplacesEvenSameSignalAndRestartsItsPhase() = scenario {
        start(RideRole.MEMBER)
        model.setRideScreenActive(true)
        signal("LEFT")
        assertTrue(model.uiState.value.follower.signalHighlighted)
        clock = 350
        withTimeout(2000) { while (model.uiState.value.follower.signalHighlighted) delay(10) }
        signal("STOP")
        assertEquals(RideSignal.STOP, model.uiState.value.follower.recentSignals.first().signal)
        assertTrue(model.uiState.value.follower.signalHighlighted)
        clock = 650
        withTimeout(2000) { while (model.uiState.value.follower.signalHighlighted) delay(10) }
        signal("STOP")
        assertEquals(3L, repository.state.value.recentSignals.first().sequence)
        assertTrue(model.uiState.value.follower.signalHighlighted)
        clock = 2450
        withTimeout(2000) { while (model.uiState.value.follower.signalHighlighted) delay(10) }
        assertEquals(RideSignal.STOP, model.uiState.value.follower.recentSignals.first().signal)
    }

    @Test fun followerScreenExitBackgroundReconnectFinishAndOwnerChangeRespectHistoryAndEffectLifetime() = scenario {
        start(RideRole.MEMBER)
        model.setRideScreenActive(true)
        signal("LEFT")
        assertTrue(model.uiState.value.follower.signalHighlighted)
        model.setRideScreenActive(false)
        assertFalse(model.uiState.value.follower.signalHighlighted)
        signal("STOP") // Main is still foreground: keep history without effects.
        assertEquals(2, model.uiState.value.follower.recentSignals.size)
        assertFalse(model.uiState.value.follower.signalHighlighted)
        model.setRideScreenActive(true)
        assertFalse(model.uiState.value.follower.signalHighlighted)
        signal("RIGHT")
        assertTrue(model.uiState.value.follower.signalHighlighted)
        val old = socket.links.last()
        repository.setForeground(false)
        assertFalse(model.uiState.value.follower.signalHighlighted)
        old.callback(RideSocketEvent.Text("""{"type":"RIDE_SIGNAL","senderId":1,"signal":"SLOW"}"""))
        repository.setForeground(true)
        socket.links.last().callback(RideSocketEvent.Open)
        assertEquals(3, repository.state.value.recentSignals.size)
        assertFalse(model.uiState.value.follower.signalHighlighted)
        signal("SLOW")
        assertTrue(model.uiState.value.follower.signalHighlighted)
        socket.links.last().callback(RideSocketEvent.Closed(1000))
        assertFalse(repository.state.value.finished)
        assertEquals(4, repository.state.value.recentSignals.size)
        repository.retryConnection()
        socket.links.last().callback(RideSocketEvent.Open)
        text("""{"type":"RIDE_FINISHED","rideSessionId":10}""")
        assertFalse(model.uiState.value.follower.signalHighlighted)
        assertTrue(model.uiState.value.follower.recentSignals.isEmpty())
        assertTrue(repository.state.value.recentSignals.isEmpty())
        assertEquals(1, puts.size)
        val finishedLink = socket.links.last()
        repository.bind(owner.copy(destination = RideDestination(11, 2, RideRole.MEMBER)))
        finishedLink.callback(RideSocketEvent.Text("""{"type":"RIDE_SIGNAL","senderId":1,"signal":"LEFT"}"""))
        assertTrue(repository.state.value.recentSignals.isEmpty())
        signal("LEFT")
        assertEquals(1L, repository.state.value.recentSignals.first().sequence)
        repository.bind(null)
        assertTrue(model.uiState.value.follower.recentSignals.isEmpty())
        assertFalse(model.uiState.value.follower.signalHighlighted)
    }

    @Test fun backgroundStopsResourcesAndResumePreservesTotalsWithoutBridgingAndRejectsOldCallbacks() = scenario {
        start()
        fix(0, 0.0); fix(1000, 5.0)
        val oldSocket = socket.links.last()
        val oldFix = locations.fixes.last()
        repository.setForeground(false)
        assertTrue(oldSocket.cancelled)
        assertNull(repository.state.value.metrics.speedKmh)
        assertFalse(repository.sendSignal(RideSignal.LEFT))
        clock = 6000
        repository.setForeground(true)
        socket.links.last().callback(RideSocketEvent.Open)
        oldSocket.callback(RideSocketEvent.Text("""{"type":"RIDE_FINISHED","rideSessionId":10}"""))
        oldFix(RideLocationFix(0.0, 0.1, 6000, 2.0, 5.0))
        fix(6000, 100.0)
        assertFalse(repository.state.value.finished)
        assertEquals(0.005, repository.state.value.metrics.distanceKm, 0.00001)
        assertTrue(repository.state.value.measurementInterrupted)
    }

    @Test fun logoutClearsOwnerMetricsAndIgnoresLateSocketAndLocationCallbacks() = scenario {
        start()
        fix(0, 0.0)
        val old = socket.links.last()
        val oldFix = locations.fixes.last()
        repository.bind(null)
        old.callback(RideSocketEvent.Open)
        old.callback(RideSocketEvent.Failed(401))
        oldFix(RideLocationFix(0.0, 0.0, 1000, 2.0, 5.0))
        assertNull(repository.state.value.owner)
        assertFalse(repository.state.value.metrics.hasFix)
        assertFalse(session.expired)
    }

    @Test fun permissionIsIndependentOfSignalConnectionAndProviderChangesPreserveTotals() = scenario {
        locations.status = LocationAccess.APPROXIMATE
        start()
        assertEquals(LocationAccess.APPROXIMATE, repository.state.value.locationAccess)
        assertTrue(repository.sendSignal(RideSignal.LEFT))
        locations.status = LocationAccess.PRECISE
        repository.refreshLocation()
        fix(0, 0.0); fix(1000, 5.0)
        locations.accesses.last()(LocationAccess.DISABLED)
        assertNull(repository.state.value.metrics.speedKmh)
        locations.accesses.last()(LocationAccess.PRECISE)
        fix(2000, 50.0)
        assertEquals(0.005, repository.state.value.metrics.distanceKm, 0.00001)
    }

    @Test fun terminalErrorsDoNotPretendToBeFinishedAndSocket401UsesExistingAuthBoundary() = scenario {
        start()
        text("""{"type":"ERROR","code":"RIDE_NOT_ACTIVE","message":"not active"}""")
        assertEquals(RideConnection.BLOCKED, repository.state.value.connection)
        assertFalse(repository.state.value.finished)
        assertFalse(repository.sendSignal(RideSignal.LEFT))
        repository.bind(null)
        start()
        socket.links.last().callback(RideSocketEvent.Failed(401))
        assertTrue(session.expired)
    }

    @Test fun malformedMessagesDoNotChangeTheRideAndGeneralErrorsAreNotAttachedToASpecificSignal() = scenario {
        start()
        for (bad in listOf("not json", "[]", """{"type":"RIDE_FINISHED","rideSessionId":"10"}""",
            """{"type":"RIDE_FINISHED","rideSessionId":10} garbage""", """{"type":"unknown"}""")) text(bad)
        assertFalse(repository.state.value.finished)
        assertEquals(RideConnection.CONNECTED, repository.state.value.connection)
        text("""{"type":"ERROR","code":"INVALID_MESSAGE"}""")
        assertEquals(RideProblem.SERVER_MESSAGE, repository.state.value.socketProblem)
    }

    @Test fun automaticReconnectBudgetIsFiniteAndManualRetryDoesNotReplaySignals() = scenario(listOf(1, 1, 1)) {
        start()
        repeat(3) { index ->
            socket.links.last().callback(RideSocketEvent.Failed())
            withTimeout(1000) { while (socket.links.size < index + 2) delay(1) }
        }
        socket.links.last().callback(RideSocketEvent.Failed())
        delay(30)
        assertEquals(4, socket.links.size)
        assertEquals(RideConnection.DISCONNECTED, repository.state.value.connection)
        repository.retryConnection()
        assertEquals(5, socket.links.size)
        assertTrue(socket.sent.isEmpty())
    }

    @Test fun failedInfoRemainsAnErrorAndCanBeRetriedWithoutDuplicatingTheSocket() = scenario {
        api = { throw RideFailure(RideProblem.NETWORK) }
        start()
        assertNull(model.uiState.value.groupName)
        assertEquals(RideProblem.NETWORK, repository.state.value.infoProblem)
        api = { RideInfo("복구", 3) }
        repository.retryInfo()
        assertEquals("복구", model.uiState.value.groupName)
        assertEquals(1, socket.links.size)
    }

    @Test fun confirmedRestFreezesOwnRecordAndCompletionSurvivesActiveRideCleanup() = scenario {
        start()
        fix(0, 0.0); fix(1000, 6.0)
        val oldFix = locations.fixes.last()
        afterFinish = { repository.bind(null) }
        repository.finish()
        assertNull(repository.state.value.owner)
        assertEquals(owner, repository.completion.value)
        val record = repository.records.value.single()
        assertEquals(RideRecordPhase.SAVED, record.phase)
        assertEquals("0.01", record.record?.distance?.toPlainString())
        assertEquals("21.60", record.record?.averageSpeed?.toPlainString())
        assertEquals(1, puts.size)
        oldFix(RideLocationFix(0.0, 1.0, 2000, 2.0, 5.0))
        assertEquals(record, repository.records.value.single())
        repository.consumeCompletion(owner)
        assertNull(repository.completion.value)
    }

    @Test fun finishConfirmationIsRequiredAndPendingFinishBlocksDuplicateRequestsAndSignals() = scenario {
        start()
        val gate = CompletableDeferred<Unit>()
        finishApi = { gate.await() }
        model.requestFinish(); model.dismissFinish()
        assertEquals(0, finishes)
        model.requestFinish(); model.confirmFinish()
        repository.finish()
        assertEquals(1, finishes)
        assertTrue(repository.state.value.finishBusy)
        assertFalse(repository.sendSignal(RideSignal.LEFT))
        gate.complete(Unit)
        assertTrue(repository.state.value.finished)
        assertEquals(1, completed)
    }

    @Test fun notificationWinsOverLateRestFailureAndDuplicateTerminalEventsSaveOnlyOnce() = scenario {
        start()
        val gate = CompletableDeferred<Unit>()
        finishApi = { gate.await(); throw RideFailure(RideProblem.NETWORK, true) }
        repository.finish()
        val callback = socket.links.last().callback
        callback(RideSocketEvent.Text("""{"type":"RIDE_FINISHED","rideSessionId":10}"""))
        gate.complete(Unit)
        callback(RideSocketEvent.Text("""{"type":"RIDE_FINISHED","rideSessionId":10}"""))
        callback(RideSocketEvent.Closed(1000))
        assertTrue(repository.state.value.finished)
        assertNull(repository.state.value.finishProblem)
        assertEquals(1, puts.size)
        assertEquals(1, completed)
    }

    @Test fun uncertainFinishNeverSavesOrNavigatesUntilExplicitIdempotentRecheckSucceeds() = scenario {
        start()
        finishApi = { throw RideFailure(RideProblem.INVALID_RESPONSE, true) }
        repository.finish()
        assertFalse(repository.state.value.finished)
        assertTrue(repository.state.value.finishUncertain)
        assertFalse(repository.sendSignal(RideSignal.STOP))
        assertTrue(puts.isEmpty())
        assertNull(repository.completion.value)
        finishApi = {}
        repository.finish()
        assertEquals(2, finishes)
        assertTrue(repository.state.value.finished)
        assertEquals(1, puts.size)
    }

    @Test fun forbiddenAndMissingFinishNeverBecomeSuccessfulTermination() = scenario {
        for (problem in listOf(RideProblem.FORBIDDEN, RideProblem.NOT_FOUND, RideProblem.NOT_ACTIVE)) {
            repository.bind(null); start()
            finishApi = { throw RideFailure(problem) }
            repository.finish()
            assertFalse(repository.state.value.finished)
            assertNull(repository.completion.value)
            assertTrue(puts.isEmpty())
            assertFalse(repository.state.value.canFinish)
        }
    }

    @Test fun memberOnlySavesItsOwnRecordAfterAnExactFinishedNotificationAndNoFixUsesZero() = scenario {
        start(RideRole.MEMBER)
        repository.finish()
        assertEquals(0, finishes)
        text("""{"type":"RIDE_FINISHED","rideSessionId":10}""")
        val entry = repository.records.value.single()
        assertEquals(RideRole.MEMBER, entry.owner.destination.role)
        assertEquals("0.00", entry.record?.distance?.toPlainString())
        assertEquals("0.00", entry.record?.averageSpeed?.toPlainString())
        assertFalse(entry.measured)
        assertEquals(1, completed)
    }

    @Test fun failedRecordDoesNotUndoCompletionAndManualRetryReusesTheFrozenPayload() = scenario {
        start(); fix(0, 0.0); fix(1000, 6.0)
        recordApi = { _, _ -> throw RideFailure(RideProblem.NETWORK, true) }
        afterFinish = { repository.bind(null) }
        repository.finish()
        assertNotNull(repository.completion.value)
        assertEquals(RideRecordPhase.FAILED, repository.records.value.single().phase)
        val gate = CompletableDeferred<Unit>()
        recordApi = { _, _ -> gate.await() }
        repository.retryRecord(10); repository.retryRecord(10)
        assertEquals(2, puts.size)
        assertEquals(puts.first(), puts.last())
        gate.complete(Unit)
        assertEquals(RideRecordPhase.SAVED, repository.records.value.single().phase)
    }

    @Test fun logoutDuringRecordSaveDropsSessionDataAndLateResultsCannotRestoreIt() = scenario {
        start()
        val gate = CompletableDeferred<Unit>()
        recordApi = { _, _ -> gate.await() }
        repository.finish()
        authenticated = false
        repository.bind(null)
        gate.complete(Unit)
        assertTrue(repository.records.value.isEmpty())
        assertNull(repository.completion.value)
        repository.retryRecord(10)
        assertEquals(1, puts.size)
    }

    @Test fun anotherRideDoesNotOverwriteOrResendAnEarlierFailedRecord() = scenario {
        start()
        recordApi = { id, _ -> if (id == 10L) throw RideFailure(RideProblem.NETWORK) }
        afterFinish = { repository.bind(null) }
        repository.finish()
        repository.consumeCompletion(owner)
        repository.bind(owner.copy(destination = owner.destination.copy(rideSessionId = 11)))
        socket.links.last().callback(RideSocketEvent.Open)
        fix(0, 0.0); fix(1000, 6.0)
        repository.finish()
        assertEquals(listOf(10L, 11L), repository.records.value.map { it.owner.destination.rideSessionId })
        assertEquals(RideRecordPhase.FAILED, repository.records.value.first().phase)
        assertEquals(RideRecordPhase.SAVED, repository.records.value.last().phase)
        assertEquals(2, puts.size)
    }
}
