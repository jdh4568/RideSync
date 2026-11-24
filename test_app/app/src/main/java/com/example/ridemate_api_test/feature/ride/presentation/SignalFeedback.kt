package com.example.ridemate_api_test.feature.ride.presentation

import com.example.ridemate_api_test.feature.ride.domain.model.RideSignal

/** Each press owns its timeline, even when the same control is pressed again. */
internal class SignalFeedback {
    private data class Pulse(val signal: RideSignal, val startedAt: Long)
    private val pulses = mutableListOf<Pulse>()
    val isRunning: Boolean get() = pulses.isNotEmpty()

    fun press(signal: RideSignal, now: Long) { pulses += Pulse(signal, now) }

    fun advance(now: Long): Set<RideSignal> {
        pulses.removeAll { now - it.startedAt >= DURATION_MILLIS }
        return pulses.filter { (now - it.startedAt) % CYCLE_MILLIS < ON_MILLIS }
            .mapTo(mutableSetOf()) { it.signal }
    }

    fun clear() { pulses.clear() }

    companion object {
        private const val ON_MILLIS = 300L
        private const val CYCLE_MILLIS = 600L
        private const val DURATION_MILLIS = CYCLE_MILLIS * 3
    }
}
