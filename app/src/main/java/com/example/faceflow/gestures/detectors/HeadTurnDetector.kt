package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals
import kotlin.math.abs

/**
 * Pure-Kotlin detector for immediate head yaw gestures.
 *
 * Fires once after the head has stayed past [Calibration.yawTriggerDelta] for
 * [Calibration.holdDurationMs], without waiting for the head to return to centre.
 * Re-arms only after the yaw drops back within [Calibration.yawReturnDelta].
 */
abstract class HeadTurnDetector(
    gesture: GestureType,
    private val directionSign: Float,
    private val calibration: Calibration = Calibration()
) : ThresholdHoldDetector(
    gesture = gesture,
    triggerThreshold = calibration.yawTriggerDelta,
    releaseThreshold = calibration.yawReturnDelta,
    holdDurationMs = calibration.holdDurationMs
) {
    private var previousPitch: Float? = null
    private var previousTimestampMs: Long? = null
    private var lastPitchChangeMs: Long = NO_PITCH_CHANGE

    override fun measure(signals: FaceSignals): Float =
        (signals.yaw - calibration.yawBaseline) * directionSign

    override fun isSuppressed(signals: FaceSignals): Boolean =
        isPitchActivelyChanging(signals)

    private fun isPitchActivelyChanging(signals: FaceSignals): Boolean {
        val prevPitch = previousPitch
        val prevTs = previousTimestampMs
        val pitch = signals.pitch - calibration.pitchBaseline
        previousPitch = pitch
        previousTimestampMs = signals.timestampMs

        var changingNow = false
        if (prevPitch != null && prevTs != null) {
            val pitchDelta = abs(pitch - prevPitch)
            val dtMs = signals.timestampMs - prevTs
            changingNow = if (dtMs > 0L) {
                (pitchDelta * 1000f / dtMs) >= calibration.crossAxisPitchRateDegPerSec
            } else {
                pitchDelta >= MIN_INSTANT_PITCH_DELTA_DEG
            }
            if (changingNow) {
                lastPitchChangeMs = signals.timestampMs
            }
        }

        if (changingNow) return true
        return lastPitchChangeMs != NO_PITCH_CHANGE &&
            (signals.timestampMs - lastPitchChangeMs) < calibration.crossAxisPitchHoldoverMs
    }

    override fun reset() {
        super.reset()
        previousPitch = null
        previousTimestampMs = null
        lastPitchChangeMs = NO_PITCH_CHANGE
    }

    companion object {
        private const val NO_PITCH_CHANGE = Long.MIN_VALUE
        private const val MIN_INSTANT_PITCH_DELTA_DEG = 12.0f
    }
}
