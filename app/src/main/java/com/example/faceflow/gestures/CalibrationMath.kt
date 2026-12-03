package com.example.faceflow.gestures

import kotlin.math.abs

data class CalibrationSample(
    val eyebrow: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f
)

data class CalibrationInput(
    val neutral: List<CalibrationSample>,
    val eyebrows: List<CalibrationSample>,
    val nod: List<CalibrationSample>,
    val left: List<CalibrationSample>,
    val right: List<CalibrationSample>,
    val lookAway: List<CalibrationSample> = emptyList()
)

data class GestureCalibrationResult(
    val neutralYaw: Float,
    val neutralPitch: Float,
    val neutralEyebrow: Float,
    val neutralGazeX: Float = 0f,
    val neutralGazeY: Float = 0f,
    val eyebrowThreshold: Float,
    val headYawThreshold: Float,
    val headPitchThreshold: Float,
    val gazeThreshold: Float = Calibration.DEFAULT_MAX_GAZE_Y,
    val peakEyebrowDelta: Float,
    val peakLeftYawDelta: Float,
    val peakRightYawDelta: Float,
    val peakPitchDelta: Float,
    val peakGazeDelta: Float = 0f,
    val maxGazeAwayX: Float = 0f,
    val maxGazeAwayY: Float = 0f,
    val calibratedMaxGazeX: Float = Calibration.DEFAULT_MAX_GAZE_X,
    val calibratedMaxGazeY: Float = Calibration.DEFAULT_MAX_GAZE_Y
)

enum class ScanStepKind {
    FACE_CENTER,
    EYE_ROTATION,
    EYEBROW_RAISE,
    HEAD_LEFT,
    HEAD_RIGHT
}

data class ScanQualityResult(
    val isValid: Boolean,
    val reason: String? = null
)

object ScanQuality {
    const val MIN_VALID_FRAMES = 3
    const val MIN_BROW_DELTA = 0.25f
    const val MIN_YAW_DELTA = 8f
    const val MIN_EYE_GAZE_DELTA = 0.06f

    fun validate(
        step: ScanStepKind,
        samples: List<CalibrationSample>,
        neutral: CalibrationSample,
        validSignatureCount: Int = 0
    ): ScanQualityResult {
        if (samples.size < MIN_VALID_FRAMES) {
            return ScanQualityResult(false, "Not enough clean frames")
        }

        val delta = when (step) {
            ScanStepKind.FACE_CENTER -> {
                if (validSignatureCount >= MIN_VALID_FRAMES) return ScanQualityResult(true)
                return ScanQualityResult(false, "Face geometry was not clear")
            }

            ScanStepKind.EYE_ROTATION -> CalibrationMath.peakDelta(samples, 0f) { sample ->
                maxOf(
                    abs(sample.gazeX - neutral.gazeX),
                    abs(sample.gazeY - neutral.gazeY)
                )
            } to MIN_EYE_GAZE_DELTA

            ScanStepKind.EYEBROW_RAISE ->
                CalibrationMath.peakDelta(samples, neutral.eyebrow) { it.eyebrow } to MIN_BROW_DELTA

            ScanStepKind.HEAD_LEFT ->
                CalibrationMath.peakDelta(samples, -neutral.yaw) { -it.yaw } to MIN_YAW_DELTA

            ScanStepKind.HEAD_RIGHT ->
                CalibrationMath.peakDelta(samples, neutral.yaw) { it.yaw } to MIN_YAW_DELTA
        }

        return if (delta.first >= delta.second) {
            ScanQualityResult(true)
        } else {
            ScanQualityResult(false, "Movement too small")
        }
    }
}

object CalibrationMath {

    fun calculate(input: CalibrationInput): GestureCalibrationResult {
        val neutralYaw = average(input.neutral.map { it.yaw }, 0f)
        val neutralPitch = average(input.neutral.map { it.pitch }, 0f)
        val neutralEyebrow = average(input.neutral.map { it.eyebrow }, 0f)
        val neutralGazeX = Calibration.sanitizeNeutralGaze(average(input.neutral.map { it.gazeX }, 0f))
        val neutralGazeY = Calibration.sanitizeNeutralGaze(average(input.neutral.map { it.gazeY }, 0f))

        val peakEyebrowDelta = peakDelta(input.eyebrows, neutralEyebrow) { it.eyebrow }
        val peakLeftYawDelta = peakDelta(input.left, -neutralYaw) { -it.yaw }
        val peakRightYawDelta = peakDelta(input.right, neutralYaw) { it.yaw }
        val peakPitchDelta = peakDelta(input.nod, neutralPitch) { it.pitch }
        val maxGazeAwayX = peakDelta(input.lookAway, 0f) { abs(it.gazeX - neutralGazeX) }
        val maxGazeAwayY = peakDelta(input.lookAway, 0f) { abs(it.gazeY - neutralGazeY) }
        val peakGazeDelta = maxOf(maxGazeAwayX, maxGazeAwayY)

        val yawPeak = when {
            peakLeftYawDelta <= 0f -> peakRightYawDelta
            peakRightYawDelta <= 0f -> peakLeftYawDelta
            else -> minOf(peakLeftYawDelta, peakRightYawDelta)
        }

        val calibratedMaxGazeX = gazeLimit(maxGazeAwayX, Calibration.DEFAULT_MAX_GAZE_X)
        val calibratedMaxGazeY = gazeLimit(maxGazeAwayY, Calibration.DEFAULT_MAX_GAZE_Y)

        return GestureCalibrationResult(
            neutralYaw = neutralYaw,
            neutralPitch = neutralPitch,
            neutralEyebrow = neutralEyebrow,
            neutralGazeX = neutralGazeX,
            neutralGazeY = neutralGazeY,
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
            gazeThreshold = calibratedMaxGazeY,
            peakEyebrowDelta = peakEyebrowDelta,
            peakLeftYawDelta = peakLeftYawDelta,
            peakRightYawDelta = peakRightYawDelta,
            peakPitchDelta = peakPitchDelta,
            peakGazeDelta = peakGazeDelta,
            maxGazeAwayX = maxGazeAwayX,
            maxGazeAwayY = maxGazeAwayY,
            calibratedMaxGazeX = calibratedMaxGazeX,
            calibratedMaxGazeY = calibratedMaxGazeY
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

    private fun gazeLimit(peak: Float, fallback: Float): Float {
        if (peak <= 0f) return fallback
        return (peak * GAZE_PEAK_RATIO).coerceIn(
            Calibration.MIN_MAX_GAZE_Y,
            Calibration.MAX_MAX_GAZE_Y
        )
    }

    private val FALLBACK = Calibration()

    private const val PEAK_RATIO = 0.50f
    private const val GAZE_PEAK_RATIO = 0.55f
    private const val MIN_EYEBROW_THRESHOLD = 0.20f
    private const val MAX_EYEBROW_THRESHOLD = Calibration.DEFAULT_BROW_TRIGGER
    private const val MIN_ANGLE_THRESHOLD = 5f
    private const val MAX_ANGLE_THRESHOLD = Calibration.DEFAULT_HEAD_TRIGGER
}
