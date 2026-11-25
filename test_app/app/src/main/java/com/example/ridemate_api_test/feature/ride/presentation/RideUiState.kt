package com.example.ridemate_api_test.feature.ride.presentation

import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal
import com.example.ridemate_api_test.feature.ride.domain.model.RideRuntime
import com.example.ridemate_api_test.feature.ride.domain.model.RideOwner
import com.example.ridemate_api_test.feature.ride.domain.model.RideRecordEntry
import com.example.ridemate_api_test.feature.ride.presentation.follower.FollowerRideUiState

/** Unconnected data stays unknown; production defaults never contain design samples. */
data class RideUiState(
    val groupName: String? = null,
    val participantCount: Int? = null,
    val speedKmh: Double? = null,
    val distanceKm: Double? = null,
    val signalControlsEnabled: Boolean = false,
    val finishEnabled: Boolean = false,
    val highlightedSignals: Set<RideSignal> = emptySet(),
    val finishConfirmationVisible: Boolean = false,
    val previewOnly: Boolean = false,
    val runtime: RideRuntime? = null,
    val records: List<RideRecordEntry> = emptyList(),
    val completion: RideOwner? = null,
    val follower: FollowerRideUiState = FollowerRideUiState(),
)
