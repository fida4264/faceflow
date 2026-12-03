package com.example.faceflow.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottleTest {

    @Test
    fun `accepts the first frame immediately`() {
        val throttle = FrameThrottle()
        assertTrue(throttle.shouldAccept(1_000L))
    }

    @Test
    fun `drops frames closer than 66 ms`() {
        val throttle = FrameThrottle()
        assertTrue(throttle.shouldAccept(0L))
        assertFalse(throttle.shouldAccept(16L))
        assertFalse(throttle.shouldAccept(32L))
        assertFalse(throttle.shouldAccept(48L))
        assertFalse(throttle.shouldAccept(65L))
        assertTrue(throttle.shouldAccept(66L))
        assertFalse(throttle.shouldAccept(131L))
        assertTrue(throttle.shouldAccept(132L))
    }

    @Test
    fun `one second of 30 fps input is capped at about 15 analysed frames`() {
        val throttle = FrameThrottle()
        var accepted = 0
        var lastAccepted: Long? = null

        for (timestampMs in 0L..1_000L step 33L) {
            if (throttle.shouldAccept(timestampMs)) {
                accepted++
                lastAccepted?.let {
                    assertTrue(timestampMs - it >= FrameThrottle.DEFAULT_MIN_INTERVAL_MS)
                }
                lastAccepted = timestampMs
            }
        }

        assertEquals(15, FrameThrottle.TARGET_FPS)
        assertEquals(66L, FrameThrottle.DEFAULT_MIN_INTERVAL_MS)
        assertTrue("accepted=$accepted", accepted in 15..16)
    }

    @Test
    fun `reset allows the next frame through even if it arrives immediately`() {
        val throttle = FrameThrottle()
        assertTrue(throttle.shouldAccept(1_000L))
        throttle.reset()
        assertTrue(throttle.shouldAccept(1_001L))
    }

    @Test
    fun `clock moving backwards re-syncs instead of blocking forever`() {
        val throttle = FrameThrottle()
        assertTrue(throttle.shouldAccept(5_000L))
        assertTrue(throttle.shouldAccept(1_000L))
        assertFalse(throttle.shouldAccept(1_065L))
        assertTrue(throttle.shouldAccept(1_066L))
    }
}
