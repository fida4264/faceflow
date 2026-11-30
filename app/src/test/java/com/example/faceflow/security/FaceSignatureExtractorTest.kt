package com.example.faceflow.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class FaceSignatureExtractorTest {

    @Test
    fun `extract produces 16 finite normalized features`() {
        val signature = FaceSignatureExtractor.extract(canonicalFace())

        assertNotNull(signature)
        assertEquals(FaceSignatureExtractor.FEATURE_COUNT, signature!!.size)
        assertTrue(FaceSignatureExtractor.isValid(signature))
        assertTrue(signature.all { it > 0f })
        assertEquals(signature.size, FaceSignatureExtractor.FEATURE_NAMES.size)
    }

    @Test
    fun `rejects too few landmarks and invalid vectors`() {
        assertNull(FaceSignatureExtractor.extract(List(100) { FaceLandmark(0f, 0f, 0f) }))
        assertFalse(FaceSignatureExtractor.isValid(floatArrayOf(1f, 2f)))
        assertFalse(FaceSignatureExtractor.isValid(floatArrayOf(Float.NaN) + FloatArray(15)))
        assertNull(FaceSignatureExtractor.average(emptyList()))
    }

    @Test
    fun `same face matches after scale and head rotation`() {
        val enrolled = FaceSignatureExtractor.extract(canonicalFace())!!
        val live = FaceSignatureExtractor.extract(
            rotate(canonicalFace(), yawDeg = 24f, pitchDeg = -12f, rollDeg = 8f, scale = 1.7f)
        )!!

        val euclideanScore = FaceSignatureExtractor.matchScore(live, enrolled)
        val cosineScore = FaceSignatureExtractor.cosineSimilarity(live, enrolled)

        assertTrue("euclidean=$euclideanScore", euclideanScore >= FaceAuthRepository.DEFAULT_THRESHOLD)
        assertEquals(1f, cosineScore, 0.001f)
    }

    @Test
    fun `different facial geometry is rejected`() {
        val enrolled = FaceSignatureExtractor.extract(canonicalFace())!!
        val different = FaceSignatureExtractor.extract(
            canonicalFace(
                pupilSpan = 0.16f,
                noseWidth = 0.075f,
                mouthWidth = 0.19f,
                cheekWidth = 0.46f,
                faceHeight = 0.39f,
                eyeVerticalSpread = 0.04f
            )
        )!!

        val score = FaceSignatureExtractor.matchScore(different, enrolled)

        assertTrue("score=$score", score < FaceAuthRepository.DEFAULT_THRESHOLD)
    }

    @Test
    fun `rolling average keeps small per-frame variation`() {
        val base = FaceSignatureExtractor.extract(canonicalFace())!!
        val noisySamples = listOf(
            base.copyOf().also { it[0] += 0.01f },
            base.copyOf().also { it[0] -= 0.01f },
            base.copyOf().also { it[1] += 0.01f }
        )

        val averaged = FaceSignatureExtractor.average(noisySamples)!!

        assertEquals(base[0], averaged[0], 0.001f)
        assertTrue(FaceSignatureExtractor.matchScore(averaged, base) >= 0.99f)
    }

    private fun canonicalFace(
        pupilSpan: Float = 0.12f,
        noseWidth: Float = 0.04f,
        mouthWidth: Float = 0.14f,
        cheekWidth: Float = 0.36f,
        faceHeight: Float = 0.32f,
        eyeVerticalSpread: Float = 0.02f
    ): List<FaceLandmark> {
        val landmarks = MutableList(478) { FaceLandmark(0f, 0f, 0f) }

        fun set(index: Int, x: Float, y: Float, z: Float = 0f) {
            landmarks[index] = FaceLandmark(x, y, z)
        }

        set(33, -0.10f, 0f)
        set(263, 0.10f, 0f)

        set(468, -pupilSpan / 2f, eyeVerticalSpread / 2f, -0.01f)
        set(473, pupilSpan / 2f, eyeVerticalSpread / 2f, -0.01f)
        set(133, -0.025f, 0f)
        set(362, 0.025f, 0f)

        set(1, 0f, -faceHeight * 0.31f, -0.06f)
        set(168, 0f, faceHeight * 0.05f, 0f)
        set(129, -noseWidth / 2f, -faceHeight * 0.25f, -0.01f)
        set(358, noseWidth / 2f, -faceHeight * 0.25f, -0.01f)

        set(61, -mouthWidth / 2f, -faceHeight * 0.68f)
        set(291, mouthWidth / 2f, -faceHeight * 0.68f)
        set(13, 0f, -faceHeight * 0.62f)
        set(14, 0f, -faceHeight * 0.74f)

        set(234, -cheekWidth / 2f, -faceHeight * 0.16f)
        set(454, cheekWidth / 2f, -faceHeight * 0.16f)
        set(172, -cheekWidth * 0.38f, -faceHeight * 0.86f)
        set(397, cheekWidth * 0.38f, -faceHeight * 0.86f)
        set(152, 0f, -faceHeight)

        return landmarks
    }

    private fun rotate(
        landmarks: List<FaceLandmark>,
        yawDeg: Float,
        pitchDeg: Float,
        rollDeg: Float,
        scale: Float
    ): List<FaceLandmark> {
        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val roll = Math.toRadians(rollDeg.toDouble())
        val cy = cos(yaw).toFloat()
        val sy = sin(yaw).toFloat()
        val cp = cos(pitch).toFloat()
        val sp = sin(pitch).toFloat()
        val cr = cos(roll).toFloat()
        val sr = sin(roll).toFloat()

        return landmarks.map { point ->
            val x = point.x * scale
            val y = point.y * scale
            val z = point.z * scale

            val afterYawX = cy * x + sy * z
            val afterYawZ = -sy * x + cy * z
            val afterPitchY = cp * y - sp * afterYawZ
            val afterPitchZ = sp * y + cp * afterYawZ
            FaceLandmark(
                x = cr * afterYawX - sr * afterPitchY,
                y = sr * afterYawX + cr * afterPitchY,
                z = afterPitchZ
            )
        }
    }
}
