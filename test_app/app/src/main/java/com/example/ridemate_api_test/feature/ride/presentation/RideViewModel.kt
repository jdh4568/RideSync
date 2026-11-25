package com.example.ridemate_api_test.feature.ride.presentation

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.domain.model.RideOwner
import com.example.ridemate_api_test.feature.ride.domain.model.RideRole
import com.example.ridemate_api_test.feature.ride.presentation.follower.FollowerRideUiState
import com.example.ridemate_api_test.feature.ride.presentation.follower.FollowerSignalUi
import com.example.ridemate_api_test.feature.ride.domain.repository.RideRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Presentation observes the app-owned ride runtime; leaving the screen only clears effects. */
class RideViewModel(
    testScope: CoroutineScope? = null,
    initialState: RideUiState = RideUiState(),
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val repository: RideRepository? = null,
) : ViewModel() {
    private val scope = testScope ?: viewModelScope
    private val mutableState = MutableStateFlow(initialState)
    val uiState = mutableState.asStateFlow()
    private val feedback = SignalFeedback()
    private var feedbackJob: Job? = null
    private val followerFeedback = FollowerSignalFeedback()
    private var followerFeedbackJob: Job? = null
    private var rideScreenActive = false
    private var observedFollowerSequence = 0L

    init {
        repository?.let { repo ->
            scope.launch {
                var owner = repo.state.value.owner
                repo.state.collect { runtime ->
                    if (owner != runtime.owner || !runtime.foreground || runtime.finished) clearTransientFeedback()
                    if (owner != runtime.owner || runtime.finished) {
                        observedFollowerSequence = 0L
                        mutableState.update { it.copy(follower = FollowerRideUiState()) }
                    }
                    owner = runtime.owner
                    mutableState.update { it.copy(groupName = runtime.info?.groupName,
                        participantCount = runtime.info?.participantCount,
                        speedKmh = runtime.metrics.speedKmh,
                        distanceKm = runtime.metrics.distanceKm.takeIf { runtime.metrics.hasFix },
                        signalControlsEnabled = runtime.canSend, finishEnabled = runtime.canFinish, runtime = runtime,
                        follower = it.follower.copy(recentSignals = runtime.recentSignals.map { receipt ->
                            FollowerSignalUi(receipt.signal, receipt.receivedAt)
                        })) }
                    val latest = runtime.recentSignals.firstOrNull()
                    if (latest != null && latest.sequence != observedFollowerSequence) {
                        observedFollowerSequence = latest.sequence
                        if (rideScreenActive && runtime.foreground && !runtime.finished &&
                            runtime.owner?.destination?.role == RideRole.MEMBER) {
                            followerFeedbackJob?.cancel()
                            followerFeedback.receive(latest.elapsedMillis)
                            updateFollowerFeedback()
                            followerFeedbackJob = scope.launch {
                                while (isActive && followerFeedback.isRunning) {
                                    delay(30)
                                    updateFollowerFeedback()
                                }
                            }
                        }
                    }
                }
            }
            scope.launch { repo.records.collect { entries -> mutableState.update { it.copy(records = entries) } } }
            scope.launch { repo.completion.collect { owner -> mutableState.update { it.copy(completion = owner) } } }
        }
    }

    fun onSignalPressed(signal: RideSignal) {
        if (!uiState.value.signalControlsEnabled || uiState.value.finishConfirmationVisible) return
        if (repository != null && !repository.sendSignal(signal)) return
        feedback.press(signal, now())
        updateFeedback()
        if (feedbackJob?.isActive == true) return
        feedbackJob = scope.launch {
            while (isActive && feedback.isRunning) {
                delay(30)
                updateFeedback()
            }
        }
    }

    private fun updateFeedback() {
        val highlighted = feedback.advance(now())
        mutableState.update { it.copy(highlightedSignals = highlighted) }
    }

    private fun updateFollowerFeedback() {
        val highlighted = followerFeedback.advance(now())
        mutableState.update { it.copy(follower = it.follower.copy(signalHighlighted = highlighted)) }
    }

    /** Re-entry shows history without replaying signals received while this screen was absent. */
    fun setRideScreenActive(active: Boolean) {
        if (rideScreenActive == active) return
        rideScreenActive = active
        observedFollowerSequence = repository?.state?.value?.recentSignals?.firstOrNull()?.sequence ?: 0L
        if (!active) clearTransientFeedback()
    }

    fun requestFinish() {
        if (uiState.value.finishEnabled) mutableState.update { it.copy(finishConfirmationVisible = true) }
    }

    fun dismissFinish() { mutableState.update { it.copy(finishConfirmationVisible = false) } }
    fun confirmFinish() {
        if (!uiState.value.finishConfirmationVisible || !uiState.value.finishEnabled) return
        dismissFinish()
        repository?.finish()
    }
    fun consumeCompletion(owner: RideOwner) { repository?.consumeCompletion(owner) }
    fun retryRecord(rideId: Long) { repository?.retryRecord(rideId) }
    fun retryInfo() { repository?.retryInfo() }
    fun retryConnection() { repository?.retryConnection() }
    fun refreshLocation() { repository?.refreshLocation() }

    fun toggleFollowerVoice() {
        if (canChangeFollowerSettings()) mutableState.update {
            it.copy(follower = it.follower.copy(voiceEnabled = !it.follower.voiceEnabled))
        }
    }

    fun toggleFollowerVibration() {
        if (canChangeFollowerSettings()) mutableState.update {
            it.copy(follower = it.follower.copy(vibrationEnabled = !it.follower.vibrationEnabled))
        }
    }

    private fun canChangeFollowerSettings(): Boolean = uiState.value.runtime?.let {
        it.owner?.destination?.role == RideRole.MEMBER && it.foreground && !it.finished
    } == true

    fun clearTransientFeedback() {
        followerFeedbackJob?.cancel()
        followerFeedbackJob = null
        followerFeedback.clear()
        feedbackJob?.cancel()
        feedbackJob = null
        feedback.clear()
        mutableState.update { it.copy(highlightedSignals = emptySet(), finishConfirmationVisible = false,
            follower = it.follower.copy(signalHighlighted = false)) }
    }

    override fun onCleared() { clearTransientFeedback() }
}
