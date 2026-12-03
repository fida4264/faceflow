package com.example.faceflow.camera

/**
 * Pure-Kotlin frame gate used by [CameraPipeline].
 *
 * CameraX can deliver frames faster than the face model needs. Keeping the
 * throttle outside the Android pipeline makes the 15 fps policy easy to test
 * and guarantees skipped frames are closed immediately by the caller.
 */
class FrameThrottle(
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS
) {
    private var lastAcceptedMs: Long? = null

    @Synchronized
    fun shouldAccept(timestampMs: Long): Boolean {
        val last = lastAcceptedMs
        if (last == null || timestampMs < last || timestampMs - last >= minIntervalMs) {
            lastAcceptedMs = timestampMs
            return true
        }
        return false
    }

    @Synchronized
    fun reset() {
        lastAcceptedMs = null
    }

    companion object {
        const val TARGET_FPS = 15
        const val DEFAULT_MIN_INTERVAL_MS = 1_000L / TARGET_FPS
    }
}
