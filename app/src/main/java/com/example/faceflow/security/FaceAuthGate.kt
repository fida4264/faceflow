package com.example.faceflow.security

import com.example.faceflow.vision.FaceSignals

enum class FaceAuthState {
    DISABLED,
    AUTHORIZED,
    UNAUTHORIZED
}

/**
 * Pure-Kotlin runtime gate. A three-frame rolling window smooths the live
 * signature before comparing it with enrolled profiles, so one bad frame does
 * not lock the user out (and one lucky frame cannot unlock it).
 */
class FaceAuthGate(private var config: FaceAuthConfig = FaceAuthConfig()) {

    var state: FaceAuthState = FaceAuthState.DISABLED
        private set

    var lastMatchScore: Float = 0f
        private set

    private val signatureWindow = ArrayDeque<FloatArray>()
    private var lastAuthorized = false

    init {
        resetForConfig()
    }

    fun configure(newConfig: FaceAuthConfig) {
        config = newConfig
        resetForConfig()
    }

    /** Returns true only when gestures may be evaluated for this frame. */
    fun isGestureAllowed(signals: FaceSignals): Boolean {
        if (!config.isRestrictingFaces) {
            state = FaceAuthState.DISABLED
            return true
        }

        if (!signals.faceFound) {
            // Keep the last authorization while looking away so LOOK_AWAY_PAUSE
            // can still fire; no signature exists to compare in this frame.
            signatureWindow.clear()
            lastMatchScore = 0f
            state = if (lastAuthorized) FaceAuthState.AUTHORIZED else FaceAuthState.UNAUTHORIZED
            return lastAuthorized
        }

        val signature = signals.signature
        if (signature == null || !FaceSignatureExtractor.isValid(signature)) {
            signatureWindow.clear()
            lastMatchScore = 0f
            state = if (lastAuthorized) FaceAuthState.AUTHORIZED else FaceAuthState.UNAUTHORIZED
            return false
        }

        signatureWindow.addLast(signature.copyOf())
        if (signatureWindow.size > WINDOW_SIZE) {
            signatureWindow.removeFirst()
        }

        if (signatureWindow.size < WINDOW_SIZE) {
            state = if (lastAuthorized) FaceAuthState.AUTHORIZED else FaceAuthState.UNAUTHORIZED
            return false
        }

        val averaged = FaceSignatureExtractor.average(signatureWindow)
        if (averaged == null) {
            state = FaceAuthState.UNAUTHORIZED
            return false
        }

        val bestScore = config.profiles.maxOf { profile ->
            FaceSignatureExtractor.matchScore(averaged, profile.signature)
        }
        lastMatchScore = bestScore
        lastAuthorized = bestScore >= config.threshold
        state = if (lastAuthorized) FaceAuthState.AUTHORIZED else FaceAuthState.UNAUTHORIZED
        return lastAuthorized
    }

    private fun resetForConfig() {
        signatureWindow.clear()
        lastAuthorized = false
        lastMatchScore = 0f
        state = if (config.isRestrictingFaces) {
            FaceAuthState.UNAUTHORIZED
        } else {
            FaceAuthState.DISABLED
        }
    }

    private companion object {
        const val WINDOW_SIZE = 3
    }
}
