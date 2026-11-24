package com.example.ridemate_api_test

import com.example.ridemate_api_test.core.location.RideLocationFix
import com.example.ridemate_api_test.feature.ride.domain.model.RideMeasurement
import org.junit.Assert.*
import org.junit.Test

class RideMeasurementTest {
    private fun fix(at: Long, meters: Double, speed: Double? = 5.0, accuracy: Double = 2.0) =
        RideLocationFix(0.0, meters / 111_194.9266, at, accuracy, speed)

    @Test fun ownDeviceDistanceAndSpeedUseKmAndKmhAndFirstFixIsOnlyAnAnchor() {
        val measurement = RideMeasurement()
        assertTrue(measurement.add(fix(0, 0.0), 0))
        assertEquals(0.0, measurement.metrics.distanceKm, 0.0)
        assertEquals(18.0, measurement.metrics.speedKmh!!, 0.001)
        measurement.add(fix(1000, 5.0), 1000)
        assertEquals(0.005, measurement.metrics.distanceKm, 0.00001)
        assertEquals(18.0, measurement.metrics.averageSpeedKmh, 0.01)
        assertEquals(1000L, measurement.metrics.measuredMillis)
    }

    @Test fun stationaryNoiseDoesNotIncreaseDistanceButTimeReducesAverage() {
        val measurement = RideMeasurement()
        measurement.add(fix(0, 0.0), 0)
        measurement.add(fix(1000, 5.0), 1000)
        measurement.add(fix(2000, 5.5, speed = 0.0), 2000)
        assertEquals(0.005, measurement.metrics.distanceKm, 0.00001)
        assertEquals(0.0, measurement.metrics.speedKmh!!, 0.0)
        assertEquals(9.0, measurement.metrics.averageSpeedKmh, 0.01)
    }

    @Test fun shortStepsAccumulateWithoutRequiringEachStepToExceedTheNoiseThreshold() {
        val measurement = RideMeasurement()
        for (i in 0..4) measurement.add(fix(i * 1000L, i.toDouble(), speed = 1.0), i * 1000L)
        assertEquals(0.003, measurement.metrics.distanceKm, 0.00001)
        assertEquals(4000L, measurement.metrics.measuredMillis)
    }

    @Test fun fallbackSpeedUsesMonotonicFixTimesWithoutPlatformLocationObjects() {
        val measurement = RideMeasurement()
        measurement.add(fix(5000, 0.0, speed = null), 5000)
        measurement.add(fix(6000, 5.0, speed = null), 6000)
        assertEquals(18.0, measurement.metrics.speedKmh!!, 0.01)
    }

    @Test fun staleInaccurateOutOfOrderAndImpossibleFixesDoNotChangeTotals() {
        val measurement = RideMeasurement()
        measurement.add(fix(5000, 0.0), 5000)
        for ((candidate, now) in listOf(fix(5000, 3.0) to 5000L, fix(4000, 3.0) to 5000L,
            fix(6000, 5.0, accuracy = 26.0) to 6000L, fix(6000, 5.0) to 12000L,
            fix(6000, 100.0) to 6000L, fix(6000, 5.0, speed = Double.NaN) to 6000L,
            fix(6000, 5.0).copy(latitude = Double.NaN) to 6000L)) {
            assertFalse(measurement.add(candidate, now))
        }
        assertEquals(0.0, measurement.metrics.distanceKm, 0.0)
        assertEquals(0L, measurement.metrics.measuredMillis)
    }

    @Test fun staleSpeedBecomesUnknownAndResumeDoesNotBridgeTheGap() {
        val measurement = RideMeasurement()
        measurement.add(fix(0, 0.0), 0)
        measurement.add(fix(1000, 5.0), 1000)
        measurement.expire(6001)
        assertNull(measurement.metrics.speedKmh)
        measurement.add(fix(7000, 100.0), 7000)
        assertEquals(0.005, measurement.metrics.distanceKm, 0.00001)
        assertEquals(1000L, measurement.metrics.measuredMillis)
        measurement.add(fix(8000, 105.0), 8000)
        assertEquals(0.010, measurement.metrics.distanceKm, 0.00001)
    }

    @Test fun longGapAndExplicitPauseKeepTotalsButStartNewAnchors() {
        val measurement = RideMeasurement()
        measurement.add(fix(0, 0.0), 0)
        measurement.add(fix(1000, 5.0), 1000)
        measurement.add(fix(12000, 500.0), 12000)
        assertEquals(0.005, measurement.metrics.distanceKm, 0.00001)
        measurement.pause()
        measurement.add(fix(13000, 800.0), 13000)
        assertEquals(1000L, measurement.metrics.measuredMillis)
    }
}
