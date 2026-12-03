package com.example.faceflow.vision

/**
 * Snapshot of facial tracking metrics extracted from a single camera frame.
 * Kept pure Kotlin so gesture detectors can be unit tested on the JVM.
 */
data class FaceSignals(
    val blendshapes: Map<String, Float> = emptyMap(),
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val roll: Float = 0f,
    val faceFound: Boolean = false,
    val timestampMs: Long = 0L,
    val signature: FloatArray? = null,
    /**
     * Unsigned horizontal iris deviation from the eye centre, normalised by eye
     * width (~0 when looking at the screen, > 0.09 when glancing sideways).
     */
    val gazeOffsetX: Float = 0f,
    /** Unsigned vertical iris deviation normalised by eye width (not eyelid height). */
    val gazeOffsetY: Float = 0f,
    /** Strongest MediaPipe eye-gaze blendshape; catches eyeball rotation even when iris landmarks lag. */
    val maxEyeLook: Float = 0f,
    /**
     * Smoothed eye-gaze attention flag computed by [FaceAnalyzer]. Gestures are
     * gated on this so stray head movement while looking elsewhere is ignored.
     */
    val isLookingAtScreen: Boolean = false,
    /** Smoothed eyelid closure (0 = open, 1 = shut). Used by the double-blink detector. */
    val blinkAvg: Float = 0f,
    /** Absolute yaw change since the previous camera frame, in degrees. */
    val frameDeltaYaw: Float = 0f,
    /** Absolute pitch change since the previous camera frame, in degrees. */
    val frameDeltaPitch: Float = 0f
)
