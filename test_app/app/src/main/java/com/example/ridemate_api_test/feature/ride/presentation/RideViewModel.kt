package com.example.ridemate_api_test.feature.ride.presentation

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.domain.model.RideOwner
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
    private val now: () -> Long = SystemClock::uptimeMillis,
    private val repository: RideRepository? = null,
) : ViewModel() {
    private val scope = testScope ?: viewModelScope
    private val mutableState = MutableStateFlow(initialState)
    val uiState = mutableState.asStateFlow()
    private val feedback = SignalFeedback()
    private var feedbackJob: Job? = null

    init {
        repository?.let { repo ->
            scope.launch {
                var owner = repo.state.value.owner
                repo.state.collect { runtime ->
                    if (owner != runtime.owner || !runtime.foreground || runtime.finished) clearTransientFeedback()
                    owner = runtime.owner
                    mutableState.update { it.copy(groupName = runtime.info?.groupName,
                        participantCount = runtime.info?.participantCount,
                        speedKmh = runtime.metrics.speedKmh,
                        distanceKm = runtime.metrics.distanceKm.takeIf { runtime.metrics.hasFix },
                        signalControlsEnabled = runtime.canSend, finishEnabled = runtime.canFinish, runtime = runtime) }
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

    fun clearTransientFeedback() {
        feedbackJob?.cancel()
        feedbackJob = null
        feedback.clear()
        mutableState.update { it.copy(highlightedSignals = emptySet(), finishConfirmationVisible = false) }
    }

    override fun onCleared() { clearTransientFeedback() }
}
