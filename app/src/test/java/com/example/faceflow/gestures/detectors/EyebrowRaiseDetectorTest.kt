package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EyebrowRaiseDetectorTest {

    private fun signals(
        browInnerUp: Float = 0f,
        browOuterUpLeft: Float = 0f,
        browOuterUpRight: Float = 0f,
        yaw: Float = 0f,
        faceFound: Boolean = true,
        timestampMs: Long = 0L
    ) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to browInnerUp,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to browOuterUpLeft,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to browOuterUpRight
        ),
        yaw = yaw,
        faceFound = faceFound,
        timestampMs = timestampMs
    )

    @Test
    fun `neutral talking and blinking levels do not trigger`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.05f, timestampMs = 0L)))
        assertNull(detector.detect(signals(browInnerUp = 0.22f, browOuterUpLeft = 0.15f, browOuterUpRight = 0.15f, timestampMs = 200L)))
        assertNull(detector.detect(signals(browInnerUp = 0.18f, timestampMs = 400L)))
    }

    @Test
    fun `brief twitch shorter than hold time does not trigger`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 100L)))
        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 150L)))
        assertNull(detector.detect(signals(browInnerUp = 0.10f, timestampMs = 190L)))
    }

    @Test
    fun `clear browInnerUp raise fires after a fast 60 ms hold`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 1000L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, timestampMs = 1060L))
        )
    }

    @Test
    fun `holding eyebrows raised never double-fires over multiple seconds`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 0L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, timestampMs = 60L))
        )

        for (t in 140L..3000L step 80L) {
            assertNull(detector.detect(signals(browInnerUp = 0.80f, timestampMs = t)))
        }
    }

    @Test
    fun `respects browInnerUp hysteresis and re-arms below 0_22`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 0L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, timestampMs = 60L))
        )

        assertNull(detector.detect(signals(browInnerUp = 0.30f, timestampMs = 120L)))
        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 180L)))

        assertNull(detector.detect(signals(browInnerUp = 0.20f, timestampMs = 240L)))
        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 300L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, timestampMs = 360L))
        )
    }

    @Test
    fun `simultaneous head turn no longer locks out eyebrow raise`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, yaw = 30f, timestampMs = 0L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, yaw = 30f, timestampMs = 60L))
        )
    }

    @Test
    fun `losing face resets holding state`() {
        val detector = EyebrowRaiseDetector()

        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 100L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 150L)))
        assertNull(detector.detect(signals(browInnerUp = 0.85f, timestampMs = 200L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.85f, timestampMs = 260L))
        )
    }
}
