package com.example.ridemate_api_test

import com.example.ridemate_api_test.feature.ride.domain.model.*
import com.example.ridemate_api_test.feature.ride.domain.repository.RideRepository
import com.example.ridemate_api_test.feature.ride.presentation.RideViewModel
import com.example.ridemate_api_test.feature.ride.presentation.follower.FollowerRideUiState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class FollowerRidePresentationTest {
    @Test fun settingsAreIndependentAndSurviveScreenEffectCleanupAndRuntimeUpdates() = withModel { repo, model ->
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        model.toggleFollowerVoice()
        assertFalse(model.uiState.value.follower.voiceEnabled)
        assertFalse(model.uiState.value.follower.vibrationEnabled)
        model.toggleFollowerVibration()
        model.clearTransientFeedback() // RideRoute disposal when returning to main.
        repo.state.value = repo.state.value.copy(info = RideInfo("그룹", 3), metrics = RideMetrics(speedKmh = 12.0))
        assertFalse(model.uiState.value.follower.voiceEnabled)
        assertTrue(model.uiState.value.follower.vibrationEnabled)
        assertEquals(12.0, model.uiState.value.speedKmh!!, 0.0)
        assertTrue(model.uiState.value.follower.recentSignals.isEmpty())
        repo.state.value = repo.state.value.copy(foreground = false)
        model.toggleFollowerVoice()
        assertFalse(model.uiState.value.follower.voiceEnabled)
        repo.state.value = repo.state.value.copy(foreground = true)
        assertTrue(model.uiState.value.follower.vibrationEnabled)
        model.toggleFollowerVoice()
        model.toggleFollowerVibration()
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        assertEquals(0, repo.commands)
    }

    @Test fun finishNewRideAndLogoutResetSettingsAndLeaderCannotToggleThem() = withModel { repo, model ->
        model.toggleFollowerVibration()
        repo.state.value = repo.state.value.copy(finished = true)
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        model.toggleFollowerVoice()
        assertTrue(model.uiState.value.follower.voiceEnabled)
        repo.state.value = RideRuntime(owner = owner(2), foreground = true)
        model.toggleFollowerVoice()
        repo.state.value = RideRuntime(owner = owner(3), foreground = true)
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        model.toggleFollowerVibration()
        repo.state.value = RideRuntime()
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        repo.state.value = RideRuntime(owner = owner(4, RideRole.LEADER), foreground = true)
        model.toggleFollowerVoice()
        model.toggleFollowerVibration()
        assertEquals(FollowerRideUiState(), model.uiState.value.follower)
        assertEquals(0, repo.commands)
    }

    private fun withModel(block: (FakeRideRepository, RideViewModel) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo = FakeRideRepository()
        try { block(repo, RideViewModel(testScope = scope, now = { 0L }, repository = repo)) }
        finally { scope.cancel() }
    }

    private class FakeRideRepository : RideRepository {
        override val state = MutableStateFlow(RideRuntime(owner = owner(1), foreground = true))
        override val records = MutableStateFlow<List<RideRecordEntry>>(emptyList())
        override val completion = MutableStateFlow<RideOwner?>(null)
        var commands = 0
        override fun bind(owner: RideOwner?) { commands++ }
        override fun setForeground(value: Boolean) { commands++ }
        override fun refreshLocation() { commands++ }
        override fun retryInfo() { commands++ }
        override fun retryConnection() { commands++ }
        override fun sendSignal(signal: RideSignal): Boolean { commands++; return false }
        override fun finish() { commands++ }
        override fun retryRecord(rideId: Long) { commands++ }
        override fun consumeCompletion(owner: RideOwner) { commands++ }
    }

    companion object {
        private fun owner(ride: Long, role: RideRole = RideRole.MEMBER) =
            RideOwner(1, 1, RideDestination(ride, 1, role))
    }
}
