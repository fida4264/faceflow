package com.example.faceflow.gestures

/**
 * Per-user baselines and thresholds for gesture detectors.
 *
 * Thresholds are intentionally gentle defaults. Calibration may still capture the
 * resting pose and gaze limits, but it can never make a gesture stiffer than these
 * values thanks to [gentle].
 */
data class Calibration(
    val browTriggerDelta: Float = DEFAULT_BROW_TRIGGER,
    val browReleaseDelta: Float = DEFAULT_BROW_RELEASE,
    var yawBaseline: Float = 0.0f,
    val yawTriggerDelta: Float = DEFAULT_HEAD_TRIGGER,
    val yawReturnDelta: Float = DEFAULT_HEAD_RELEASE,
    var pitchBaseline: Float = 0.0f,
    val pitchTriggerDelta: Float = DEFAULT_HEAD_TRIGGER,
    val pitchReleaseDelta: Float = DEFAULT_HEAD_RELEASE,
    val holdDurationMs: Long = DEFAULT_HOLD_DURATION_MS,
    val neutralBaselineCaptureMs: Long = 500L,
    val lookAwayPauseMs: Long = DEFAULT_LOOK_AWAY_PAUSE_MS,
    val lookBackResumeMs: Long = DEFAULT_LOOK_BACK_RESUME_MS,
    var neutralGazeX: Float = 0f,
    var neutralGazeY: Float = 0f,
    var gazeTriggerDelta: Float = DEFAULT_MAX_GAZE_Y,
    var calibratedMaxGazeX: Float = DEFAULT_MAX_GAZE_X,
    var calibratedMaxGazeY: Float = DEFAULT_MAX_GAZE_Y,
    val hasCalibratedNeutral: Boolean = false
) {
    init {
        neutralGazeX = sanitizeNeutralGaze(neutralGazeX)
        neutralGazeY = sanitizeNeutralGaze(neutralGazeY)
        gazeTriggerDelta = sanitizeGazeThreshold(gazeTriggerDelta)
        calibratedMaxGazeX = sanitizeMaxGazeX(calibratedMaxGazeX)
        calibratedMaxGazeY = sanitizeMaxGazeY(calibratedMaxGazeY)
        yawBaseline = sanitizeAngle(yawBaseline)
        pitchBaseline = sanitizeAngle(pitchBaseline)
    }

    /**
     * Caps calibration-derived values so a saved or profile calibration can never
     * re-introduce stiff thresholds, long holds, or slow look-away resume timers.
     */
    fun gentle(): Calibration = copy(
        browTriggerDelta = browTriggerDelta.coerceIn(MIN_BROW_TRIGGER, MAX_BROW_TRIGGER),
        browReleaseDelta = DEFAULT_BROW_RELEASE,
        yawTriggerDelta = yawTriggerDelta.coerceIn(MIN_HEAD_TRIGGER, MAX_HEAD_TRIGGER),
        yawReturnDelta = DEFAULT_HEAD_RELEASE,
        pitchTriggerDelta = pitchTriggerDelta.coerceIn(MIN_HEAD_TRIGGER, MAX_HEAD_TRIGGER),
        pitchReleaseDelta = DEFAULT_HEAD_RELEASE,
        holdDurationMs = holdDurationMs.coerceIn(0L, DEFAULT_HOLD_DURATION_MS),
        lookAwayPauseMs = DEFAULT_LOOK_AWAY_PAUSE_MS,
        lookBackResumeMs = DEFAULT_LOOK_BACK_RESUME_MS
    )

    companion object {
        const val DEFAULT_BROW_TRIGGER = 0.36f
        const val DEFAULT_BROW_RELEASE = 0.22f
        const val DEFAULT_HEAD_TRIGGER = 9.0f
        const val DEFAULT_HEAD_RELEASE = 4.0f
        const val DEFAULT_HOLD_DURATION_MS = 55L
        const val DEFAULT_LOOK_AWAY_PAUSE_MS = 700L
        const val DEFAULT_LOOK_BACK_RESUME_MS = 120L

        private const val MIN_BROW_TRIGGER = 0.15f
        private const val MAX_BROW_TRIGGER = DEFAULT_BROW_TRIGGER
        private const val MIN_HEAD_TRIGGER = 3.0f
        private const val MAX_HEAD_TRIGGER = DEFAULT_HEAD_TRIGGER

        /** Default iris offset limits; enrollment adapts these to the user's gentle eye rotation. */
        const val DEFAULT_MAX_GAZE_X = 0.09f
        const val DEFAULT_MAX_GAZE_Y = 0.11f
        const val MIN_MAX_GAZE_X = 0.07f
        const val MAX_MAX_GAZE_X = 0.11f
        const val MIN_MAX_GAZE_Y = 0.07f
        const val MAX_MAX_GAZE_Y = 0.11f
        const val MAX_NEUTRAL_GAZE_OFFSET = 0.35f
        const val GAZE_ON_SCREEN_LIMIT = DEFAULT_MAX_GAZE_Y

        private const val MAX_NEUTRAL_ANGLE_DEG = 45f

        /** Legacy values such as 0.92 came from broken iris ratios; treat > 0.35f as unset. */
        fun sanitizeNeutralGaze(value: Float): Float =
            if (value.isFinite() && kotlin.math.abs(value) <= MAX_NEUTRAL_GAZE_OFFSET) value else 0f

        fun sanitizeGazeThreshold(value: Float): Float =
            if (value.isFinite()) {
                value.coerceIn(MIN_MAX_GAZE_Y, MAX_MAX_GAZE_Y)
            } else {
                DEFAULT_MAX_GAZE_Y
            }

        fun sanitizeMaxGazeX(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_MAX_GAZE_X, MAX_MAX_GAZE_X) else DEFAULT_MAX_GAZE_X

        fun sanitizeMaxGazeY(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_MAX_GAZE_Y, MAX_MAX_GAZE_Y) else DEFAULT_MAX_GAZE_Y

        private fun sanitizeAngle(value: Float): Float =
            if (value.isFinite()) value.coerceIn(-MAX_NEUTRAL_ANGLE_DEG, MAX_NEUTRAL_ANGLE_DEG) else 0f
    }
}
