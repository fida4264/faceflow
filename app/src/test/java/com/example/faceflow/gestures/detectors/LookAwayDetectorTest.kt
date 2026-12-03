package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LookAwayDetectorTest {

    private fun signals(faceFound: Boolean, timestampMs: Long) = FaceSignals(
        faceFound = faceFound,
        timestampMs = timestampMs
    )

    @Test
    fun `ignores missing face until a face was tracked first`() {
        val detector = LookAwayDetector()

        assertNull(detector.detect(signals(faceFound = false, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 2000L)))
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 2100L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 2200L)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            detector.detect(signals(faceFound = false, timestampMs = 3100L))
        )
    }

    @Test
    fun `pause fires only once while face stays missing`() {
        val detector = LookAwayDetector()

        assertNull(detector.detect(signals(faceFound = true, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 100L)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            detector.detect(signals(faceFound = false, timestampMs = 900L))
        )
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 5000L)))
    }

    @Test
    fun `resume requires continuous face presence for 120 ms`() {
        val detector = LookAwayDetector()

        assertNull(detector.detect(signals(faceFound = true, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 100L)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            detector.detect(signals(faceFound = false, timestampMs = 1000L))
        )

        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1100L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 1200L)))
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1300L)))
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1400L)))
        assertEquals(
            GestureType.LOOK_AWAY_RESUME,
            detector.detect(signals(faceFound = true, timestampMs = 1450L))
        )
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1800L)))
    }

    @Test
    fun `reset clears tracked face and auto-paused state`() {
        val detector = LookAwayDetector()

        assertNull(detector.detect(signals(faceFound = true, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 100L)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            detector.detect(signals(faceFound = false, timestampMs = 1000L))
        )

        detector.reset()

        assertNull(detector.detect(signals(faceFound = false, timestampMs = 1100L)))
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1200L)))
        assertNull(detector.detect(signals(faceFound = true, timestampMs = 1450L)))
    }
}
