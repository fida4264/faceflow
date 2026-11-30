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
    val signature: FloatArray? = null
)
