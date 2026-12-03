package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals

/**
 * Pure-Kotlin detector for immediate head yaw gestures.
 *
 * Fires once after the head stays past [Calibration.yawTriggerDelta] for
 * [Calibration.holdDurationMs], without waiting for the head to return to centre.
 * Re-arms only after the yaw drops back within [Calibration.yawReturnDelta].
 */
abstract class HeadTurnDetector(
    gesture: GestureType,
    private val directionSign: Float,
    private val calibration: Calibration = Calibration(),
    triggerThresholdOverride: Float? = null,
    releaseThresholdOverride: Float? = null,
    holdDurationMsOverride: Long? = null
) : ThresholdHoldDetector(
    gesture = gesture,
    triggerThreshold = triggerThresholdOverride ?: calibration.yawTriggerDelta,
    releaseThreshold = releaseThresholdOverride ?: calibration.yawReturnDelta,
    holdDurationMs = holdDurationMsOverride ?: calibration.holdDurationMs
) {
    override fun measure(signals: FaceSignals): Float =
        (signals.yaw - calibration.yawBaseline) * directionSign
}
