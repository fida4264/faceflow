package com.example.faceflow.gestures

/**
 * Per-user baselines and thresholds for gesture detectors.
 * Phases 1-2 use fixed defaults; Phase 3 will populate these from calibration.
 */
data class Calibration(
    val browTriggerDelta: Float = 0.45f,
    val browReleaseDelta: Float = 0.25f,
    val yawBaseline: Float = 0.0f,
    val yawTriggerDelta: Float = 12.0f,
    val yawReturnDelta: Float = 6.0f,
    val pitchBaseline: Float = 0.0f,
    val pitchTriggerDelta: Float = 12.0f,
    val pitchReleaseDelta: Float = 6.0f,
    val holdDurationMs: Long = 80L,
    val crossAxisYawSuppressionDeg: Float = 25.0f,
    val crossAxisPitchRateDegPerSec: Float = 90.0f,
    val crossAxisPitchHoldoverMs: Long = 100L,
    val neutralBaselineCaptureMs: Long = 500L,
    val neutralAdaptTauMs: Long = 2000L,
    val nearNeutralYawDeg: Float = 8.0f,
    val nearNeutralPitchDeg: Float = 8.0f,
    val lookAwayPauseMs: Long = 1200L,
    val lookBackResumeMs: Long = 250L
)
