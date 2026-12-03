package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.GestureDetector
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals

/**
 * Shared pure-Kotlin state machine for gestures that fire once after a signal
 * stays above [triggerThreshold] for [holdDurationMs], then require hysteresis
 * drop below [releaseThreshold] before firing again.
 */
abstract class ThresholdHoldDetector(
    private val gesture: GestureType,
    private val triggerThreshold: Float,
    private val releaseThreshold: Float,
    private val holdDurationMs: Long
) : GestureDetector {

    private enum class State {
        IDLE,
        HOLDING,
        TRIGGERED
    }

    private var state: State = State.IDLE
    private var holdStartMs: Long = 0L

    protected abstract fun measure(signals: FaceSignals): Float

    protected open fun isSuppressed(signals: FaceSignals): Boolean = false

    protected open fun isReleased(signals: FaceSignals, value: Float): Boolean =
        value <= releaseThreshold

    override fun detect(signals: FaceSignals): GestureType? {
        if (!signals.faceFound) {
            reset()
            return null
        }

        val value = measure(signals)
        val suppressed = isSuppressed(signals)

        return when (state) {
            State.IDLE -> {
                if (suppressed) {
                    null
                } else if (value >= triggerThreshold) {
                    if (holdDurationMs <= 0L) {
                        state = State.TRIGGERED
                        gesture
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
                    suppressed || value < triggerThreshold -> {
                        state = State.IDLE
                        holdStartMs = 0L
                        null
                    }

                    signals.timestampMs - holdStartMs >= holdDurationMs -> {
                        state = State.TRIGGERED
                        gesture
                    }

                    else -> null
                }
            }

            State.TRIGGERED -> {
                if (isReleased(signals, value)) {
                    state = State.IDLE
                }
                null
            }
        }
    }

    override fun normalizedMargin(signals: FaceSignals): Float {
        val overshoot = measure(signals) - triggerThreshold
        return overshoot / maxOf(kotlin.math.abs(triggerThreshold), 0.001f)
    }

    override fun isNeutral(signals: FaceSignals): Boolean =
        !signals.faceFound || measure(signals) <= releaseThreshold

    override fun isBelowTriggerFraction(signals: FaceSignals, fraction: Float): Boolean =
        !signals.faceFound || measure(signals) <= triggerThreshold * fraction

    override fun reset() {
        state = State.IDLE
        holdStartMs = 0L
    }
}
