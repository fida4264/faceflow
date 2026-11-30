package com.example.faceflow.security

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Minimal 3D point used by the pure-Kotlin signature code. MediaPipe landmarks
 * are mapped into this type in [com.example.faceflow.vision.FaceAnalyzer].
 */
data class FaceLandmark(
    val x: Float,
    val y: Float,
    val z: Float
)

/**
 * Extracts a compact geometry signature from MediaPipe's 478 FaceMesh
 * landmarks. Every feature is a ratio of a 3D distance to the 3D outer
 * inter-ocular distance, which makes the vector scale invariant. Using 3D
 * distances (rather than raw x/y) also removes most pose dependence because a
 * rigid head rotation does not change distances between landmarks.
 */
object FaceSignatureExtractor {

    const val FEATURE_COUNT = 16

    private const val MIN_LANDMARK_COUNT = 478
    private const val MIN_DENOMINATOR = 1e-6f
    private const val MAX_EUCLIDEAN_DISTANCE = 1.5f

    private const val LEFT_EYE_OUTER = 33
    private const val LEFT_EYE_INNER = 133
    private const val RIGHT_EYE_INNER = 362
    private const val RIGHT_EYE_OUTER = 263
    private const val LEFT_PUPIL = 468
    private const val RIGHT_PUPIL = 473
    private const val NOSE_TIP = 1
    private const val NOSE_BRIDGE = 168
    private const val NOSE_LEFT = 129
    private const val NOSE_RIGHT = 358
    private const val MOUTH_LEFT = 61
    private const val MOUTH_RIGHT = 291
    private const val MOUTH_TOP = 13
    private const val MOUTH_BOTTOM = 14
    private const val CHEEKBONE_LEFT = 234
    private const val CHEEKBONE_RIGHT = 454
    private const val JAW_LEFT = 172
    private const val JAW_RIGHT = 397
    private const val CHIN = 152

    val FEATURE_NAMES = listOf(
        "interPupil",
        "leftInnerEyeWidth",
        "rightInnerEyeWidth",
        "leftOuterEyeWidth",
        "rightOuterEyeWidth",
        "leftEyeToNoseTip",
        "rightEyeToNoseTip",
        "noseWidth",
        "noseBridgeToTip",
        "mouthWidth",
        "mouthHeight",
        "cheekboneWidth",
        "jawWidth",
        "chinToNoseBridge",
        "noseTipToChin",
        "noseDepth"
    )

    /** Returns null when the landmark list is too short or geometry is invalid. */
    fun extract(landmarks: List<FaceLandmark>): FloatArray? {
        if (landmarks.size < MIN_LANDMARK_COUNT) return null

        val interOcular = distance(landmarks[LEFT_EYE_OUTER], landmarks[RIGHT_EYE_OUTER])
        if (!interOcular.isFinite() || interOcular <= MIN_DENOMINATOR) return null

        fun ratio(firstIndex: Int, secondIndex: Int): Float =
            distance(landmarks[firstIndex], landmarks[secondIndex]) / interOcular

        val cheekDepth = (landmarks[CHEEKBONE_LEFT].z + landmarks[CHEEKBONE_RIGHT].z) / 2f
        val noseDepth = abs(landmarks[NOSE_TIP].z - cheekDepth) / interOcular

        val signature = floatArrayOf(
            ratio(LEFT_PUPIL, RIGHT_PUPIL),
            ratio(LEFT_PUPIL, LEFT_EYE_INNER),
            ratio(RIGHT_PUPIL, RIGHT_EYE_INNER),
            ratio(LEFT_PUPIL, LEFT_EYE_OUTER),
            ratio(RIGHT_PUPIL, RIGHT_EYE_OUTER),
            ratio(LEFT_PUPIL, NOSE_TIP),
            ratio(RIGHT_PUPIL, NOSE_TIP),
            ratio(NOSE_LEFT, NOSE_RIGHT),
            ratio(NOSE_BRIDGE, NOSE_TIP),
            ratio(MOUTH_LEFT, MOUTH_RIGHT),
            ratio(MOUTH_TOP, MOUTH_BOTTOM),
            ratio(CHEEKBONE_LEFT, CHEEKBONE_RIGHT),
            ratio(JAW_LEFT, JAW_RIGHT),
            ratio(CHIN, NOSE_BRIDGE),
            ratio(NOSE_TIP, CHIN),
            noseDepth
        )
        return signature.takeIf { isValid(it) }
    }

    /** Averages enrollment samples; rejects the whole batch if any sample is invalid. */
    fun average(signatures: Collection<FloatArray>): FloatArray? {
        if (signatures.isEmpty()) return null
        val averaged = FloatArray(FEATURE_COUNT)
        for (signature in signatures) {
            if (!isValid(signature)) return null
            for (i in 0 until FEATURE_COUNT) {
                averaged[i] += signature[i]
            }
        }
        val count = signatures.size.toFloat()
        for (i in 0 until FEATURE_COUNT) {
            averaged[i] /= count
        }
        return averaged
    }

    fun isValid(signature: FloatArray?): Boolean =
        signature != null &&
            signature.size == FEATURE_COUNT &&
            signature.all { it.isFinite() }

    fun cosineSimilarity(first: FloatArray, second: FloatArray): Float {
        if (!isValid(first) || !isValid(second)) return 0f
        var dot = 0f
        var firstNorm = 0f
        var secondNorm = 0f
        for (i in 0 until FEATURE_COUNT) {
            dot += first[i] * second[i]
            firstNorm += first[i] * first[i]
            secondNorm += second[i] * second[i]
        }
        val denominator = sqrt(firstNorm) * sqrt(secondNorm)
        if (denominator <= MIN_DENOMINATOR) return 0f
        return (dot / denominator).coerceIn(0f, 1f)
    }

    /**
     * Converts Euclidean distance into a 0..1 score. This discriminates between
     * faces more strongly than cosine similarity for ratio vectors, which tend
     * to point in similar directions for every face.
     */
    fun normalizedEuclideanSimilarity(first: FloatArray, second: FloatArray): Float {
        if (!isValid(first) || !isValid(second)) return 0f
        var squaredDistance = 0f
        for (i in 0 until FEATURE_COUNT) {
            val delta = first[i] - second[i]
            squaredDistance += delta * delta
        }
        val distance = sqrt(squaredDistance)
        return (1f - distance / MAX_EUCLIDEAN_DISTANCE).coerceIn(0f, 1f)
    }

    /** Score used by the runtime verification gate. */
    fun matchScore(live: FloatArray, enrolled: FloatArray): Float =
        normalizedEuclideanSimilarity(live, enrolled)

    private fun distance(first: FaceLandmark, second: FaceLandmark): Float {
        val dx = first.x - second.x
        val dy = first.y - second.y
        val dz = first.z - second.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}
