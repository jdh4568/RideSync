package com.example.ridemate_api_test.feature.ride.domain.model

/** The eight controls in the leader design. Names match the server signal contract. */
enum class RideSignal {
    ROAD_HAZARD, CURVE_CAUTION, LEFT, RIGHT, SINGLE_FILE, DOUBLE_FILE, SLOW, STOP,
}
