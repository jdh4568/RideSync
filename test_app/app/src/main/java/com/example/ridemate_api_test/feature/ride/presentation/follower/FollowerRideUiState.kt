package com.example.ridemate_api_test.feature.ride.presentation.follower

import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import java.time.Instant

/** Presentation data derived from the app-owned receipt history. */
data class FollowerSignalUi(val signal: RideSignal, val receivedAt: Instant)

data class FollowerRideUiState(
    val recentSignals: List<FollowerSignalUi> = emptyList(),
    val voiceEnabled: Boolean = true,
    val vibrationEnabled: Boolean = false,
    val signalHighlighted: Boolean = false,
)
