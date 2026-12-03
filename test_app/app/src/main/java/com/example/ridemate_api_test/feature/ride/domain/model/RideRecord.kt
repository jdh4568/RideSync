package com.example.ridemate_api_test.feature.ride.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Immutable final values are reused unchanged for every explicit PUT retry. */
data class RideRecord(val distance: BigDecimal, val averageSpeed: BigDecimal) {
    init {
        require(listOf(distance, averageSpeed).all { it >= BigDecimal.ZERO && it <= BigDecimal("99999999.99") && it.scale() <= 2 })
    }
    companion object {
        fun from(metrics: RideMetrics): RideRecord {
            fun number(value: Double): BigDecimal {
                require(value.isFinite() && value >= 0)
                return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).also {
                    require(it <= BigDecimal("99999999.99"))
                }
            }
            return RideRecord(number(metrics.distanceKm), number(metrics.averageSpeedKmh))
        }
    }
}
enum class RideRecordPhase { SAVING, SAVED, FAILED }
data class RideRecordEntry(val owner: RideOwner, val record: RideRecord?, val phase: RideRecordPhase,
    val measured: Boolean, val interrupted: Boolean, val problem: RideProblem? = null)
