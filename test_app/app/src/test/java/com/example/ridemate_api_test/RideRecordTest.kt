package com.example.ridemate_api_test

import com.example.ridemate_api_test.feature.ride.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class RideRecordTest {
    @Test fun finalValuesUseExplicitHalfUpRoundingToTwoDecimals() {
        val record = RideRecord.from(RideMetrics(distanceKm = 1.235, averageSpeedKmh = 12.345))
        assertEquals("1.24", record.distance.toPlainString())
        assertEquals("12.35", record.averageSpeed.toPlainString())
    }
    @Test fun invalidOrOutOfContractValuesCannotBeSubmitted() {
        for (value in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, 100_000_000.0)) {
            try { RideRecord.from(RideMetrics(distanceKm = value)); fail("Expected invalid record") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
