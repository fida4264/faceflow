package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NodDownDetectorTest {

    private fun signals(
        pitch: Float = 0f,
        yaw: Float = 0f,
        faceFound: Boolean = true,
        timestampMs: Long = 0L
    ) = FaceSignals(
        pitch = pitch,
        yaw = yaw,
        faceFound = faceFound,
        timestampMs = timestampMs
    )

    @Test
    fun `neutral or upward pitch does not trigger`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 0f, timestampMs = 0L)))
        assertNull(detector.detect(signals(pitch = -10f, timestampMs = 80L)))
        assertNull(detector.detect(signals(pitch = 11f, timestampMs = 160L)))
    }

    @Test
    fun `brief downward twitch shorter than hold time does not trigger`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 14f, timestampMs = 100L)))
        assertNull(detector.detect(signals(pitch = 14f, timestampMs = 150L)))
        assertNull(detector.detect(signals(pitch = 5f, timestampMs = 200L)))
    }

    @Test
    fun `positive pitch nod fires after 80 ms hold`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 1000L)))
        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 1070L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, timestampMs = 1080L))
        )
    }

    @Test
    fun `fires once per nod and respects positive pitch hysteresis`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 0L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, timestampMs = 80L))
        )

        assertNull(detector.detect(signals(pitch = 20f, timestampMs = 160L)))
        assertNull(detector.detect(signals(pitch = 8f, timestampMs = 240L)))
        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 320L)))
        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 400L)))

        assertNull(detector.detect(signals(pitch = 5f, timestampMs = 480L)))
        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 560L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, timestampMs = 640L))
        )
    }

    @Test
    fun `respects calibrated pitch baseline`() {
        val detector = NodDownDetector(Calibration(pitchBaseline = 5f))

        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 0L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, timestampMs = 80L))
        )
    }

    @Test
    fun `only extreme simultaneous yaw suppresses nod down`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 18f, yaw = 30f, timestampMs = 0L)))
        assertNull(detector.detect(signals(pitch = 18f, yaw = 30f, timestampMs = 100L)))
        assertNull(detector.detect(signals(pitch = 18f, yaw = 30f, timestampMs = 180L)))

        assertNull(detector.detect(signals(pitch = 18f, yaw = 18f, timestampMs = 240L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, yaw = 18f, timestampMs = 320L))
        )
    }

    @Test
    fun `losing face resets holding state`() {
        val detector = NodDownDetector()

        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 100L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 150L)))
        assertNull(detector.detect(signals(pitch = 18f, timestampMs = 200L)))
        assertEquals(
            GestureType.NOD_DOWN,
            detector.detect(signals(pitch = 18f, timestampMs = 280L))
        )
    }
}
