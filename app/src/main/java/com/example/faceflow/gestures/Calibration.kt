package com.example.faceflow.gestures

/**
 * Per-user baselines and thresholds for gesture detectors.
 * Phase 1 uses fixed defaults; Phase 3 will populate these from calibration.
 */
data class Calibration(
    val browBaseline: Float = 0.0f,
    val browTriggerDelta: Float = 0.32f,
    val browReleaseDelta: Float = 0.16f,
    val holdDurationMs: Long = 150L
)
