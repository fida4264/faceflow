package com.example.faceflow.gestures

data class CalibrationSample(
    val eyebrow: Float,
    val yaw: Float,
    val pitch: Float
)

data class CalibrationInput(
    val neutral: List<CalibrationSample>,
    val eyebrows: List<CalibrationSample>,
    val nod: List<CalibrationSample>,
    val left: List<CalibrationSample>,
    val right: List<CalibrationSample>
)

data class GestureCalibrationResult(
    val neutralYaw: Float,
    val neutralPitch: Float,
    val neutralEyebrow: Float,
    val eyebrowThreshold: Float,
    val headYawThreshold: Float,
    val headPitchThreshold: Float,
    val peakEyebrowDelta: Float,
    val peakLeftYawDelta: Float,
    val peakRightYawDelta: Float,
    val peakPitchDelta: Float
)

object CalibrationMath {

    fun calculate(input: CalibrationInput): GestureCalibrationResult {
        val neutralYaw = average(input.neutral.map { it.yaw }, 0f)
        val neutralPitch = average(input.neutral.map { it.pitch }, 0f)
        val neutralEyebrow = average(input.neutral.map { it.eyebrow }, 0f)

        val peakEyebrowDelta = peakDelta(input.eyebrows, neutralEyebrow) { it.eyebrow }
        val peakLeftYawDelta = peakDelta(input.left, neutralYaw) { -it.yaw }
        val peakRightYawDelta = peakDelta(input.right, neutralYaw) { it.yaw }
        val peakPitchDelta = peakDelta(input.nod, neutralPitch) { it.pitch }

        val yawPeak = when {
            peakLeftYawDelta <= 0f -> peakRightYawDelta
            peakRightYawDelta <= 0f -> peakLeftYawDelta
            else -> minOf(peakLeftYawDelta, peakRightYawDelta)
        }

        return GestureCalibrationResult(
            neutralYaw = neutralYaw,
            neutralPitch = neutralPitch,
            neutralEyebrow = neutralEyebrow,
            eyebrowThreshold = thresholdFromPeak(
                peakEyebrowDelta,
                MIN_EYEBROW_THRESHOLD,
                MAX_EYEBROW_THRESHOLD,
                FALLBACK.browTriggerDelta
            ),
            headYawThreshold = thresholdFromPeak(
                yawPeak,
                MIN_ANGLE_THRESHOLD,
                MAX_ANGLE_THRESHOLD,
                FALLBACK.yawTriggerDelta
            ),
            headPitchThreshold = thresholdFromPeak(
                peakPitchDelta,
                MIN_ANGLE_THRESHOLD,
                MAX_ANGLE_THRESHOLD,
                FALLBACK.pitchTriggerDelta
            ),
            peakEyebrowDelta = peakEyebrowDelta,
            peakLeftYawDelta = peakLeftYawDelta,
            peakRightYawDelta = peakRightYawDelta,
            peakPitchDelta = peakPitchDelta
        )
    }

    fun average(values: List<Float>, fallback: Float = 0f): Float {
        if (values.isEmpty()) return fallback
        return values.sum() / values.size
    }

    fun peakDelta(
        samples: List<CalibrationSample>,
        baseline: Float,
        selector: (CalibrationSample) -> Float
    ): Float {
        if (samples.isEmpty()) return 0f
        return samples.maxOf { selector(it) - baseline }.coerceAtLeast(0f)
    }

    private fun thresholdFromPeak(
        peak: Float,
        minimum: Float,
        maximum: Float,
        fallback: Float
    ): Float {
        if (peak <= 0f) return fallback
        return (peak * PEAK_RATIO).coerceIn(minimum, maximum)
    }

    private val FALLBACK = Calibration()

    private const val PEAK_RATIO = 0.65f
    private const val MIN_EYEBROW_THRESHOLD = 0.05f
    private const val MAX_EYEBROW_THRESHOLD = 0.95f
    private const val MIN_ANGLE_THRESHOLD = 3f
    private const val MAX_ANGLE_THRESHOLD = 45f
}
