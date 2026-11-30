package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.LookAwayDetector
import com.example.faceflow.vision.FaceSignals
import kotlin.math.abs

/**
 * Runs all registered gesture detectors, maintains a dynamic resting neutral
 * yaw/pitch baseline (captured over the first ~500 ms after tracking starts or
 * face re-acquisition, and slowly adapted while near neutral), and enforces a
 * global cooldown between emitted events. Look-away auto-pause/resume is handled
 * by [LookAwayDetector] and takes priority over physical gestures.
 */
class GestureEngine(
    private val detectors: List<GestureDetector>,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val calibration: Calibration = Calibration(),
    private val lookAwayDetector: LookAwayDetector = LookAwayDetector(calibration)
) {
    private var lastFiredTimestampMs: Long = NO_PREVIOUS_EVENT

    private var captureStartMs: Long = NO_CAPTURE_START
    private var yawSampleSum: Float = 0f
    private var pitchSampleSum: Float = 0f
    private var sampleCount: Int = 0
    private var isBaselineReady: Boolean = false
    private var lastBaselineUpdateMs: Long = NO_CAPTURE_START

    var neutralYawBaseline: Float = 0f
        private set
    var neutralPitchBaseline: Float = 0f
        private set

    fun process(signals: FaceSignals): GestureEvent? {
        // Look-away must see every frame, even when the face is lost, and must not
        // consume the directional gesture cooldown.
        val isLookingAway = !signals.faceFound ||
            abs(signals.yaw) > LOOK_AWAY_ANGLE_DEG ||
            abs(signals.pitch) > LOOK_AWAY_ANGLE_DEG
        val lookAwaySignals = signals.copy(faceFound = !isLookingAway)
        val lookAwayGesture = lookAwayDetector.detect(lookAwaySignals)
        if (lookAwayGesture != null) {
            return GestureEvent(gesture = lookAwayGesture, timestampMs = signals.timestampMs)
        }

        if (!signals.faceFound) {
            resetBaselineState()
            for (detector in detectors) {
                detector.detect(signals)
            }
            return null
        }

        if (!isBaselineReady) {
            if (calibration.neutralBaselineCaptureMs <= 0L) {
                neutralYawBaseline = 0f
                neutralPitchBaseline = 0f
                isBaselineReady = true
                lastBaselineUpdateMs = signals.timestampMs
            } else {
                if (captureStartMs == NO_CAPTURE_START) {
                    captureStartMs = signals.timestampMs
                }

                val elapsedMs = signals.timestampMs - captureStartMs
                if (elapsedMs < calibration.neutralBaselineCaptureMs) {
                    yawSampleSum += signals.yaw
                    pitchSampleSum += signals.pitch
                    sampleCount++
                    neutralYawBaseline = yawSampleSum / sampleCount
                    neutralPitchBaseline = pitchSampleSum / sampleCount
                    return null
                }

                if (sampleCount > 0) {
                    neutralYawBaseline = yawSampleSum / sampleCount
                    neutralPitchBaseline = pitchSampleSum / sampleCount
                } else {
                    neutralYawBaseline = signals.yaw
                    neutralPitchBaseline = signals.pitch
                }
                isBaselineReady = true
                lastBaselineUpdateMs = signals.timestampMs
            }
        }

        val deltaYaw = signals.yaw - neutralYawBaseline
        val deltaPitch = signals.pitch - neutralPitchBaseline
        val normalizedSignals = signals.copy(
            yaw = deltaYaw,
            pitch = deltaPitch
        )

        // Slowly adapt baseline while near neutral so gradual posture shifts don't false-trigger.
        val dtMs = (signals.timestampMs - lastBaselineUpdateMs).coerceAtLeast(0L)
        lastBaselineUpdateMs = signals.timestampMs
        if (
            calibration.neutralBaselineCaptureMs > 0L &&
            calibration.neutralAdaptTauMs > 0L &&
            dtMs > 0L &&
            abs(deltaYaw) <= calibration.nearNeutralYawDeg &&
            abs(deltaPitch) <= calibration.nearNeutralPitchDeg
        ) {
            val alpha = (dtMs.toFloat() / calibration.neutralAdaptTauMs.toFloat())
                .coerceIn(0f, MAX_BASELINE_ADAPT_ALPHA)
            neutralYawBaseline += alpha * deltaYaw
            neutralPitchBaseline += alpha * deltaPitch
        }

        // Always feed signals to every detector so internal hold/hysteresis state stays accurate.
        var detectedGesture: GestureType? = null
        for (detector in detectors) {
            val result = detector.detect(normalizedSignals)
            if (detectedGesture == null && result != null) {
                detectedGesture = result
            }
        }

        val gesture = detectedGesture ?: return null
        val inCooldown = lastFiredTimestampMs != NO_PREVIOUS_EVENT &&
            (signals.timestampMs - lastFiredTimestampMs) < cooldownMs
        if (inCooldown) {
            return null
        }

        lastFiredTimestampMs = signals.timestampMs
        return GestureEvent(gesture = gesture, timestampMs = signals.timestampMs)
    }

    fun reset() {
        lastFiredTimestampMs = NO_PREVIOUS_EVENT
        resetBaselineState()
        lookAwayDetector.reset()
        detectors.forEach { it.reset() }
    }

    private fun resetBaselineState() {
        captureStartMs = NO_CAPTURE_START
        yawSampleSum = 0f
        pitchSampleSum = 0f
        sampleCount = 0
        isBaselineReady = false
        lastBaselineUpdateMs = NO_CAPTURE_START
        neutralYawBaseline = 0f
        neutralPitchBaseline = 0f
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 550L
        private const val NO_PREVIOUS_EVENT = Long.MIN_VALUE
        private const val NO_CAPTURE_START = Long.MIN_VALUE
        private const val MAX_BASELINE_ADAPT_ALPHA = 0.25f
        private const val LOOK_AWAY_ANGLE_DEG = 35f
    }
}
