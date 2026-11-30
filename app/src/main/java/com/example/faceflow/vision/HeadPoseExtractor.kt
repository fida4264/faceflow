package com.example.faceflow.vision

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Head orientation angles in degrees extracted from MediaPipe's column-major
 * 4x4 facial transformation matrix after rotating from raw camera sensor
 * coordinates into screen-aligned upright coordinates.
 *
 * Sign convention (upright front-camera screen coordinates):
 * - [yaw] < 0 when the user turns their head physically left; > 0 when turning physically right
 *   (front-camera horizontal mirroring aligns horizontal direction with the user's perspective).
 * - [pitch] > 0 when tilting/nodding head up; < 0 when tilting chin downward.
 * - [roll] ≈ 0 when holding the phone upright in portrait.
 */
data class HeadPose(
    val yaw: Float,
    val pitch: Float,
    val roll: Float
)

/**
 * Pure-Kotlin helper that converts MediaPipe's column-major 4x4 transformation
 * matrix into Euler angles in degrees so it can be unit tested on the JVM.
 */
object HeadPoseExtractor {

    private const val MATRIX_ELEMENT_COUNT = 16
    private const val GIMBAL_LOCK_COS_THRESHOLD = 1e-4f
    private const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    /**
     * Extracts [HeadPose] from MediaPipe's column-major 4x4 [matrix].
     *
     * @param rotationDegrees Clockwise rotation (0, 90, 180, 270) needed to orient the raw
     *   camera sensor image upright on screen (from `imageProxy.imageInfo.rotationDegrees`).
     * @param isFrontCamera When true, mirrors the horizontal X axis in screen coordinates so
     *   physical left head turns produce negative yaw and physical right turns produce positive yaw.
     */
    fun fromTransformationMatrix(
        matrix: FloatArray,
        rotationDegrees: Int = 0,
        isFrontCamera: Boolean = false
    ): HeadPose? {
        if (matrix.size < MATRIX_ELEMENT_COUNT) return null
        for (i in 0 until MATRIX_ELEMENT_COUNT) {
            if (!matrix[i].isFinite()) return null
        }

        // MediaPipe packs the 4x4 matrix in column-major order in raw input image space:
        // [ m[0]  m[4]  m[8]   m[12] ]
        // [ m[1]  m[5]  m[9]   m[13] ]
        // [ m[2]  m[6]  m[10]  m[14] ]
        // [ m[3]  m[7]  m[11]  m[15] ]
        //
        // A clockwise image rotation of rotationDegrees corresponds to Rz(-rotationDegrees)
        // in 3D camera coordinates (+X right, +Y up, +Z toward viewer).
        val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
        val cosRot: Float
        val sinRot: Float
        when (normalizedRotation) {
            0 -> {
                cosRot = 1f
                sinRot = 0f
            }
            90 -> {
                cosRot = 0f
                sinRot = -1f
            }
            180 -> {
                cosRot = -1f
                sinRot = 0f
            }
            270 -> {
                cosRot = 0f
                sinRot = 1f
            }
            else -> {
                val rad = -normalizedRotation * Math.PI / 180.0
                cosRot = cos(rad).toFloat()
                sinRot = sin(rad).toFloat()
            }
        }

        // Left-multiply the 3x3 rotation block by Rz(-rotationDegrees) to align into portrait screen space.
        val s00 = cosRot * matrix[0] - sinRot * matrix[1]
        val s01 = cosRot * matrix[4] - sinRot * matrix[5]
        val s02 = cosRot * matrix[8] - sinRot * matrix[9]

        val s10 = sinRot * matrix[0] + cosRot * matrix[1]
        val s11 = sinRot * matrix[4] + cosRot * matrix[5]
        val s12 = sinRot * matrix[8] + cosRot * matrix[9]

        val s22 = matrix[10]

        // Mirror horizontally in screen-aligned coordinates (Mx * R * Mx) for front-camera selfie symmetry.
        val r00 = s00
        val r01 = if (isFrontCamera) -s01 else s01
        val r02 = if (isFrontCamera) -s02 else s02
        val r10 = if (isFrontCamera) -s10 else s10
        val r11 = s11
        val r12 = s12
        val r22 = s22

        // Using atan2(r12, hypot(r02, r22)) is scale-invariant if the matrix includes uniform scale.
        val cosPitch = hypot(r02, r22)
        val pitchRad = atan2(r12, cosPitch)
        val yawRad: Float
        val rollRad: Float

        if (cosPitch > GIMBAL_LOCK_COS_THRESHOLD) {
            yawRad = atan2(r02, r22)
            rollRad = atan2(r10, r11)
        } else {
            yawRad = atan2(if (r12 >= 0f) -r01 else r01, r00)
            rollRad = 0f
        }

        return HeadPose(
            yaw = yawRad * RAD_TO_DEG,
            pitch = pitchRad * RAD_TO_DEG,
            roll = rollRad * RAD_TO_DEG
        )
    }
}
