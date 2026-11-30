package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureDetector
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals

/**
 * Detects an intentional eyebrow raise using MediaPipe brow blendshapes.
 * Pure Kotlin (no Android imports) for fast JVM unit testing.
 */
class EyebrowRaiseDetector(
    private val calibration: Calibration = Calibration()
) : GestureDetector {

    private enum class State {
        IDLE,
        HOLDING,
        TRIGGERED
    }

    private var state: State = State.IDLE
    private var holdStartMs: Long = 0L

    override fun detect(signals: FaceSignals): GestureType? {
        if (!signals.faceFound) {
            reset()
            return null
        }

        val score = computeBrowScore(signals.blendshapes)
        val triggerThreshold = calibration.browBaseline + calibration.browTriggerDelta
        val releaseThreshold = calibration.browBaseline + calibration.browReleaseDelta

        return when (state) {
            State.IDLE -> {
                if (score >= triggerThreshold) {
                    if (calibration.holdDurationMs <= 0L) {
                        state = State.TRIGGERED
                        GestureType.EYEBROW_RAISE
                    } else {
                        state = State.HOLDING
                        holdStartMs = signals.timestampMs
                        null
                    }
                } else {
                    null
                }
            }

            State.HOLDING -> {
                when {
                    score < triggerThreshold -> {
                        state = State.IDLE
                        null
                    }

                    signals.timestampMs - holdStartMs >= calibration.holdDurationMs -> {
                        state = State.TRIGGERED
                        GestureType.EYEBROW_RAISE
                    }

                    else -> null
                }
            }

            State.TRIGGERED -> {
                // Require the brows to drop back below the lower release threshold (hysteresis)
                // before another raise can be detected.
                if (score <= releaseThreshold) {
                    state = State.IDLE
                }
                null
            }
        }
    }

    override fun reset() {
        state = State.IDLE
        holdStartMs = 0L
    }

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
