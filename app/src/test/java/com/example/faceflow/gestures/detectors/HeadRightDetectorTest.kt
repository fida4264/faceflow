package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadRightDetectorTest {

    private fun signals(
        yaw: Float = 0f,
        pitch: Float = 0f,
        faceFound: Boolean = true,
        timestampMs: Long = 0L
    ) = FaceSignals(
        yaw = yaw,
        pitch = pitch,
        faceFound = faceFound,
        timestampMs = timestampMs
    )

    @Test
    fun `small head movements or opposite left turns do not trigger`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 5f, timestampMs = 0L)))
        assertNull(detector.detect(signals(yaw = 8f, timestampMs = 80L)))
        assertNull(detector.detect(signals(yaw = -30f, timestampMs = 160L)))
        assertNull(detector.detect(signals(yaw = 0f, timestampMs = 240L)))
    }

    @Test
    fun `brief twitch shorter than 45 ms hold time does not trigger`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 100L)))
        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 140L)))
        assertNull(detector.detect(signals(yaw = 0f, timestampMs = 200L)))
    }

    @Test
    fun `fires after a fast 60 ms hold without waiting for return to centre`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 1000L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 1060L))
        )

        assertNull(detector.detect(signals(yaw = 15f, timestampMs = 1140L)))
        assertNull(detector.detect(signals(yaw = 20f, timestampMs = 1220L)))
    }

    @Test
    fun `respects hysteresis and re-arms only after yaw drops below plus 4`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 0L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 60L))
        )

        assertNull(detector.detect(signals(yaw = 5f, timestampMs = 120L)))
        assertNull(detector.detect(signals(yaw = 3f, timestampMs = 180L)))
        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 240L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 300L))
        )
    }

    @Test
    fun `respects calibrated yaw baseline`() {
        val detector = HeadRightDetector(Calibration(yawBaseline = 5f))

        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 0L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 14f, timestampMs = 60L))
        )
    }

    @Test
    fun `simultaneous pitch motion no longer locks out right turn`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 15f, pitch = -8f, timestampMs = 0L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 15f, pitch = -40f, timestampMs = 60L))
        )
    }

    @Test
    fun `losing face resets holding state`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 50L)))
        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 100L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 14f, timestampMs = 160L))
        )
    }
}
