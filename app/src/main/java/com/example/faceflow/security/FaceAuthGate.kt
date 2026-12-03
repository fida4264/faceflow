package com.example.faceflow.security

import com.example.faceflow.vision.FaceSignals

enum class FaceAuthState {
    DISABLED,
    AUTHORIZED,
    UNAUTHORIZED
}

/**
 * Pure-Kotlin, strict enrolled-only gate.
 *
 * With face authentication enabled, every frame must contain a face whose live
 * 16D geometry vector has cosine similarity >= 0.80 with at least one stored
 * profile. There is no sticky-session bypass: an unrecognized frame never
 * reaches a detector. A persistently different face (>= 400 ms) changes the
 * reported state to UNAUTHORIZED; a missing face locks immediately.
 */
class FaceAuthGate(private var config: FaceAuthConfig = FaceAuthConfig()) {

    var state: FaceAuthState = FaceAuthState.DISABLED
        private set

    var lastMatchScore: Float = 0f
        private set

    var matchedProfile: EnrolledFaceProfile? = null
        private set

    private var lowScoreStartMs: Long = NO_TIMER

    init {
        resetForConfig()
    }

    fun configure(newConfig: FaceAuthConfig) {
        config = newConfig
        resetForConfig()
    }

    /** Returns true only when gestures may be evaluated for this frame. */
    fun isGestureAllowed(signals: FaceSignals): Boolean {
        if (!config.faceAuthEnabled) {
            state = FaceAuthState.DISABLED
            matchedProfile = null
            lastMatchScore = 0f
            lowScoreStartMs = NO_TIMER
            return true
        }

        if (!signals.faceFound || config.enrolledProfiles.isEmpty()) {
            // Missing face or empty profile list is never authorized, even for a single frame.
            lastMatchScore = 0f
            matchedProfile = null
            lowScoreStartMs = NO_TIMER
            state = FaceAuthState.UNAUTHORIZED
            return false
        }

        val liveEmbedding = signals.signature
        var bestProfile: EnrolledFaceProfile? = null
        var bestScore = 0f
        if (liveEmbedding != null && FaceSignatureExtractor.isValid(liveEmbedding)) {
            for (profile in config.enrolledProfiles) {
                val score = FaceSignatureExtractor.cosineSimilarity(liveEmbedding, profile.embedding)
                if (bestProfile == null || score > bestScore) {
                    bestProfile = profile
                    bestScore = score
                }
            }
        }
        lastMatchScore = bestScore

        val requiredScore = maxOf(config.threshold, FaceAuthRepository.STRICT_MATCH_THRESHOLD)
        if (bestProfile != null && bestScore >= requiredScore) {
            lowScoreStartMs = NO_TIMER
            matchedProfile = bestProfile
            state = FaceAuthState.AUTHORIZED
            return true
        }

        // Strict fail-closed path: block this frame immediately. The state is
        // allowed to linger as AUTHORIZED for the short debounce below, but no
        // gesture or action can be produced while we are here.
        matchedProfile = null
        if (lowScoreStartMs == NO_TIMER) {
            lowScoreStartMs = signals.timestampMs
        }
        val unrecognizedMs = signals.timestampMs - lowScoreStartMs
        if (unrecognizedMs >= FaceAuthRepository.UNKNOWN_FACE_RELOCK_MS) {
            state = FaceAuthState.UNAUTHORIZED
        }
        return false
    }

    private fun resetForConfig() {
        lastMatchScore = 0f
        matchedProfile = null
        lowScoreStartMs = NO_TIMER
        state = if (config.faceAuthEnabled) {
            FaceAuthState.UNAUTHORIZED
        } else {
            FaceAuthState.DISABLED
        }
    }

    private companion object {
        const val NO_TIMER = Long.MIN_VALUE
    }
}
