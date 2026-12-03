package com.example.faceflow.vision

import kotlin.math.abs
import kotlin.math.sqrt

data class GazeMetricsSnapshot(
    val gazeOffsetX: Float,
    val gazeOffsetY: Float,
    val blinkAvg: Float,
    val eyeOpen: Boolean,
    val maxEyeLook: Float
)

private data class Point3(val x: Float, val y: Float, val z: Float)

private data class EyeGazeSample(
    val horizontal: Float,
    val vertical: Float,
    val eyeWidth: Float,
    val eyelidHeight: Float
) {
    val eyeAspectRatio: Float
        get() = eyelidHeight / eyeWidth.coerceAtLeast(MIN_DENOMINATOR)

    companion object {
        private const val MIN_DENOMINATOR = 0.0001f
    }
}

/**
 * Pure-Kotlin iris tracker for MediaPipe's 478-point face mesh (mesh 0..467,
 * irises 468..477). Offsets are unsigned deviations from each eye's centre,
 * normalised by eye width, so they are independent of face size, camera
 * mirroring and distance from the camera.
 */
object IrisGazeTracker {
    private const val LEFT_IRIS = 468
    private const val RIGHT_IRIS = 473
    private const val LEFT_OUTER = 33
    private const val LEFT_INNER = 133
    private const val LEFT_UPPER_LID = 159
    private const val LEFT_LOWER_LID = 145
    private const val RIGHT_INNER = 362
    private const val RIGHT_OUTER = 263
    private const val RIGHT_UPPER_LID = 386
    private const val RIGHT_LOWER_LID = 374

    private const val MAX_GAZE_OFFSET = 1f
    private const val BLINK_OPEN_LIMIT = 0.55f
    private const val BLINK_LEFT = "eyeBlinkLeft"
    private const val BLINK_RIGHT = "eyeBlinkRight"
    private const val EYE_LOOK_OUT_LEFT = "eyeLookOutLeft"
    private const val EYE_LOOK_OUT_RIGHT = "eyeLookOutRight"
    private const val EYE_LOOK_IN_LEFT = "eyeLookInLeft"
    private const val EYE_LOOK_IN_RIGHT = "eyeLookInRight"
    private const val EYE_LOOK_DOWN_LEFT = "eyeLookDownLeft"
    private const val EYE_LOOK_DOWN_RIGHT = "eyeLookDownRight"

    fun track(
        landmarks: List<com.example.faceflow.security.FaceLandmark>,
        blendshapes: Map<String, Float>,
        faceFound: Boolean,
        yToXScale: Float = 1f
    ): GazeMetricsSnapshot {
        val maxEyeLook = maxOf(
            blendshapes[EYE_LOOK_OUT_LEFT] ?: 0f,
            blendshapes[EYE_LOOK_OUT_RIGHT] ?: 0f,
            blendshapes[EYE_LOOK_IN_LEFT] ?: 0f,
            blendshapes[EYE_LOOK_IN_RIGHT] ?: 0f,
            blendshapes[EYE_LOOK_DOWN_LEFT] ?: 0f,
            blendshapes[EYE_LOOK_DOWN_RIGHT] ?: 0f
        )
        if (!faceFound || landmarks.size <= RIGHT_IRIS) {
            return GazeMetricsSnapshot(0f, 0f, 1f, false, 0f)
        }
        val safeYScale = if (yToXScale.isFinite() && yToXScale > 0f) yToXScale else 1f

        val blinkAvg = (
            (blendshapes[BLINK_LEFT] ?: 0f) +
                (blendshapes[BLINK_RIGHT] ?: 0f)
            ) / 2f

        val leftEye = eyeSample(
            landmarks,
            iris = LEFT_IRIS,
            outerCorner = LEFT_OUTER,
            innerCorner = LEFT_INNER,
            upperLid = LEFT_UPPER_LID,
            lowerLid = LEFT_LOWER_LID,
            yToXScale = safeYScale
        )
        val rightEye = eyeSample(
            landmarks,
            iris = RIGHT_IRIS,
            outerCorner = RIGHT_OUTER,
            innerCorner = RIGHT_INNER,
            upperLid = RIGHT_UPPER_LID,
            lowerLid = RIGHT_LOWER_LID,
            yToXScale = safeYScale
        )
        if (leftEye == null || rightEye == null) {
            return GazeMetricsSnapshot(0f, 0f, blinkAvg, blinkAvg < BLINK_OPEN_LIMIT, maxEyeLook)
        }

        val gazeOffsetX = medianOf(listOf(leftEye.horizontal, rightEye.horizontal))
            .coerceIn(0f, MAX_GAZE_OFFSET)
        val gazeOffsetY = medianOf(listOf(leftEye.vertical, rightEye.vertical))
            .coerceIn(0f, MAX_GAZE_OFFSET)
        val eyeOpen = blinkAvg < BLINK_OPEN_LIMIT

        return GazeMetricsSnapshot(gazeOffsetX, gazeOffsetY, blinkAvg, eyeOpen, maxEyeLook)
    }

    private fun eyeSample(
        landmarks: List<com.example.faceflow.security.FaceLandmark>,
        iris: Int,
        outerCorner: Int,
        innerCorner: Int,
        upperLid: Int,
        lowerLid: Int,
        yToXScale: Float
    ): EyeGazeSample? {
        if (iris >= landmarks.size || innerCorner >= landmarks.size ||
            outerCorner >= landmarks.size || upperLid >= landmarks.size ||
            lowerLid >= landmarks.size
        ) {
            return null
        }

        val irisPoint = landmarks[iris].toPoint()
        val outer = landmarks[outerCorner].toPoint()
        val inner = landmarks[innerCorner].toPoint()
        val upper = landmarks[upperLid].toPoint()
        val lower = landmarks[lowerLid].toPoint()

        val cornerX = inner.x - outer.x
        val cornerY = (inner.y - outer.y) * yToXScale
        val cornerZ = inner.z - outer.z
        val eyeWidth = sqrt(cornerX * cornerX + cornerY * cornerY + cornerZ * cornerZ)
        val eyelidHeight = abs(lower.y - upper.y) * yToXScale
        if (eyeWidth <= 0f || eyelidHeight <= 0f) return null

        // Project the iris onto the outer→inner corner vector. Dividing by the
        // vector length keeps 0.5 at the centre even when a front camera mirrors x.
        val alongCorner = (
            (irisPoint.x - outer.x) * cornerX +
                ((irisPoint.y - outer.y) * yToXScale) * cornerY +
                (irisPoint.z - outer.z) * cornerZ
            ) / eyeWidth
        val irisNormX = alongCorner / eyeWidth
        val horizontal = abs(irisNormX - 0.5f)

        // Eyelid height changes while squinting, so use the stable eye width.
        val eyelidMidY = (upper.y + lower.y) / 2f
        val vertical = abs(((irisPoint.y - eyelidMidY) * yToXScale) / eyeWidth)

        return EyeGazeSample(horizontal, vertical, eyeWidth, eyelidHeight)
    }

    private fun com.example.faceflow.security.FaceLandmark.toPoint(): Point3 =
        Point3(x = x, y = y, z = z)

    private fun medianOf(values: List<Float>): Float {
        val sorted = values.sorted()
        return if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2f
        }
    }
}
