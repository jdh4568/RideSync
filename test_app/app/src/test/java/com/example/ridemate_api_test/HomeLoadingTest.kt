package com.example.ridemate_api_test

import com.example.ridemate_api_test.feature.auth.domain.model.*
import com.example.ridemate_api_test.feature.auth.domain.repository.AuthRepository
import com.example.ridemate_api_test.feature.home.domain.model.*
import com.example.ridemate_api_test.feature.home.domain.repository.HomeRepository
import com.example.ridemate_api_test.feature.home.presentation.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

class HomeLoadingTest {
    private class Auth : AuthRepository {
        override val state = MutableStateFlow(connected())
        override fun login(loginId: String, password: String) = Unit
        override fun retryConnection() = Unit
        override fun logout() { state.value = AuthState(phase = AuthPhase.SIGNED_OUT) }
    }
    companion object {
        private fun connected(id: Long = 1) = AuthState(AuthPhase.CONNECTED, AuthUser(id, "테스트"), true)
    }
    private fun data(distance: String = "12.50") = HomeData(distance.toBigDecimal(), BigDecimal.ZERO, 1,
        LocalDate.of(2026, 11, 25), listOf(RecentRide(10, "한강", LocalDateTime.of(2026, 11, 25, 1, 0), null, null)))

    private fun scenario(block: (CoroutineScope, Auth) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try { block(scope, Auth()) } finally { scope.cancel() }
    }

    @Test fun requestsOnlyOnEntryAndReturnNotRepeatedEntryOrPopups() = scenario { scope, auth ->
        var calls = 0
        val model = HomeViewModel(auth, HomeRepository { calls++; data() }, scope)
        assertEquals(0, calls)
        assertNull(model.uiState.value.statistics)
        model.enter(); model.enter()
        model.showNotice(HomeNotice.NOTIFICATIONS); model.dismissNotice()
        auth.state.value = connected().copy(phase = AuthPhase.RECONNECTING)
        auth.state.value = connected()
        assertEquals(1, calls)
        assertEquals("12.5", model.uiState.value.statistics?.distance)
        assertEquals("2026.11.25", model.uiState.value.statistics?.lastRideDate)
        assertNull(model.uiState.value.recentRides.single().distance)
        model.leave(); model.enter()
        assertEquals(2, calls)
    }

    @Test fun loadingBlocksDuplicatesAndFailureRetainsPreviousDataUntilRetry() = scenario { scope, auth ->
        var calls = 0
        val gate = CompletableDeferred<HomeData>()
        val model = HomeViewModel(auth, HomeRepository {
            calls++
            when (calls) { 1 -> data(); 2 -> gate.await(); else -> data("20") }
        }, scope)
        model.enter(); model.leave(); model.enter()
        assertTrue(model.uiState.value.loading)
        model.enter(); model.retryData()
        assertEquals(2, calls)
        gate.completeExceptionally(HomeFailure(HomeProblem.SERVER))
        assertFalse(model.uiState.value.loading)
        assertEquals(HomeProblem.SERVER, model.uiState.value.dataProblem)
        assertEquals("12.5", model.uiState.value.statistics?.distance)
        model.retryData()
        assertEquals(3, calls)
        assertNull(model.uiState.value.dataProblem)
        assertEquals("20", model.uiState.value.statistics?.distance)
    }

    @Test fun firstFailureIsNotSuccessfulEmptyAndEmptySuccessIsZero() = scenario { scope, auth ->
        var fail = true
        val model = HomeViewModel(auth, HomeRepository {
            if (fail) throw HomeFailure(HomeProblem.NETWORK)
            HomeData(BigDecimal.ZERO, BigDecimal.ZERO, 0, null, emptyList())
        }, scope)
        model.enter()
        assertNull(model.uiState.value.statistics)
        assertEquals(HomeProblem.NETWORK, model.uiState.value.dataProblem)
        fail = false; model.retryData()
        assertEquals("0", model.uiState.value.statistics?.distance)
        assertEquals("—", model.uiState.value.statistics?.lastRideDate)
        assertTrue(model.uiState.value.recentRides.isEmpty())
        assertNull(model.uiState.value.dataProblem)
    }

    @Test fun logoutAndAccountSwitchClearDataAndIgnoreUncooperativeLateResponse() = scenario { scope, auth ->
        val gates = mutableListOf<CompletableDeferred<HomeData>>()
        val model = HomeViewModel(auth, HomeRepository {
            val gate = CompletableDeferred<HomeData>().also { gates += it }
            withContext(NonCancellable) { gate.await() }
        }, scope)
        model.enter()
        auth.state.value = connected(2)
        assertEquals(2, gates.size)
        gates[0].complete(data("999"))
        assertNull(model.uiState.value.statistics)
        gates[1].complete(data("2"))
        assertEquals("2", model.uiState.value.statistics?.distance)
        model.leave(); model.enter()
        auth.logout()
        gates[2].complete(data("999"))
        assertNull(model.uiState.value.statistics)
        assertFalse(model.uiState.value.loading)
        auth.state.value = connected(2)
        gates[3].complete(data("3"))
        assertEquals("3", model.uiState.value.statistics?.distance)
    }

    @Test fun leavingCancelsQueryAndLateResponseCannotOverwriteReturnQuery() = scenario { scope, auth ->
        val first = CompletableDeferred<HomeData>()
        var calls = 0
        val model = HomeViewModel(auth, HomeRepository {
            if (++calls == 1) withContext(NonCancellable) { first.await() } else data("2")
        }, scope)
        model.enter(); model.leave(); model.enter()
        first.complete(data("999"))
        assertEquals("2", model.uiState.value.statistics?.distance)
        assertFalse(model.uiState.value.loading)
    }
}
