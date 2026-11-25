package com.example.ridemate_api_test.feature.ride.presentation

/** Shared rhythm; leader overlap and follower replacement remain separate policies. */
internal object SignalPulseTiming {
    const val ON_MILLIS = 300L
    const val CYCLE_MILLIS = 600L
    const val DURATION_MILLIS = CYCLE_MILLIS * 3
    fun highlighted(elapsed: Long): Boolean = elapsed in 0 until DURATION_MILLIS && elapsed % CYCLE_MILLIS < ON_MILLIS
}

internal class FollowerSignalFeedback {
    private var startedAt: Long? = null
    val isRunning: Boolean get() = startedAt != null
    fun receive(at: Long) { startedAt = at }
    fun advance(now: Long): Boolean {
        val elapsed = now - (startedAt ?: return false)
        if (elapsed < 0 || elapsed >= SignalPulseTiming.DURATION_MILLIS) clear()
        return SignalPulseTiming.highlighted(elapsed)
    }
    fun clear() { startedAt = null }
}
