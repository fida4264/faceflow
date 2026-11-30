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
        assertNull(detector.detect(signals(yaw = 11f, timestampMs = 80L)))
        assertNull(detector.detect(signals(yaw = -30f, timestampMs = 160L)))
        assertNull(detector.detect(signals(yaw = 0f, timestampMs = 240L)))
    }

    @Test
    fun `brief twitch shorter than hold time does not trigger`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 100L)))
        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 150L)))
        assertNull(detector.detect(signals(yaw = 0f, timestampMs = 200L)))
    }

    @Test
    fun `fires after 80 ms hold without waiting for return to centre`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 1000L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 1080L))
        )

        assertNull(detector.detect(signals(yaw = 15f, timestampMs = 1160L)))
        assertNull(detector.detect(signals(yaw = 20f, timestampMs = 1240L)))
    }

    @Test
    fun `respects hysteresis and re-arms only after yaw drops below plus 6`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 0L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 80L))
        )

        assertNull(detector.detect(signals(yaw = 8f, timestampMs = 160L)))
        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 240L)))
        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 320L)))

        assertNull(detector.detect(signals(yaw = 5f, timestampMs = 400L)))
        assertNull(detector.detect(signals(yaw = 13f, timestampMs = 480L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 13f, timestampMs = 560L))
        )
    }

    @Test
    fun `respects calibrated yaw baseline`() {
        val detector = HeadRightDetector(Calibration(yawBaseline = 5f))

        assertNull(detector.detect(signals(yaw = 18f, timestampMs = 0L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 18f, timestampMs = 80L))
        )
    }

    @Test
    fun `suppresses yaw trigger only during extreme simultaneous pitch motion`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 15f, pitch = -8f, timestampMs = 0L)))
        assertNull(detector.detect(signals(yaw = 15f, pitch = -24f, timestampMs = 70L)))
        assertNull(detector.detect(signals(yaw = 15f, pitch = -40f, timestampMs = 140L)))
        assertNull(detector.detect(signals(yaw = 5f, pitch = -24f, timestampMs = 210L)))
    }

    @Test
    fun `losing face resets holding state`() {
        val detector = HeadRightDetector()

        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 0L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 50L)))
        assertNull(detector.detect(signals(yaw = 14f, timestampMs = 100L)))
        assertEquals(
            GestureType.HEAD_RIGHT,
            detector.detect(signals(yaw = 14f, timestampMs = 180L))
        )
    }
}
