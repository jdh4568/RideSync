package com.example.ridemate_api_test.feature.home.domain.model

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

data class HomeData(
    val totalDistance: BigDecimal,
    val averageSpeed: BigDecimal,
    val totalRides: Long,
    val lastRideDate: LocalDate?,
    val recentRides: List<RecentRide>,
)

data class RecentRide(
    val id: Long, val groupName: String, val startedAt: LocalDateTime?,
    val distance: BigDecimal?, val averageSpeed: BigDecimal?,
)

enum class HomeProblem { NETWORK, SERVER, FORBIDDEN, UNAUTHORIZED, INVALID_RESPONSE }
class HomeFailure(val problem: HomeProblem) : Exception(problem.name)
