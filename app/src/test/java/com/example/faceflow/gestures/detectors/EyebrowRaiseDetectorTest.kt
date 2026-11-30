package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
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
        faceFound: Boolean = true,
        timestampMs: Long = 0L
    ) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to browInnerUp,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to browOuterUpLeft,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to browOuterUpRight
        ),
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
        val detector = EyebrowRaiseDetector(Calibration(holdDurationMs = 150L))

        assertNull(detector.detect(signals(browInnerUp = 0.65f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 100L)))
        assertNull(detector.detect(signals(browInnerUp = 0.65f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 200L)))
        // Drops below threshold before 150ms hold completes
        assertNull(detector.detect(signals(browInnerUp = 0.10f, timestampMs = 260L)))
    }

    @Test
    fun `sustained eyebrow raise fires once and respects hysteresis`() {
        val detector = EyebrowRaiseDetector(
            Calibration(
                browBaseline = 0f,
                browTriggerDelta = 0.32f,
                browReleaseDelta = 0.16f,
                holdDurationMs = 150L
            )
        )

        // Start raising eyebrows
        assertNull(detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.45f, browOuterUpRight = 0.45f, timestampMs = 1000L)))
        // Still below 150 ms hold
        assertNull(detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.45f, browOuterUpRight = 0.45f, timestampMs = 1100L)))
        // Hold reached (>= 150 ms) -> fires
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.45f, browOuterUpRight = 0.45f, timestampMs = 1150L))
        )

        // Continuing to hold does NOT fire again
        assertNull(detector.detect(signals(browInnerUp = 0.70f, browOuterUpLeft = 0.55f, browOuterUpRight = 0.55f, timestampMs = 1500L)))

        // Dropping to 0.25 (below 0.32 trigger, but still above 0.16 release) does NOT reset hysteresis
        assertNull(detector.detect(signals(browInnerUp = 0.25f, browOuterUpLeft = 0.20f, browOuterUpRight = 0.20f, timestampMs = 1600L)))
        assertNull(detector.detect(signals(browInnerUp = 0.65f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 1800L)))

        // Dropping below release threshold resets detector
        assertNull(detector.detect(signals(browInnerUp = 0.05f, timestampMs = 1900L)))

        // Next full raise triggers again
        assertNull(detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.45f, browOuterUpRight = 0.45f, timestampMs = 2000L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.45f, browOuterUpRight = 0.45f, timestampMs = 2160L))
        )
    }

    @Test
    fun `losing face resets holding state`() {
        val detector = EyebrowRaiseDetector(Calibration(holdDurationMs = 150L))

        assertNull(detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 100L)))
        assertNull(detector.detect(signals(faceFound = false, timestampMs = 200L)))
        // Needs a fresh 150 ms hold after face returns
        assertNull(detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 300L)))
        assertEquals(
            GestureType.EYEBROW_RAISE,
            detector.detect(signals(browInnerUp = 0.60f, browOuterUpLeft = 0.50f, browOuterUpRight = 0.50f, timestampMs = 450L))
        )
    }
}
