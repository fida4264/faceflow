package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureEngineSettingsTest {

    private fun neutralBrow(timestampMs: Long) = FaceSignals(
        blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.05f),
        faceFound = true,
        isLookingAtScreen = true,
        timestampMs = timestampMs
    )

    private fun raisedBrow(timestampMs: Long) = FaceSignals(
        blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.85f),
        faceFound = true,
        isLookingAtScreen = true,
        timestampMs = timestampMs
    )

    private fun warmUp(engine: GestureEngine) {
        assertNull(engine.process(neutralBrow(0L)))
        assertNull(engine.process(neutralBrow(250L)))
        assertNull(engine.process(neutralBrow(500L)))
    }

    @Test
    fun `configure disables gestures that are switched off in settings`() {
        val engine = GestureEngine()
        engine.configure(
            newCalibration = Calibration(),
            newCooldownMs = 550L,
            enabledGestures = setOf(GestureType.EYEBROW_RAISE),
            newLookAwayEnabled = true
        )
        warmUp(engine)

        assertNull(
            engine.process(
                FaceSignals(
                    yaw = -14f,
                    faceFound = true,
                    isLookingAtScreen = true,
                    timestampMs = 600L
                )
            )
        )
        assertNull(
            engine.process(
                FaceSignals(
                    yaw = -14f,
                    faceFound = true,
                    isLookingAtScreen = true,
                    timestampMs = 680L
                )
            )
        )
        assertNull(engine.process(raisedBrow(600L)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(raisedBrow(680L))
        )
    }

    @Test
    fun `configure can disable look away auto pause`() {
        val engine = GestureEngine()
        engine.configure(
            newCalibration = Calibration(),
            newCooldownMs = 550L,
            enabledGestures = emptySet(),
            newLookAwayEnabled = false
        )

        assertNull(
            engine.process(
                FaceSignals(
                    faceFound = true,
                    isLookingAtScreen = true,
                    timestampMs = 0L
                )
            )
        )
        assertNull(
            engine.process(
                FaceSignals(
                    faceFound = true,
                    isLookingAtScreen = true,
                    timestampMs = 500L
                )
            )
        )
        assertNull(
            engine.process(
                FaceSignals(
                    faceFound = false,
                    isLookingAtScreen = false,
                    timestampMs = 600L
                )
            )
        )
        assertNull(
            engine.process(
                FaceSignals(
                    faceFound = false,
                    isLookingAtScreen = false,
                    timestampMs = 1200L
                )
            )
        )
        assertNull(
            engine.process(
                FaceSignals(
                    faceFound = false,
                    isLookingAtScreen = false,
                    timestampMs = 1800L
                )
            )
        )
    }

    @Test
    fun `configure applies a new cooldown immediately but never below the 700 ms floor`() {
        val engine = GestureEngine()
        engine.configure(
            newCalibration = Calibration(),
            newCooldownMs = 1200L,
            enabledGestures = setOf(GestureType.EYEBROW_RAISE),
            newLookAwayEnabled = true
        )
        warmUp(engine)

        assertNull(engine.process(raisedBrow(600L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(680L))?.gesture)

        assertNull(engine.process(neutralBrow(780L)))
        assertNull(engine.process(raisedBrow(820L)))
        assertNull(engine.process(raisedBrow(900L)))
        assertNull(engine.process(neutralBrow(1000L)))
        assertNull(engine.process(raisedBrow(1300L)))
        assertNull(engine.process(raisedBrow(1380L)))
        assertNull(engine.process(neutralBrow(1500L)))
        assertNull(engine.process(raisedBrow(1900L)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 1980L),
            engine.process(raisedBrow(1980L))
        )
    }
}
