package com.example.ridemate_api_test

import com.example.ridemate_api_test.feature.ride.presentation.FollowerSignalFeedback
import org.junit.Assert.*
import org.junit.Test

class FollowerSignalFeedbackTest {
    @Test fun exactlyThreeYellowWhiteCyclesThenWhite() {
        val effect = FollowerSignalFeedback()
        effect.receive(100)
        for (cycle in 0..2) {
            assertTrue(effect.advance(100 + cycle * 600L))
            assertTrue(effect.advance(399 + cycle * 600L))
            assertFalse(effect.advance(400 + cycle * 600L))
            assertFalse(effect.advance(699 + cycle * 600L))
        }
        assertTrue(effect.isRunning)
        assertFalse(effect.advance(1900))
        assertFalse(effect.isRunning)
        assertFalse(effect.advance(5000))
    }

    @Test fun receiveReplacesPhaseAndDeadlineRatherThanOverlappingOrQueueing() {
        val effect = FollowerSignalFeedback()
        effect.receive(0)
        assertFalse(effect.advance(350))
        effect.receive(350)
        assertTrue(effect.advance(350))
        assertFalse(effect.advance(650)) // Old effect would be yellow here.
        effect.receive(700) // An identical signal is still a new receive.
        assertTrue(effect.advance(1900)) // Beyond the first receive's deadline.
        assertFalse(effect.advance(2500))
        assertFalse(effect.isRunning)
        effect.receive(2600)
        effect.clear()
        assertFalse(effect.advance(2600))
    }

    @Test fun delayedObservationDoesNotReplayExpiredSignals() {
        val effect = FollowerSignalFeedback()
        effect.receive(0)
        assertFalse(effect.advance(2000))
        assertFalse(effect.isRunning)
    }
}
