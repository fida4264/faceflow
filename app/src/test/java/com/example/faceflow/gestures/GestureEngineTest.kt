package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureEngineTest {

    private fun raisedBrow(timestampMs: Long) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.7f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to 0.6f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to 0.6f
        ),
        faceFound = true,
        timestampMs = timestampMs
    )

    private fun neutralBrow(timestampMs: Long) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.05f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to 0.05f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to 0.05f
        ),
        faceFound = true,
        timestampMs = timestampMs
    )

    @Test
    fun `enforces 800 ms global cooldown across consecutive raises`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector(Calibration(holdDurationMs = 150L))),
            cooldownMs = 800L
        )

        // First raise fires at t = 150
        assertNull(engine.process(raisedBrow(0L)))
        val first = engine.process(raisedBrow(150L))
        assertEquals(GestureEvent(GestureType.EYEBROW_RAISE, 150L), first)

        // Release and immediately raise again inside 800 ms cooldown
        assertNull(engine.process(neutralBrow(250L)))
        assertNull(engine.process(raisedBrow(300L)))
        assertNull(engine.process(raisedBrow(500L))) // 500 - 150 = 350 < 800 -> suppressed

        // Even after cooldown passes at 950, must release first rather than phantom-firing
        assertNull(engine.process(raisedBrow(1000L)))

        // Release and raise after cooldown expires -> fires at t = 1350
        assertNull(engine.process(neutralBrow(1100L)))
        assertNull(engine.process(raisedBrow(1200L)))
        val second = engine.process(raisedBrow(1350L))
        assertEquals(GestureEvent(GestureType.EYEBROW_RAISE, 1350L), second)
    }

    @Test
    fun `reset clears cooldown and detector state`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector(Calibration(holdDurationMs = 150L))),
            cooldownMs = 800L
        )

        assertNull(engine.process(raisedBrow(0L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(150L))?.gesture)

        engine.reset()

        // Immediately after reset, a fresh raise at t = 200..350 should fire even within 800 ms of 150
        assertNull(engine.process(raisedBrow(200L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(350L))?.gesture)
    }
}
