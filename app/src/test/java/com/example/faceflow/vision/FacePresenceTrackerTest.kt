package com.example.faceflow.vision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacePresenceTrackerTest {

    @Test
    fun `returns false while the face is present`() {
        val tracker = FacePresenceTracker()
        assertFalse(tracker.update(faceFound = true, timestampMs = 0L))
        assertFalse(tracker.update(faceFound = true, timestampMs = 5_000L))
    }

    @Test
    fun `reports no face only after the full three second timeout`() {
        val tracker = FacePresenceTracker()

        assertFalse(tracker.update(faceFound = false, timestampMs = 1_000L))
        assertFalse(tracker.update(faceFound = false, timestampMs = 3_999L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 4_000L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 8_000L))
    }

    @Test
    fun `seeing the face again resets the absence timer`() {
        val tracker = FacePresenceTracker()

        assertFalse(tracker.update(faceFound = false, timestampMs = 0L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 3_000L))
        assertFalse(tracker.update(faceFound = true, timestampMs = 3_100L))

        assertFalse(tracker.update(faceFound = false, timestampMs = 5_000L))
        assertFalse(tracker.update(faceFound = false, timestampMs = 7_999L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 8_000L))
    }

    @Test
    fun `reset clears a pending absence`() {
        val tracker = FacePresenceTracker()

        assertFalse(tracker.update(faceFound = false, timestampMs = 0L))
        tracker.reset()
        assertFalse(tracker.update(faceFound = false, timestampMs = 2_999L))
        assertFalse(tracker.update(faceFound = false, timestampMs = 5_998L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 5_999L))
    }

    @Test
    fun `clock moving backwards restarts the absence window`() {
        val tracker = FacePresenceTracker()

        assertFalse(tracker.update(faceFound = false, timestampMs = 5_000L))
        assertFalse(tracker.update(faceFound = false, timestampMs = 1_000L))
        assertFalse(tracker.update(faceFound = false, timestampMs = 3_999L))
        assertTrue(tracker.update(faceFound = false, timestampMs = 4_000L))
    }
}
