package com.example.ridemate_api_test

import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.presentation.RideUiState
import com.example.ridemate_api_test.feature.ride.presentation.RideViewModel
import com.example.ridemate_api_test.feature.ride.presentation.SignalFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test

class RidePresentationTest {
    @Test fun eachPressHasExactlyThreeOnOffCyclesThenStops() {
        val feedback = SignalFeedback()
        feedback.press(RideSignal.LEFT, 0)
        for (cycle in 0..2) {
            assertEquals(setOf(RideSignal.LEFT), feedback.advance(cycle * 600L))
            assertEquals(setOf(RideSignal.LEFT), feedback.advance(cycle * 600L + 299))
            assertTrue(feedback.advance(cycle * 600L + 300).isEmpty())
            assertTrue(feedback.advance(cycle * 600L + 599).isEmpty())
        }
        assertTrue(feedback.advance(1800).isEmpty())
        assertFalse(feedback.isRunning)
    }

    @Test fun differentControlsKeepIndependentPhasesAndEndTimes() {
        val feedback = SignalFeedback()
        feedback.press(RideSignal.LEFT, 0)
        feedback.press(RideSignal.RIGHT, 200)
        assertEquals(setOf(RideSignal.LEFT, RideSignal.RIGHT), feedback.advance(200))
        assertEquals(setOf(RideSignal.RIGHT), feedback.advance(300))
        assertEquals(setOf(RideSignal.LEFT), feedback.advance(600))
        assertTrue(feedback.advance(1800).isEmpty())
        // RIGHT is in its last off phase, not cancelled when LEFT finishes.
        assertTrue(feedback.isRunning)
        feedback.advance(2000)
        assertFalse(feedback.isRunning)
    }

    @Test fun repeatedSameControlDoesNotRestartOrRemoveAnEarlierPulse() {
        val feedback = SignalFeedback()
        feedback.press(RideSignal.STOP, 0)
        feedback.press(RideSignal.STOP, 400)
        assertEquals(setOf(RideSignal.STOP), feedback.advance(600)) // earlier pulse still on
        assertEquals(setOf(RideSignal.STOP), feedback.advance(1000)) // later pulse is on
        assertEquals(setOf(RideSignal.STOP), feedback.advance(1800)) // earlier pulse ended
        assertTrue(feedback.isRunning)
        assertTrue(feedback.advance(2200).isEmpty())
        assertFalse(feedback.isRunning)
    }

    @Test fun simultaneousEightControlsAllFinishAndClearRemovesEveryPendingPulse() {
        val feedback = SignalFeedback()
        RideSignal.entries.forEach { feedback.press(it, 0) }
        assertEquals(RideSignal.entries.toSet(), feedback.advance(0))
        assertTrue(feedback.advance(1800).isEmpty())
        feedback.press(RideSignal.SLOW, 2000)
        feedback.clear()
        assertFalse(feedback.isRunning)
        assertTrue(feedback.advance(2100).isEmpty())
    }

    @Test fun applicationDefaultsNeverInventGroupMetricsOrEnableUnconnectedActions() = withScope { scope ->
        val model = RideViewModel(testScope = scope, now = { 0L })
        model.onSignalPressed(RideSignal.LEFT)
        model.requestFinish()
        assertEquals(RideUiState(), model.uiState.value)
    }

    @Test fun fixtureAllowsFeedbackAndFinishConfirmationWithoutCompletingTheRide() = withScope { scope ->
        val initial = RideUiState(groupName = "preview", participantCount = 2,
            signalControlsEnabled = true, finishEnabled = true, previewOnly = true)
        val model = RideViewModel(scope, initial, now = { 0L })
        model.onSignalPressed(RideSignal.LEFT)
        model.onSignalPressed(RideSignal.RIGHT)
        assertEquals(setOf(RideSignal.LEFT, RideSignal.RIGHT), model.uiState.value.highlightedSignals)
        model.requestFinish()
        assertTrue(model.uiState.value.finishConfirmationVisible)
        model.onSignalPressed(RideSignal.STOP)
        assertFalse(RideSignal.STOP in model.uiState.value.highlightedSignals)
        model.dismissFinish()
        assertFalse(model.uiState.value.finishConfirmationVisible)
        assertEquals(initial.groupName, model.uiState.value.groupName)
        model.clearTransientFeedback()
        assertEquals(initial, model.uiState.value)
    }

    private fun withScope(block: (CoroutineScope) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try { block(scope) } finally { scope.cancel() }
    }
}
