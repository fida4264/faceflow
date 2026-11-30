package com.example.faceflow.gestures

import com.example.faceflow.vision.FaceSignals

/**
 * Runs all registered gesture detectors and enforces a global cooldown
 * between emitted events so accidental back-to-back triggers are suppressed.
 */
class GestureEngine(
    private val detectors: List<GestureDetector>,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var lastFiredTimestampMs: Long = NO_PREVIOUS_EVENT

    fun process(signals: FaceSignals): GestureEvent? {
        // Always feed signals to every detector so internal hold/hysteresis state stays accurate.
        var detectedGesture: GestureType? = null
        for (detector in detectors) {
            val result = detector.detect(signals)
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
        detectors.forEach { it.reset() }
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 800L
        private const val NO_PREVIOUS_EVENT = Long.MIN_VALUE
    }
}
