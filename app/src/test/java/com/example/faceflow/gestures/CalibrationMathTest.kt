package com.example.faceflow.gestures

import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationMathTest {

    private fun sample(
        eyebrow: Float = 0f,
        yaw: Float = 0f,
        pitch: Float = 0f
    ) = CalibrationSample(eyebrow = eyebrow, yaw = yaw, pitch = pitch)

    @Test
    fun `averages neutral pose samples`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample(0.10f, 2f, -2f), sample(0.20f, 4f, -4f)),
                eyebrows = emptyList(),
                nod = emptyList(),
                left = emptyList(),
                right = emptyList()
            )
        )

        assertEquals(3f, result.neutralYaw, 0.001f)
        assertEquals(-3f, result.neutralPitch, 0.001f)
        assertEquals(0.15f, result.neutralEyebrow, 0.001f)
    }

    @Test
    fun `uses 65 percent of each peak movement for thresholds`() {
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
        assertEquals(0.4875f, result.eyebrowThreshold, 0.001f)

        assertEquals(10f, result.peakLeftYawDelta, 0.001f)
        assertEquals(12f, result.peakRightYawDelta, 0.001f)
        assertEquals(6.5f, result.headYawThreshold, 0.001f)

        assertEquals(16f, result.peakPitchDelta, 0.001f)
        assertEquals(10.4f, result.headPitchThreshold, 0.001f)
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
        assertEquals(13f, result.headYawThreshold, 0.001f)
    }

    @Test
    fun `clamps thresholds to safe ranges`() {
        val result = CalibrationMath.calculate(
            CalibrationInput(
                neutral = listOf(sample()),
                eyebrows = listOf(sample(eyebrow = 1.5f)),
                nod = listOf(sample(pitch = 100f)),
                left = listOf(sample(yaw = -100f)),
                right = listOf(sample(yaw = 100f))
            )
        )

        assertEquals(0.95f, result.eyebrowThreshold, 0.001f)
        assertEquals(45f, result.headYawThreshold, 0.001f)
        assertEquals(45f, result.headPitchThreshold, 0.001f)
    }

    @Test
    fun `falls back to default thresholds when a step has no samples`() {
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

        assertEquals(defaults.browTriggerDelta, result.eyebrowThreshold, 0.001f)
        assertEquals(defaults.yawTriggerDelta, result.headYawThreshold, 0.001f)
        assertEquals(defaults.pitchTriggerDelta, result.headPitchThreshold, 0.001f)
    }
}
