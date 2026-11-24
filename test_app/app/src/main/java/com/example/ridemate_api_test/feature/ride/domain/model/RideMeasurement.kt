package com.example.ridemate_api_test.feature.ride.domain.model

import com.example.ridemate_api_test.core.location.RideLocationFix
import kotlin.math.*

/** Per-device totals. Rejected fixes and long gaps never bridge a missing route. */
class RideMeasurement {
    private var previous: RideLocationFix? = null
    private var anchor: RideLocationFix? = null
    private var latestAt: Long? = null
    var metrics = RideMetrics()
        private set

    fun add(fix: RideLocationFix, now: Long): Boolean {
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite() || fix.latitude !in -90.0..90.0 ||
            fix.longitude !in -180.0..180.0 || !fix.accuracyMeters.isFinite() || fix.accuracyMeters !in 0.0..25.0 ||
            fix.elapsedMillis < 0 || now - fix.elapsedMillis !in 0..5_000) return false
        if (latestAt?.let { fix.elapsedMillis <= it } == true) return false
        val prior = previous
        val dt = prior?.let { fix.elapsedMillis - it.elapsedMillis } ?: 0
        val reported = fix.speedMps?.takeIf { it.isFinite() && it in 0.0..(80.0 / 3.6) }
        if (fix.speedMps != null && reported == null) return false
        if (prior != null && dt in 1..10_000 && distance(prior, fix) / (dt / 1000.0) > 80.0 / 3.6) return false
        latestAt = fix.elapsedMillis
        previous = fix
        if (prior == null || dt > 10_000) {
            anchor = fix
            metrics = metrics.copy(speedKmh = reported?.let { if (it < 0.8) 0.0 else it * 3.6 }, hasFix = true)
            return true
        }
        val base = anchor ?: prior
        val moved = distance(base, fix)
        val threshold = max(3.0, max(base.accuracyMeters, fix.accuracyMeters) * 0.5)
        val stationary = reported?.let { it < 0.8 } ?: (moved < threshold)
        val increment = if (!stationary && moved >= threshold) moved else 0.0
        val speed = if (stationary) 0.0 else reported?.times(3.6)
            ?: (moved / ((fix.elapsedMillis - base.elapsedMillis) / 1000.0)) * 3.6
        if (increment > 0 || stationary && reported != null) anchor = fix
        val total = metrics.distanceKm + increment / 1000
        val measured = metrics.measuredMillis + dt
        metrics = RideMetrics(total, speed, if (measured > 0) total / (measured / 3_600_000.0) else 0.0, measured, true)
        return true
    }

    fun expire(now: Long) { if (latestAt?.let { now - it > 5_000 } != false) pause() }
    fun pause() {
        previous = null
        anchor = null
        metrics = metrics.copy(speedKmh = null)
    }

    private fun distance(a: RideLocationFix, b: RideLocationFix): Double {
        val lat = Math.toRadians(b.latitude - a.latitude)
        val lon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
        return 6_371_000 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
