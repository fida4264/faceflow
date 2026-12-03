package com.example.faceflow.vision

/**
 * Tracks how long the face has been missing so the floating bubble can switch
 * to [com.example.faceflow.overlay.BubbleState.NO_FACE] after a short grace
 * period instead of flickering on every dropped frame.
 */
class FacePresenceTracker(
    private val noFaceTimeoutMs: Long = DEFAULT_NO_FACE_TIMEOUT_MS
) {
    private var absentSinceMs: Long? = null

    /** Returns true once the face has been missing for the full timeout. */
    fun update(faceFound: Boolean, timestampMs: Long): Boolean {
        if (faceFound) {
            absentSinceMs = null
            return false
        }

        val since = absentSinceMs ?: timestampMs.also { absentSinceMs = it }
        if (timestampMs < since) {
            absentSinceMs = timestampMs
            return false
        }
        return timestampMs - since >= noFaceTimeoutMs
    }

    fun reset() {
        absentSinceMs = null
    }

    companion object {
        const val DEFAULT_NO_FACE_TIMEOUT_MS = 3_000L
    }
}
