package com.example.ridemate_api_test.feature.home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridemate_api_test.feature.auth.domain.model.AuthPhase
import com.example.ridemate_api_test.feature.auth.domain.model.AuthState
import com.example.ridemate_api_test.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import com.example.ridemate_api_test.feature.home.domain.model.*
import com.example.ridemate_api_test.feature.home.domain.repository.HomeRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.DateTimeFormatter

/** Observes the app-owned session; never creates a connection or repeats login. */
class HomeViewModel(
    private val repository: AuthRepository,
    private val homeRepository: HomeRepository,
    private val testScope: CoroutineScope? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState().withSession(repository.state.value))
    val uiState = mutableState.asStateFlow()
    private val scope get() = testScope ?: viewModelScope
    private var active = false
    private var generation = 0L
    private var loadJob: Job? = null
    private var userId = repository.state.value.user?.id
    private var enteredSession = repository.state.value.enteredSession

    init {
        (testScope ?: viewModelScope).launch {
            repository.state.collect { auth ->
                val changedUser = userId != auth.user?.id
                val newlyEntered = !enteredSession && auth.enteredSession
                enteredSession = auth.enteredSession
                userId = auth.user?.id
                if (!auth.enteredSession || changedUser) {
                    generation++
                    loadJob?.cancel()
                    loadJob = null
                }
                mutableState.update { current ->
                    val base = if (!auth.enteredSession || changedUser) HomeUiState() else current
                    base.withSession(auth)
                }
                if (active && auth.enteredSession && (changedUser || newlyEntered)) load()
            }
        }
    }

    fun enter() {
        if (active) return
        active = true
        load()
    }

    fun leave() {
        active = false
        generation++
        loadJob?.cancel()
        loadJob = null
        mutableState.update { it.copy(loading = false) }
    }

    fun retryData() {
        if (uiState.value.dataProblem != null) load()
    }

    private fun load() {
        val auth = repository.state.value
        if (!active || !auth.enteredSession || auth.user == null || loadJob?.isActive == true) return
        val ticket = ++generation
        val owner = auth.user.id
        mutableState.update { it.copy(loading = true, dataProblem = null) }
        loadJob = scope.launch {
            fun current() = active && generation == ticket && repository.state.value.enteredSession &&
                repository.state.value.user?.id == owner
            try {
                val data = homeRepository.home()
                ensureActive()
                if (current()) mutableState.update { it.copy(
                    statistics = HomeStatistics(data.totalDistance.display(), data.averageSpeed.display(),
                        data.totalRides, data.lastRideDate?.format(DATE) ?: "—"),
                    recentRides = data.recentRides.map { ride -> HomeRecentRide(ride.groupName,
                        ride.startedAt?.toLocalDate()?.format(DATE) ?: "—", ride.distance?.display()) },
                    loading = false, dataProblem = null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                ensureActive()
                if (current()) mutableState.update { it.copy(loading = false,
                    dataProblem = (failure as? HomeFailure)?.problem ?: HomeProblem.NETWORK) }
            }
        }
    }

    fun showNotice(notice: HomeNotice) {
        if (!repository.state.value.enteredSession) return
        mutableState.update { if (it.notice == null) it.copy(notice = notice) else it }
    }

    fun dismissNotice() {
        mutableState.update { it.copy(notice = null) }
    }

    fun retryConnection() {
        val auth = repository.state.value
        if (auth.enteredSession && auth.phase == AuthPhase.DISCONNECTED) repository.retryConnection()
    }

    fun logout() {
        dismissNotice()
        if (repository.state.value.enteredSession) repository.logout()
    }
}

private val DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd")
private fun BigDecimal.display(): String = setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun HomeUiState.withSession(auth: AuthState): HomeUiState {
    val status = if (!auth.enteredSession) null else when (auth.phase) {
        AuthPhase.CONNECTED -> HomeConnectionStatus.CONNECTED
        AuthPhase.CONNECTING, AuthPhase.RECONNECTING -> HomeConnectionStatus.RECONNECTING
        AuthPhase.DISCONNECTED -> HomeConnectionStatus.DISCONNECTED
        else -> null
    }
    return copy(connectionStatus = status, connectionProblem = auth.problem.takeIf { status != null })
}
