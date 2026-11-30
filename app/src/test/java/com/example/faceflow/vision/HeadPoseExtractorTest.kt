package com.example.faceflow.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class HeadPoseExtractorTest {

    @Test
    fun `identity matrix returns zero yaw pitch roll`() {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        val pose = HeadPoseExtractor.fromTransformationMatrix(identity)
        assertNotNull(pose)
        assertEquals(0f, pose!!.yaw, 0.01f)
        assertEquals(0f, pose.pitch, 0.01f)
        assertEquals(0f, pose.roll, 0.01f)
    }

    @Test
    fun `extracts positive and negative yaw in column-major order`() {
        val angleRad = Math.toRadians(25.0).toFloat()
        val s = sin(angleRad)
        val c = cos(angleRad)

        // Column-major Ry(25 deg): col0=(c,0,-s), col1=(0,1,0), col2=(s,0,c)
        val leftTurnMatrix = floatArrayOf(
            c, 0f, -s, 0f,
            0f, 1f, 0f, 0f,
            s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
        val leftPose = HeadPoseExtractor.fromTransformationMatrix(leftTurnMatrix)!!
        assertEquals(25f, leftPose.yaw, 0.05f)
        assertEquals(0f, leftPose.pitch, 0.05f)
        assertEquals(0f, leftPose.roll, 0.05f)

        val rightTurnMatrix = floatArrayOf(
            c, 0f, s, 0f,
            0f, 1f, 0f, 0f,
            -s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
        val rightPose = HeadPoseExtractor.fromTransformationMatrix(rightTurnMatrix)!!
        assertEquals(-25f, rightPose.yaw, 0.05f)
        assertEquals(0f, rightPose.pitch, 0.05f)
        assertEquals(0f, rightPose.roll, 0.05f)
    }

    @Test
    fun `extracts positive pitch for upward nod and negative pitch for downward nod`() {
        val angleRad = Math.toRadians(18.0).toFloat()
        val s = sin(angleRad)
        val c = cos(angleRad)

        // Nose (+Z) tilted toward +Y: col0=(1,0,0), col1=(0,c,-s), col2=(0,s,c)
        val nodUpMatrix = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, c, -s, 0f,
            0f, s, c, 0f,
            0f, 0f, 0f, 1f
        )
        val upPose = HeadPoseExtractor.fromTransformationMatrix(nodUpMatrix)!!
        assertEquals(0f, upPose.yaw, 0.05f)
        assertEquals(18f, upPose.pitch, 0.05f)
        assertEquals(0f, upPose.roll, 0.05f)

        // Nose (+Z) tilted toward -Y (chin down): col0=(1,0,0), col1=(0,c,s), col2=(0,-s,c)
        val nodDownMatrix = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, c, s, 0f,
            0f, -s, c, 0f,
            0f, 0f, 0f, 1f
        )
        val downPose = HeadPoseExtractor.fromTransformationMatrix(nodDownMatrix)!!
        assertEquals(0f, downPose.yaw, 0.05f)
        assertEquals(-18f, downPose.pitch, 0.05f)
        assertEquals(0f, downPose.roll, 0.05f)
    }

    @Test
    fun `extracts roll in column-major order`() {
        val angleRad = Math.toRadians(15.0).toFloat()
        val s = sin(angleRad)
        val c = cos(angleRad)

        // Column-major Rz(15 deg): col0=(c,s,0), col1=(-s,c,0), col2=(0,0,1)
        val rollMatrix = floatArrayOf(
            c, s, 0f, 0f,
            -s, c, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val pose = HeadPoseExtractor.fromTransformationMatrix(rollMatrix)!!
        assertEquals(0f, pose.yaw, 0.05f)
        assertEquals(0f, pose.pitch, 0.05f)
        assertEquals(15f, pose.roll, 0.05f)
    }

    @Test
    fun `returns null for invalid matrix length or non-finite values`() {
        assertNull(HeadPoseExtractor.fromTransformationMatrix(FloatArray(9)))

        val nanMatrix = FloatArray(16) { 0f }.apply { this[0] = Float.NaN }
        assertNull(HeadPoseExtractor.fromTransformationMatrix(nanMatrix))
    }

    @Test
    fun `portrait sensor rotation 270 with front camera yields zero roll for upright head`() {
        // Upright face in raw 270-deg sensor space: face +X=(0,-1,0), +Y=(1,0,0), +Z=(0,0,1)
        val uprightRaw270 = floatArrayOf(
            0f, -1f, 0f, 0f,
            1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        // Unrotated extraction exhibits the -90 deg roll seen in raw sensor coordinates
        val unrotated = HeadPoseExtractor.fromTransformationMatrix(uprightRaw270)!!
        assertEquals(-90f, unrotated.roll, 0.05f)

        // Screen-aligned extraction yields ~0 yaw, pitch, and roll
        val aligned = HeadPoseExtractor.fromTransformationMatrix(
            matrix = uprightRaw270,
            rotationDegrees = 270,
            isFrontCamera = true
        )!!
        assertEquals(0f, aligned.yaw, 0.05f)
        assertEquals(0f, aligned.pitch, 0.05f)
        assertEquals(0f, aligned.roll, 0.05f)
    }

    @Test
    fun `portrait sensor rotation 270 with front camera maps physical left and right turns to yaw`() {
        val angleRad = Math.toRadians(25.0).toFloat()
        val s = sin(angleRad)
        val c = cos(angleRad)

        // Physical left turn (nose toward +X_screen = -Y_sensor):
        // col0=(0,-c,-s), col1=(1,0,0), col2=(0,-s,c)
        val physicalLeftRaw270 = floatArrayOf(
            0f, -c, -s, 0f,
            1f, 0f, 0f, 0f,
            0f, -s, c, 0f,
            0f, 0f, 0f, 1f
        )
        val leftAligned = HeadPoseExtractor.fromTransformationMatrix(
            matrix = physicalLeftRaw270,
            rotationDegrees = 270,
            isFrontCamera = true
        )!!
        assertEquals(-25f, leftAligned.yaw, 0.05f)
        assertEquals(0f, leftAligned.pitch, 0.05f)
        assertEquals(0f, leftAligned.roll, 0.05f)

        // Without front-camera mirroring, nose toward +X_screen gives +25 yaw
        val leftUnmirrored = HeadPoseExtractor.fromTransformationMatrix(
            matrix = physicalLeftRaw270,
            rotationDegrees = 270,
            isFrontCamera = false
        )!!
        assertEquals(25f, leftUnmirrored.yaw, 0.05f)

        // Physical right turn (nose toward -X_screen = +Y_sensor):
        // col0=(0,-c,s), col1=(1,0,0), col2=(0,s,c)
        val physicalRightRaw270 = floatArrayOf(
            0f, -c, s, 0f,
            1f, 0f, 0f, 0f,
            0f, s, c, 0f,
            0f, 0f, 0f, 1f
        )
        val rightAligned = HeadPoseExtractor.fromTransformationMatrix(
            matrix = physicalRightRaw270,
            rotationDegrees = 270,
            isFrontCamera = true
        )!!
        assertEquals(25f, rightAligned.yaw, 0.05f)
        assertEquals(0f, rightAligned.pitch, 0.05f)
        assertEquals(0f, rightAligned.roll, 0.05f)
    }

    @Test
    fun `portrait sensor rotation 270 with front camera maps chin down and up nods to pitch`() {
        val angleRad = Math.toRadians(18.0).toFloat()
        val s = sin(angleRad)
        val c = cos(angleRad)

        // Chin down (nose toward -Y_screen = -X_sensor):
        // col0=(0,-1,0), col1=(c,0,s), col2=(-s,0,c)
        val chinDownRaw270 = floatArrayOf(
            0f, -1f, 0f, 0f,
            c, 0f, s, 0f,
            -s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
        val downAligned = HeadPoseExtractor.fromTransformationMatrix(
            matrix = chinDownRaw270,
            rotationDegrees = 270,
            isFrontCamera = true
        )!!
        assertEquals(0f, downAligned.yaw, 0.05f)
        assertEquals(-18f, downAligned.pitch, 0.05f)
        assertEquals(0f, downAligned.roll, 0.05f)

        // Chin up (nose toward +Y_screen = +X_sensor):
        // col0=(0,-1,0), col1=(c,0,-s), col2=(s,0,c)
        val chinUpRaw270 = floatArrayOf(
            0f, -1f, 0f, 0f,
            c, 0f, -s, 0f,
            s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
        val upAligned = HeadPoseExtractor.fromTransformationMatrix(
            matrix = chinUpRaw270,
            rotationDegrees = 270,
            isFrontCamera = true
        )!!
        assertEquals(0f, upAligned.yaw, 0.05f)
        assertEquals(18f, upAligned.pitch, 0.05f)
        assertEquals(0f, upAligned.roll, 0.05f)
    }

    @Test
    fun `aligns 90 and 180 degree sensor rotations to zero roll when upright`() {
        // 90 deg CW needed: col0=(0,1,0), col1=(-1,0,0), col2=(0,0,1)
        val uprightRaw90 = floatArrayOf(
            0f, 1f, 0f, 0f,
            -1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val pose90 = HeadPoseExtractor.fromTransformationMatrix(
            matrix = uprightRaw90,
            rotationDegrees = 90,
            isFrontCamera = true
        )!!
        assertEquals(0f, pose90.yaw, 0.05f)
        assertEquals(0f, pose90.pitch, 0.05f)
        assertEquals(0f, pose90.roll, 0.05f)

        // 180 deg CW needed: col0=(-1,0,0), col1=(0,-1,0), col2=(0,0,1)
        val uprightRaw180 = floatArrayOf(
            -1f, 0f, 0f, 0f,
            0f, -1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val pose180 = HeadPoseExtractor.fromTransformationMatrix(
            matrix = uprightRaw180,
            rotationDegrees = 180,
            isFrontCamera = true
        )!!
        assertEquals(0f, pose180.yaw, 0.05f)
        assertEquals(0f, pose180.pitch, 0.05f)
        assertEquals(0f, pose180.roll, 0.05f)
    }
}
