package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType

/**
 * Detects a physical head turn to the user's right (positive front-camera yaw).
 */
class HeadRightDetector(
    calibration: Calibration = Calibration(),
    triggerThreshold: Float = DEFAULT_TRIGGER_DEGREES,
    releaseThreshold: Float = DEFAULT_REARM_DEGREES,
    holdDurationMs: Long = DEFAULT_HOLD_MS
) : HeadTurnDetector(
    gesture = GestureType.HEAD_RIGHT,
    directionSign = 1f,
    calibration = calibration,
    triggerThresholdOverride = triggerThreshold,
    releaseThresholdOverride = releaseThreshold,
    holdDurationMsOverride = holdDurationMs
) {
    companion object {
        const val DEFAULT_TRIGGER_DEGREES = 7.5f
        const val DEFAULT_REARM_DEGREES = 3.2f
        const val DEFAULT_HOLD_MS = 45L
    }
}
