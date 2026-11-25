package com.example.ridemate_api_test.feature.home.presentation

import com.example.ridemate_api_test.feature.auth.domain.model.AuthProblem
import com.example.ridemate_api_test.feature.home.domain.model.HomeProblem

data class HomeStatistics(
    val distance: String,
    val averageSpeed: String,
    val rideCount: Long,
    val lastRideDate: String,
)

data class HomeRecentRide(val groupName: String, val date: String, val distance: String?)

enum class HomeNotice { NOTIFICATIONS, START_RIDE, GROUPS }
enum class HomeConnectionStatus { CONNECTED, RECONNECTING, DISCONNECTED }

/** A null connection status means the authenticated destination is not available. */
data class HomeUiState(
    val statistics: HomeStatistics? = null,
    val recentRides: List<HomeRecentRide> = emptyList(),
    val loading: Boolean = false,
    val dataProblem: HomeProblem? = null,
    val notice: HomeNotice? = null,
    val connectionStatus: HomeConnectionStatus? = null,
    val connectionProblem: AuthProblem? = null,
)
