package com.example.faceflow.gestures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationTest {

    private fun sample(
        eyebrow: Float = 0f,
        yaw: Float = 0f,
        pitch: Float = 0f,
        gazeX: Float = 0f,
        gazeY: Float = 0f
    ) = CalibrationSample(
        eyebrow = eyebrow,
        yaw = yaw,
        pitch = pitch,
        gazeX = gazeX,
        gazeY = gazeY
    )

    @Test
    fun `neutral step records resting brow yaw pitch and iris offsets`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(
                    sample(0.10f, 2f, -2f, gazeX = 0.02f, gazeY = -0.01f),
                    sample(0.20f, 4f, -4f, gazeX = 0.04f, gazeY = -0.03f)
                ),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = emptyList(),
                right = emptyList()
            )
        )

        assertEquals(3f, result.neutralYaw, 0.001f)
        assertEquals(-3f, result.neutralPitch, 0.001f)
        assertEquals(0.15f, result.neutralEyebrow, 0.001f)
        assertEquals(0.03f, result.neutralGazeX, 0.001f)
        assertEquals(-0.02f, result.neutralGazeY, 0.001f)
    }

    @Test
    fun `uses 50 percent of each peak movement with gentle clamped thresholds`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample(0.10f, 3f, -3f)),
                eyebrows = listOf(sample(0.85f, 3f, -3f)),
                nod = listOf(sample(0.10f, 3f, 13f)),
                left = listOf(sample(0.10f, -13f, -3f)),
                right = listOf(sample(0.10f, 15f, -3f))
            )
        )

        assertEquals(0.75f, result.peakEyebrowDelta, 0.001f)
        assertEquals(0.36f, result.eyebrowThreshold, 0.001f)

        assertEquals(16f, result.peakLeftYawDelta, 0.001f)
        assertEquals(12f, result.peakRightYawDelta, 0.001f)
        assertEquals(6f, result.headYawThreshold, 0.001f)

        assertEquals(16f, result.peakPitchDelta, 0.001f)
        assertEquals(8f, result.headPitchThreshold, 0.001f)
    }

    @Test
    fun `uses stronger side when the other side has no usable movement`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample()),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = listOf(sample(yaw = 0f)),
                right = listOf(sample(yaw = 20f))
            )
        )

        assertEquals(0f, result.peakLeftYawDelta, 0.001f)
        assertEquals(20f, result.peakRightYawDelta, 0.001f)
        assertEquals(9.0f, result.headYawThreshold, 0.001f)
    }

    @Test
    fun `clamps personalized thresholds to effortless ranges`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample()),
                eyebrows = listOf(sample(eyebrow = 1.5f)),
                nod = listOf(sample(pitch = 100f)),
                left = listOf(sample(yaw = -100f)),
                right = listOf(sample(yaw = 100f))
            )
        )

        assertEquals(0.36f, result.eyebrowThreshold, 0.001f)
        assertEquals(9.0f, result.headYawThreshold, 0.001f)
        assertEquals(9.0f, result.headPitchThreshold, 0.001f)
    }

    @Test
    fun `falls back to effortless default thresholds when a step has no samples`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = emptyList(),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = emptyList(),
                right = emptyList()
            )
        )
        val defaults = Calibration()

        assertEquals(0.36f, defaults.browTriggerDelta, 0.001f)
        assertEquals(9.0f, defaults.yawTriggerDelta, 0.001f)
        assertEquals(9.0f, defaults.pitchTriggerDelta, 0.001f)
        assertEquals(defaults.browTriggerDelta, result.eyebrowThreshold, 0.001f)
        assertEquals(defaults.yawTriggerDelta, result.headYawThreshold, 0.001f)
        assertEquals(defaults.pitchTriggerDelta, result.headPitchThreshold, 0.001f)
    }

    @Test
    fun `clamps legacy neutral gaze values above 0_35 to zero when calibration is constructed`() {
        val legacy = Calibration(neutralGazeX = 0.92f, neutralGazeY = -0.44f)
        assertEquals(0f, legacy.neutralGazeX, 0.0001f)
        assertEquals(0f, legacy.neutralGazeY, 0.0001f)

        val borderLegacy = Calibration(neutralGazeX = 0.36f, neutralGazeY = -0.36f)
        assertEquals(0f, borderLegacy.neutralGazeX, 0.0001f)
        assertEquals(0f, borderLegacy.neutralGazeY, 0.0001f)

        val invalid = Calibration(neutralGazeX = Float.NaN, neutralGazeY = Float.POSITIVE_INFINITY)
        assertEquals(0f, invalid.neutralGazeX, 0.0001f)
        assertEquals(0f, invalid.neutralGazeY, 0.0001f)

        val sane = Calibration(neutralGazeX = 0.25f, neutralGazeY = -0.03f)
        assertEquals(0.25f, sane.neutralGazeX, 0.0001f)
        assertEquals(-0.03f, sane.neutralGazeY, 0.0001f)
        assertEquals(0.11f, Calibration.GAZE_ON_SCREEN_LIMIT, 0.0001f)
        assertEquals(0.09f, Calibration.DEFAULT_MAX_GAZE_X, 0.0001f)
        assertEquals(0.11f, Calibration.DEFAULT_MAX_GAZE_Y, 0.0001f)
    }

    @Test
    fun `step 2 eye rotation records max away and clamps gaze limits at 55 percent of peak`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample(gazeX = 0.03f, gazeY = 0.02f)),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = emptyList(),
                right = emptyList(),
                lookAway = listOf(
                    sample(gazeX = 0.15f, gazeY = 0.03f),
                    sample(gazeX = 0.28f, gazeY = 0.04f)
                )
            )
        )

        assertEquals(0.25f, result.maxGazeAwayX, 0.0001f)
        assertEquals(0.02f, result.maxGazeAwayY, 0.0001f)
        assertEquals(0.25f, result.peakGazeDelta, 0.0001f)
        assertEquals(0.11f, result.calibratedMaxGazeX, 0.0001f)
        assertEquals(0.07f, result.calibratedMaxGazeY, 0.0001f)
    }

    @Test
    fun `calibration math rejects an impossible resting iris ratio`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample(gazeX = 0.92f, gazeY = -0.44f)),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = emptyList(),
                right = emptyList()
            )
        )

        assertEquals(0f, result.neutralGazeX, 0.0001f)
        assertEquals(0f, result.neutralGazeY, 0.0001f)
    }

    @Test
    fun `scan validation requires clear movement in every gesture step`() {
        val neutral = sample(0.10f, 2f, -2f, 0.02f, 0.01f)
        val validEye = listOf(sample(gazeX = 0.09f), sample(gazeX = 0.11f), sample(gazeX = 0.08f))
        val validBrow = listOf(sample(eyebrow = 0.40f), sample(eyebrow = 0.44f), sample(eyebrow = 0.36f))
        val validLeft = listOf(sample(yaw = -10f), sample(yaw = -11f), sample(yaw = -12f))
        val validRight = listOf(sample(yaw = 10f), sample(yaw = 11f), sample(yaw = 12f))

        assertTrue(
            ScanQuality.validate(ScanStepKind.FACE_CENTER, List(3) { neutral }, neutral, 3).isValid
        )
        assertTrue(ScanQuality.validate(ScanStepKind.EYE_ROTATION, validEye, neutral).isValid)
        assertTrue(ScanQuality.validate(ScanStepKind.EYEBROW_RAISE, validBrow, neutral).isValid)
        assertTrue(ScanQuality.validate(ScanStepKind.HEAD_LEFT, validLeft, neutral).isValid)
        assertTrue(ScanQuality.validate(ScanStepKind.HEAD_RIGHT, validRight, neutral).isValid)
    }

    @Test
    fun `scan validation rejects small movement and lost face frames`() {
        val neutral = sample()

        assertFalse(ScanQuality.validate(ScanStepKind.FACE_CENTER, List(3) { neutral }, neutral, 2).isValid)
        assertFalse(
            ScanQuality.validate(
                ScanStepKind.EYE_ROTATION,
                listOf(sample(gazeX = 0.05f), sample(gazeX = 0.04f), sample(gazeX = 0.05f)),
                neutral
            ).isValid
        )
        assertFalse(
            ScanQuality.validate(
                ScanStepKind.EYEBROW_RAISE,
                listOf(sample(eyebrow = 0.20f), sample(eyebrow = 0.21f), sample(eyebrow = 0.22f)),
                neutral
            ).isValid
        )
        assertFalse(ScanQuality.validate(ScanStepKind.HEAD_LEFT, listOf(sample(yaw = -12f)), neutral).isValid)
    }

    @Test
    fun `gesture engine uses gentle fast hold cooldown and look away defaults`() {
        val calibration = Calibration()

        assertEquals(55L, calibration.holdDurationMs)
        assertEquals(550L, GestureEngine.DEFAULT_COOLDOWN_MS)
        assertEquals(700L, calibration.lookAwayPauseMs)
        assertEquals(120L, calibration.lookBackResumeMs)
    }

    @Test
    fun `gentle caps prevent stiff calibration thresholds`() {
        val stiff = Calibration(
            browTriggerDelta = 0.9f,
            yawTriggerDelta = 30f,
            pitchTriggerDelta = 30f,
            holdDurationMs = 400L,
            lookAwayPauseMs = 2500L,
            lookBackResumeMs = 800L
        ).gentle()

        assertEquals(0.36f, stiff.browTriggerDelta, 0.001f)
        assertEquals(0.22f, stiff.browReleaseDelta, 0.001f)
        assertEquals(9.0f, stiff.yawTriggerDelta, 0.001f)
        assertEquals(4.0f, stiff.yawReturnDelta, 0.001f)
        assertEquals(9.0f, stiff.pitchTriggerDelta, 0.001f)
        assertEquals(4.0f, stiff.pitchReleaseDelta, 0.001f)
        assertEquals(55L, stiff.holdDurationMs)
        assertEquals(700L, stiff.lookAwayPauseMs)
        assertEquals(120L, stiff.lookBackResumeMs)
    }
}
