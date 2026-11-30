package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import kotlin.math.abs

/**
 * Detects a downward nod as positive pitch rising past [Calibration.pitchTriggerDelta]
 * for [Calibration.holdDurationMs], then re-arms below [Calibration.pitchReleaseDelta].
 * Pure Kotlin for JVM unit testing.
 */
class NodDownDetector(
    private val calibration: Calibration = Calibration()
) : ThresholdHoldDetector(
    gesture = GestureType.NOD_DOWN,
    triggerThreshold = calibration.pitchTriggerDelta,
    releaseThreshold = calibration.pitchReleaseDelta,
    holdDurationMs = calibration.holdDurationMs
) {
    override fun measure(signals: FaceSignals): Float =
        signals.pitch - calibration.pitchBaseline

    override fun isSuppressed(signals: FaceSignals): Boolean =
        abs(signals.yaw - calibration.yawBaseline) > calibration.crossAxisYawSuppressionDeg
}
