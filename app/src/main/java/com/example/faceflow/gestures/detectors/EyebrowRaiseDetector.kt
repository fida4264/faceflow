package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import kotlin.math.abs

/**
 * Detects an intentional eyebrow raise from the browInnerUp blendshape.
 * Pure Kotlin (no Android imports) for fast JVM unit testing.
 */
class EyebrowRaiseDetector(
    private val calibration: Calibration = Calibration()
) : ThresholdHoldDetector(
    gesture = GestureType.EYEBROW_RAISE,
    triggerThreshold = calibration.browTriggerDelta,
    releaseThreshold = calibration.browReleaseDelta,
    holdDurationMs = calibration.holdDurationMs
) {
    override fun measure(signals: FaceSignals): Float =
        signals.blendshapes[BLENDSHAPE_BROW_INNER_UP] ?: 0f

    override fun isSuppressed(signals: FaceSignals): Boolean =
        abs(signals.yaw - calibration.yawBaseline) > calibration.crossAxisYawSuppressionDeg

    companion object {
        const val BLENDSHAPE_BROW_INNER_UP = "browInnerUp"
        const val BLENDSHAPE_BROW_OUTER_UP_LEFT = "browOuterUpLeft"
        const val BLENDSHAPE_BROW_OUTER_UP_RIGHT = "browOuterUpRight"

        fun computeBrowScore(blendshapes: Map<String, Float>): Float {
            val inner = blendshapes[BLENDSHAPE_BROW_INNER_UP] ?: 0f
            val outerLeft = blendshapes[BLENDSHAPE_BROW_OUTER_UP_LEFT] ?: 0f
            val outerRight = blendshapes[BLENDSHAPE_BROW_OUTER_UP_RIGHT] ?: 0f
            return 0.6f * inner + 0.2f * outerLeft + 0.2f * outerRight
        }
    }
}
