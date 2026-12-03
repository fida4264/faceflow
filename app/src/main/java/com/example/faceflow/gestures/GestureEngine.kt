package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.gestures.detectors.HeadLeftDetector
import com.example.faceflow.gestures.detectors.HeadRightDetector
import com.example.faceflow.gestures.detectors.LookAwayDetector
import com.example.faceflow.security.FaceAuthConfig
import com.example.faceflow.security.FaceAuthGate
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.vision.FaceSignals
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Runs the registered detectors and emits at most one gesture per cooldown window.
 *
 * Every user gesture requires an authorized face AND eyes on screen. Only the
 * strongest active signal keeps a hold timer (single winner), and after it fires
 * nothing can re-arm until that same axis drops below [REARM_FRACTION] of its
 * threshold. This keeps deliberate gestures light but stops doubles on the
 * return movement.
 */
class GestureEngine(
    calibration: Calibration = Calibration(),
    detectors: List<GestureDetector>? = null,
    cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    lookAwayDetector: LookAwayDetector? = null,
    faceAuthConfig: FaceAuthConfig = FaceAuthConfig(),
    private val onBlocked: (String) -> Unit = {}
) {
    private var activeCalibration: Calibration = calibration.gentle()
    private var detectors: List<GestureDetector> = detectors ?: createDetectors(activeCalibration)
    private var activeCooldownMs: Long = cooldownMs.coerceAtLeast(MIN_COOLDOWN_MS)
    private var activeLookAwayDetector: LookAwayDetector =
        lookAwayDetector ?: LookAwayDetector(activeCalibration)
    private var lookAwayEnabled: Boolean = true
    private var enabledGestureTypes: Set<GestureType> = DEFAULT_GESTURES.toSet()
    private var currentFaceAuthConfig: FaceAuthConfig = faceAuthConfig
    private var faceAuthGate = FaceAuthGate(faceAuthConfig)

    private var lastFiredTimestampMs: Long = NO_PREVIOUS_EVENT
    private var lastBlinkTimestampMs: Long = NO_PREVIOUS_EVENT
    /** The detector that fired most recently; it must release before anything else fires. */
    private var armedDetector: GestureDetector? = null

    // Neutral baseline is captured once, then locked. It is only recaptured after
    // the face has been absent for a long time or on an explicit recenter request.
    private var captureStartMs: Long = NO_CAPTURE_START
    private var yawSampleSum: Float = 0f
    private var pitchSampleSum: Float = 0f
    private var sampleCount: Int = 0
    private var isBaselineReady: Boolean = false
    private var faceAwayStartMs: Long = NO_FACE_AWAY
    private var previousFrameYaw: Float = Float.NaN
    private var previousFramePitch: Float = Float.NaN

    // Double blink is a transition state machine: closed -> open is one blink,
    // two completed blinks inside 850 ms produce one LIKE_REEL action.
    private var blinkState: BlinkState = BlinkState.OPEN
    private var blinkClosedStartMs: Long = NO_TIMER
    private var firstBlinkCompletedMs: Long = NO_TIMER

    var neutralYawBaseline: Float = 0f
        private set
    var neutralPitchBaseline: Float = 0f
        private set

    init {
        resetAllState()
    }

    val authState: FaceAuthState
        get() = faceAuthGate.state

    val faceAuthMatchScore: Float
        get() = faceAuthGate.lastMatchScore

    val matchedFaceProfile
        get() = faceAuthGate.matchedProfile

    fun process(signals: FaceSignals): GestureEvent? {
        // An unrecognized or missing face must not reach any detector, including look-away.
        if (!faceAuthGate.isGestureAllowed(signals)) {
            if (signals.faceFound) {
                describeTriggeredThreshold(signals)?.let { met ->
                    logBlocked(
                        "faceAuthEnabled=${currentFaceAuthConfig.faceAuthEnabled}, " +
                            "authState=${faceAuthGate.state}, " +
                            "score=${fmt(faceAuthGate.lastMatchScore)} for $met"
                    )
                }
            }
            activeLookAwayDetector.reset()
            resetPendingGestures(clearBlink = true)
            return null
        }

        val isSuddenJerk = trackFramePose(signals)
        updateFaceAbsence(signals)

        // Look-away is a playback control event, not a user gesture. It must see
        // every frame so its 700 ms pause / 120 ms resume timers stay accurate.
        val lookAwayGesture = if (lookAwayEnabled) {
            activeLookAwayDetector.detect(signals.copy(faceFound = signals.isLookingAtScreen))
        } else {
            null
        }
        if (lookAwayGesture != null) {
            describeTriggeredThreshold(signals)?.let { met ->
                logBlocked("look-away $lookAwayGesture suppresses $met")
            }
            resetPendingGestures(clearBlink = true)
            return GestureEvent(gesture = lookAwayGesture, timestampMs = signals.timestampMs)
        }

        // Feed blink tracker only when the face is present AND the user is authorized.
        val blinkCandidate = if (
            signals.faceFound &&
            GestureType.DOUBLE_BLINK in enabledGestureTypes &&
            (!currentFaceAuthConfig.faceAuthEnabled || authState == FaceAuthState.AUTHORIZED)
        ) {
            trackBlink(signals)
        } else {
            null
        }

        // Deliver a completed double blink immediately. It owns its own 900 ms
        // cooldown, so it must not wait for the directional gesture cooldown.
        if (blinkCandidate != null && !isSuddenJerk) {
            lastBlinkTimestampMs = signals.timestampMs
            lastFiredTimestampMs = signals.timestampMs
            resetBlinkSequence()
            return GestureEvent(gesture = GestureType.DOUBLE_BLINK, timestampMs = signals.timestampMs)
        }

        if (!signals.faceFound || !signals.isLookingAtScreen) {
            if (signals.faceFound && signals.blinkAvg < BLINK_CLOSED_THRESHOLD) {
                describeTriggeredThreshold(signals)?.let { met ->
                    logBlocked("not looking at screen for $met")
                }
            }
            // Closing eyelids naturally drops isLookingAtScreen. Keep the blink
            // sequence alive while the lids are still closed (>= 0.50) or while
            // the eyes are only part-way open, so a valid blink is not cancelled.
            val isMidBlink = signals.faceFound &&
                (signals.blinkAvg >= BLINK_MID_BLINK_THRESHOLD ||
                    (blinkState == BlinkState.CLOSED && signals.blinkAvg >= BLINK_OPEN_THRESHOLD))
            resetPendingGestures(clearBlink = !isMidBlink)
            return null
        }

        // DISABLED means no face restriction is configured, so there is no
        // enrolled-only rule to violate. UNAUTHORIZED always blocks everything.
        if (authState == FaceAuthState.UNAUTHORIZED ||
            (currentFaceAuthConfig.faceAuthEnabled && authState != FaceAuthState.AUTHORIZED)
        ) {
            logBlocked("faceAuthEnabled=${currentFaceAuthConfig.faceAuthEnabled}, authState=$authState")
            resetPendingGestures(clearBlink = true)
            return null
        }

        if (!isBaselineReady) {
            if (activeCalibration.neutralBaselineCaptureMs <= 0L) {
                neutralYawBaseline = 0f
                neutralPitchBaseline = 0f
                isBaselineReady = true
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
            }
        }

        val normalizedSignals = signals.copy(
            yaw = signals.yaw - neutralYawBaseline,
            pitch = signals.pitch - neutralPitchBaseline
        )

        // Re-arm gate: after firing, the same axis must fall below 45% of its
        // trigger before any new gesture is considered.
        val armed = armedDetector
        if (armed != null && !armed.isBelowTriggerFraction(normalizedSignals, REARM_FRACTION)) {
            armed.detect(normalizedSignals)
            detectors.forEach { if (it !== armed) it.reset() }
            return null
        }
        armedDetector = null

        // Every detector is fed so hysteresis stays accurate, but only the
        // strongest candidate is allowed to keep a hold timer this frame.
        val winner = detectors
            .mapNotNull { detector ->
                detector.detect(normalizedSignals)?.let { gesture ->
                    Candidate(detector, gesture, detector.normalizedMargin(normalizedSignals))
                }
            }
            .maxByOrNull { it.margin }
        if (winner != null) {
            detectors.forEach { detector ->
                if (detector !== winner.detector) detector.reset()
            }
        }

        val inCooldown = lastFiredTimestampMs != NO_PREVIOUS_EVENT &&
            (signals.timestampMs - lastFiredTimestampMs) < activeCooldownMs
        if (inCooldown) {
            logBlocked(
                "cooldown active (" +
                    "${signals.timestampMs - lastFiredTimestampMs}ms < ${activeCooldownMs}ms)"
            )
            return null
        }
        if (isSuddenJerk) {
            logBlocked("sudden jerk > ${SUDDEN_JERK_MAX_DELTA_DEGREES}° suppressed")
            resetBlinkSequence()
            return null
        }

        if (winner != null) {
            armedDetector = winner.detector
            lastFiredTimestampMs = signals.timestampMs
            resetBlinkSequence()
            return GestureEvent(gesture = winner.gesture, timestampMs = signals.timestampMs)
        }

        return null
    }

    /** Only a long face absence (> 3 s) is allowed to refresh the locked baseline. */
    private fun updateFaceAbsence(signals: FaceSignals) {
        if (!signals.faceFound) {
            if (faceAwayStartMs == NO_FACE_AWAY) {
                faceAwayStartMs = signals.timestampMs
            }
            return
        }
        if (faceAwayStartMs == NO_FACE_AWAY) return

        val awayMs = signals.timestampMs - faceAwayStartMs
        faceAwayStartMs = NO_FACE_AWAY
        if (awayMs > FACE_REACQUIRE_RECENTER_MS) {
            resetBaselineState()
        }
    }

    /**
     * True when yaw or pitch jumped more than 20° since the previous frame.
     * Such a frame is usually a walking bump or camera jolt, so no gesture is
     * allowed to fire on it.
     */
    private fun trackFramePose(signals: FaceSignals): Boolean {
        if (!signals.faceFound) {
            previousFrameYaw = Float.NaN
            previousFramePitch = Float.NaN
            return false
        }

        val lastYaw = previousFrameYaw
        val lastPitch = previousFramePitch
        previousFrameYaw = signals.yaw
        previousFramePitch = signals.pitch

        val deltaYaw = if (lastYaw.isNaN()) {
            signals.frameDeltaYaw
        } else {
            max(signals.frameDeltaYaw, abs(signals.yaw - lastYaw))
        }
        val deltaPitch = if (lastPitch.isNaN()) {
            signals.frameDeltaPitch
        } else {
            max(signals.frameDeltaPitch, abs(signals.pitch - lastPitch))
        }
        return deltaYaw > SUDDEN_JERK_MAX_DELTA_DEGREES ||
            deltaPitch > SUDDEN_JERK_MAX_DELTA_DEGREES
    }

    /**
     * Detects closed -> open blink transitions.
     * Blink: blinkAvg >= 0.55f (closed) followed by reopen blinkAvg < 0.28f within
     * 350 ms. A single closed frame is a valid blink, and the eyes must be back
     * on screen when they reopen. Two completions within 850 ms return a
     * DOUBLE_BLINK candidate.
     */
    private fun trackBlink(signals: FaceSignals): GestureEvent? {
        val blink = signals.blinkAvg.coerceIn(0f, 1f)
        val now = signals.timestampMs
        // During the 900 ms post-double-blink cooldown, ignore stray/triple blinks
        if (lastBlinkTimestampMs != NO_PREVIOUS_EVENT &&
            now - lastBlinkTimestampMs < DOUBLE_BLINK_COOLDOWN_MS
        ) {
            resetBlinkSequence()
            return null
        }
        when (blinkState) {
            BlinkState.OPEN -> {
                if (blink >= BLINK_CLOSED_THRESHOLD) {
                    blinkState = BlinkState.CLOSED
                    blinkClosedStartMs = now
                }
                return null
            }
            BlinkState.CLOSED -> {
                val heldMs = if (blinkClosedStartMs == NO_TIMER) {
                    Long.MAX_VALUE
                } else {
                    now - blinkClosedStartMs
                }
                // Must reopen within 350 ms
                if (heldMs > MAX_BLINK_DURATION_MS) {
                    resetBlinkSequence()
                    return null
                }
                if (blink >= BLINK_OPEN_THRESHOLD) return null

                // Eyes are open again. Only count the blink if the user is
                // looking at the screen now; reopening while looking away means
                // this was not an intentional double-blink command.
                if (!signals.isLookingAtScreen) {
                    resetBlinkSequence()
                    return null
                }

                blinkState = BlinkState.OPEN
                blinkClosedStartMs = NO_TIMER
                // Even a single frame counts as valid closure (no min duration).

                val first = firstBlinkCompletedMs
                if (first == NO_TIMER || now - first > DOUBLE_BLINK_WINDOW_MS) {
                    firstBlinkCompletedMs = now
                    return null
                }
                firstBlinkCompletedMs = NO_TIMER
                return GestureEvent(gesture = GestureType.DOUBLE_BLINK, timestampMs = now)
            }
        }
    }

    private fun resetBlinkSequence() {
        blinkState = BlinkState.OPEN
        blinkClosedStartMs = NO_TIMER
        firstBlinkCompletedMs = NO_TIMER
    }

    /** Drops only in-flight gesture state; cooldown and auth state stay intact. */
    private fun resetPendingGestures(clearBlink: Boolean) {
        armedDetector = null
        detectors.forEach { it.reset() }
        if (clearBlink) resetBlinkSequence()
    }

    private fun describeTriggeredThreshold(signals: FaceSignals): String? {
        val brow = signals.blendshapes[EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP] ?: 0f
        if (GestureType.EYEBROW_RAISE in enabledGestureTypes &&
            brow >= activeCalibration.browTriggerDelta
        ) {
            return "EYEBROW_RAISE(brow=${fmt(brow)}>=${fmt(activeCalibration.browTriggerDelta)})"
        }
        val baseYaw = if (isBaselineReady) neutralYawBaseline else activeCalibration.yawBaseline
        val relYaw = signals.yaw - baseYaw
        if (GestureType.HEAD_LEFT in enabledGestureTypes &&
            -relYaw >= activeCalibration.yawTriggerDelta
        ) {
            return "HEAD_LEFT(relYaw=${fmt(relYaw)})"
        }
        if (GestureType.HEAD_RIGHT in enabledGestureTypes &&
            relYaw >= activeCalibration.yawTriggerDelta
        ) {
            return "HEAD_RIGHT(relYaw=${fmt(relYaw)})"
        }
        if (GestureType.DOUBLE_BLINK in enabledGestureTypes &&
            signals.blinkAvg >= BLINK_CLOSED_THRESHOLD
        ) {
            return "DOUBLE_BLINK(blink=${fmt(signals.blinkAvg)})"
        }
        return null
    }

    private fun logBlocked(reason: String) {
        onBlocked("GestureEngine blocked: $reason")
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

    /** Explicit "Recenter / Calibrate" action: forget the stored resting pose. */
    fun recenterNeutralBaseline() {
        resetAllState(forceDynamicBaseline = true)
    }

    fun configure(
        newCalibration: Calibration,
        newCooldownMs: Long,
        enabledGestures: Set<GestureType>,
        newLookAwayEnabled: Boolean,
        faceAuthConfig: FaceAuthConfig = FaceAuthConfig()
    ) {
        activeCalibration = newCalibration.gentle()
        activeCooldownMs = newCooldownMs.coerceAtLeast(MIN_COOLDOWN_MS)
        enabledGestureTypes = enabledGestures
        lookAwayEnabled = newLookAwayEnabled
        currentFaceAuthConfig = faceAuthConfig
        detectors = createDetectors(activeCalibration, enabledGestures)
        activeLookAwayDetector = LookAwayDetector(activeCalibration)
        reset()
    }

    /** Applies a newly matched user's calibration without clearing face-auth state. */
    fun updateCalibration(newCalibration: Calibration) {
        activeCalibration = newCalibration.gentle()
        detectors = createDetectors(activeCalibration, enabledGestureTypes)
        activeLookAwayDetector = LookAwayDetector(activeCalibration)
        resetAllState()
    }

    fun reset() {
        resetAllState()
        faceAuthGate.configure(currentFaceAuthConfig)
    }

    private fun resetAllState(forceDynamicBaseline: Boolean = false) {
        lastFiredTimestampMs = NO_PREVIOUS_EVENT
        lastBlinkTimestampMs = NO_PREVIOUS_EVENT
        armedDetector = null
        resetBlinkSequence()
        resetBaselineState(forceDynamicBaseline)
        faceAwayStartMs = NO_FACE_AWAY
        previousFrameYaw = Float.NaN
        previousFramePitch = Float.NaN
        activeLookAwayDetector.reset()
        detectors.forEach { it.reset() }
    }

    private fun resetBaselineState(forceDynamicBaseline: Boolean = false) {
        captureStartMs = NO_CAPTURE_START
        yawSampleSum = 0f
        pitchSampleSum = 0f
        sampleCount = 0
        isBaselineReady = false
        if (!forceDynamicBaseline && activeCalibration.hasCalibratedNeutral) {
            neutralYawBaseline = activeCalibration.yawBaseline
            neutralPitchBaseline = activeCalibration.pitchBaseline
            isBaselineReady = true
        } else {
            neutralYawBaseline = 0f
            neutralPitchBaseline = 0f
        }
    }

    private data class Candidate(
        val detector: GestureDetector,
        val gesture: GestureType,
        val margin: Float
    )

    private enum class BlinkState { OPEN, CLOSED }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 550L
        const val SUDDEN_JERK_MAX_DELTA_DEGREES = 20f
        const val DOUBLE_BLINK_COOLDOWN_MS = 900L
        const val BLINK_CLOSED_THRESHOLD = 0.55f
        const val BLINK_OPEN_THRESHOLD = 0.28f
        private const val BLINK_MID_BLINK_THRESHOLD = 0.50f
        private const val MAX_BLINK_DURATION_MS = 350L
        private const val DOUBLE_BLINK_WINDOW_MS = 850L
        private const val REARM_FRACTION = 0.45f

        // A light, natural right turn must feel as easy as turning left, so the
        // right detector uses a slightly lower trigger and a shorter hold.
        private const val HEAD_RIGHT_TRIGGER_DEGREES = 7.5f
        private const val HEAD_RIGHT_REARM_DEGREES = 3.2f
        private const val HEAD_RIGHT_HOLD_MS = 45L
        private const val MIN_COOLDOWN_MS = 550L
        private const val NO_PREVIOUS_EVENT = Long.MIN_VALUE
        private const val NO_TIMER = Long.MIN_VALUE
        private const val NO_CAPTURE_START = Long.MIN_VALUE
        private const val NO_FACE_AWAY = Long.MIN_VALUE
        private const val FACE_REACQUIRE_RECENTER_MS = 3_000L

        val DEFAULT_GESTURES = listOf(
            GestureType.EYEBROW_RAISE,
            GestureType.HEAD_LEFT,
            GestureType.HEAD_RIGHT,
            GestureType.DOUBLE_BLINK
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
                if (GestureType.HEAD_LEFT in enabledGestures) {
                    add(HeadLeftDetector(normalizedCalibration))
                }
                if (GestureType.HEAD_RIGHT in enabledGestures) {
                    add(
                        HeadRightDetector(
                            calibration = normalizedCalibration,
                            triggerThreshold = HEAD_RIGHT_TRIGGER_DEGREES,
                            releaseThreshold = HEAD_RIGHT_REARM_DEGREES,
                            holdDurationMs = HEAD_RIGHT_HOLD_MS
                        )
                    )
                }
            }
        }
    }
}
