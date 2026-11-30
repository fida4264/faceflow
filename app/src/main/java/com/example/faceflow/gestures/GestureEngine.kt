package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.gestures.detectors.HeadLeftDetector
import com.example.faceflow.gestures.detectors.HeadRightDetector
import com.example.faceflow.gestures.detectors.LookAwayDetector
import com.example.faceflow.gestures.detectors.NodDownDetector
import com.example.faceflow.security.FaceAuthConfig
import com.example.faceflow.security.FaceAuthGate
import com.example.faceflow.security.FaceAuthState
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
    calibration: Calibration = Calibration(),
    detectors: List<GestureDetector>? = null,
    cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    lookAwayDetector: LookAwayDetector? = null,
    faceAuthConfig: FaceAuthConfig = FaceAuthConfig()
) {
    private var activeCalibration: Calibration = calibration
    private var detectors: List<GestureDetector> = detectors ?: createDetectors(calibration)
    private var activeCooldownMs: Long = cooldownMs
    private var activeLookAwayDetector: LookAwayDetector = lookAwayDetector ?: LookAwayDetector(calibration)
    private var lookAwayEnabled: Boolean = true
    private var enabledGestureTypes: Set<GestureType> = DEFAULT_GESTURES.toSet()
    private var currentFaceAuthConfig: FaceAuthConfig = faceAuthConfig
    private var faceAuthGate = FaceAuthGate(faceAuthConfig)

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

    val authState: FaceAuthState
        get() = faceAuthGate.state

    val faceAuthMatchScore: Float
        get() = faceAuthGate.lastMatchScore

    fun process(signals: FaceSignals): GestureEvent? {
        // An unrecognized face must not reach any detector, including look-away.
        if (!faceAuthGate.isGestureAllowed(signals)) {
            resetBaselineState()
            activeLookAwayDetector.reset()
            detectors.forEach { it.reset() }
            return null
        }

        // Look-away must see every frame, even when the face is lost, and must not
        // consume the directional gesture cooldown.
        val isLookingAway = !signals.faceFound ||
            abs(signals.yaw) > LOOK_AWAY_ANGLE_DEG ||
            abs(signals.pitch) > LOOK_AWAY_ANGLE_DEG
        val lookAwaySignals = signals.copy(faceFound = !isLookingAway)
        val lookAwayGesture = if (lookAwayEnabled) {
            activeLookAwayDetector.detect(lookAwaySignals)
        } else {
            null
        }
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
            if (activeCalibration.neutralBaselineCaptureMs <= 0L) {
                neutralYawBaseline = 0f
                neutralPitchBaseline = 0f
                isBaselineReady = true
                lastBaselineUpdateMs = signals.timestampMs
            } else {
                if (captureStartMs == NO_CAPTURE_START) {
                    captureStartMs = signals.timestampMs
                }

                val elapsedMs = signals.timestampMs - captureStartMs
                if (elapsedMs < activeCalibration.neutralBaselineCaptureMs) {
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
            activeCalibration.neutralBaselineCaptureMs > 0L &&
            activeCalibration.neutralAdaptTauMs > 0L &&
            dtMs > 0L &&
            abs(deltaYaw) <= activeCalibration.nearNeutralYawDeg &&
            abs(deltaPitch) <= activeCalibration.nearNeutralPitchDeg
        ) {
            val alpha = (dtMs.toFloat() / activeCalibration.neutralAdaptTauMs.toFloat())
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
            (signals.timestampMs - lastFiredTimestampMs) < activeCooldownMs
        if (inCooldown) {
            return null
        }

        lastFiredTimestampMs = signals.timestampMs
        return GestureEvent(gesture = gesture, timestampMs = signals.timestampMs)
    }

    fun configure(
        newCalibration: Calibration,
        newCooldownMs: Long,
        enabledGestures: Set<GestureType>,
        newLookAwayEnabled: Boolean,
        faceAuthConfig: FaceAuthConfig = FaceAuthConfig()
    ) {
        activeCalibration = newCalibration
        activeCooldownMs = newCooldownMs.coerceAtLeast(0L)
        enabledGestureTypes = enabledGestures
        lookAwayEnabled = newLookAwayEnabled
        currentFaceAuthConfig = faceAuthConfig
        detectors = createDetectors(newCalibration, enabledGestures)
        activeLookAwayDetector = LookAwayDetector(newCalibration)
        reset()
    }

    fun reset() {
        lastFiredTimestampMs = NO_PREVIOUS_EVENT
        resetBaselineState()
        faceAuthGate.configure(currentFaceAuthConfig)
        activeLookAwayDetector.reset()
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

        val DEFAULT_GESTURES = listOf(
            GestureType.EYEBROW_RAISE,
            GestureType.NOD_DOWN,
            GestureType.HEAD_LEFT,
            GestureType.HEAD_RIGHT
        )

        private fun createDetectors(
            calibration: Calibration,
            enabledGestures: Set<GestureType> = DEFAULT_GESTURES.toSet()
        ): List<GestureDetector> {
            val normalizedCalibration = calibration.copy(
                yawBaseline = 0f,
                pitchBaseline = 0f
            )
            return buildList {
                if (GestureType.EYEBROW_RAISE in enabledGestures) {
                    add(EyebrowRaiseDetector(normalizedCalibration))
                }
                if (GestureType.NOD_DOWN in enabledGestures) {
                    add(NodDownDetector(normalizedCalibration))
                }
                if (GestureType.HEAD_LEFT in enabledGestures) {
                    add(HeadLeftDetector(normalizedCalibration))
                }
                if (GestureType.HEAD_RIGHT in enabledGestures) {
                    add(HeadRightDetector(normalizedCalibration))
                }
            }
        }
    }
}
