package com.example.faceflow.vision

import com.example.faceflow.security.FaceLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceAnalyzerTest {

    private fun landmarksWithEyes(
        gazeFractionX: Float = 0.5f,
        verticalIrisOffset: Float = 0f,
        eyelidHalfHeight: Float = 0.002f
    ): List<FaceLandmark> {
        val points = MutableList(478) { FaceLandmark(0f, 0f, 0f) }
        val outerX = 0f
        val innerX = 0.06f
        val eyeY = 0.10f

        listOf(
            intArrayOf(33, 133, 159, 145, 468),
            intArrayOf(263, 362, 386, 374, 473)
        ).forEach { (outer, inner, upper, lower, iris) ->
            points[outer] = FaceLandmark(outerX, eyeY, 0f)
            points[inner] = FaceLandmark(innerX, eyeY, 0f)
            points[upper] = FaceLandmark(0.03f, eyeY - eyelidHalfHeight, 0f)
            points[lower] = FaceLandmark(0.03f, eyeY + eyelidHalfHeight, 0f)
            points[iris] = FaceLandmark(
                outerX + gazeFractionX * (innerX - outerX),
                eyeY + verticalIrisOffset,
                0f
            )
        }
        return points
    }

    @Test
    fun `evaluateRawLooking returns true for live on-screen logcat readings`() {
        assertTrue(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.113f,
                gazeDx = 0.02f,
                gazeDy = 0.03f
            )
        )
        assertTrue(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.044f,
                gazeDx = 0.01f,
                gazeDy = 0.03f
            )
        )
        assertTrue(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.59f,
                gazeDx = 0.13f,
                gazeDy = 0.15f,
                maxEyeLook = 0.49f
            )
        )
    }

    @Test
    fun `evaluateRawLooking returns false when face missing, blinking, or gaze rotated away`() {
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = false,
                blinkAvg = 0.044f,
                gazeDx = 0.01f,
                gazeDy = 0.03f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.60f,
                gazeDx = 0.02f,
                gazeDy = 0.03f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.113f,
                gazeDx = 0.38f,
                gazeDy = 0.22f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.10f,
                gazeDx = 0.17f,
                gazeDy = 0.03f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.10f,
                gazeDx = 0.02f,
                gazeDy = 0.19f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.10f,
                gazeDx = 0.02f,
                gazeDy = 0.03f,
                maxEyeLook = 0.60f
            )
        )
        assertFalse(
            FaceAnalyzer.evaluateRawLooking(
                faceFound = true,
                blinkAvg = 0.10f,
                gazeDx = 0.15f,
                gazeDy = 0.03f
            )
        )
    }

    @Test
    fun `extractGaze keeps rawLooking true even when landmark eyelid aspect ratio is narrow`() {
        // eyelidHalfHeight = 0.002 -> EAR = (0.004 * 1.333) / 0.06 = 0.089 (< 0.15)
        // Live blendshapes report open eyes (0.113) and centered iris deltas (0.02, 0.03).
        val metrics = FaceAnalyzer.extractGaze(
            landmarks = landmarksWithEyes(
                gazeFractionX = 0.52f,
                verticalIrisOffset = 0.00135f,
                eyelidHalfHeight = 0.002f
            ),
            blendshapes = mapOf(
                "eyeBlinkLeft" to 0.113f,
                "eyeBlinkRight" to 0.113f
            ),
            faceFound = true,
            yToXScale = 640f / 480f
        )

        assertEquals(0.113f, metrics.blinkAvg, 0.001f)
        assertEquals(0.02f, metrics.horizontalOffset, 0.002f)
        assertEquals(0.03f, metrics.verticalOffset, 0.002f)
        assertTrue(metrics.eyesOpen)
        assertTrue(metrics.isLookingRaw)
    }

    @Test
    fun `extractGaze keeps rawLooking true for calm open eyes and tiny centered deltas`() {
        val metrics = FaceAnalyzer.extractGaze(
            landmarks = landmarksWithEyes(
                gazeFractionX = 0.5f + 0.01f,
                verticalIrisOffset = 0.00135f,
                eyelidHalfHeight = 0.002f
            ),
            blendshapes = mapOf(
                "eyeBlinkLeft" to 0.044f,
                "eyeBlinkRight" to 0.044f
            ),
            faceFound = true,
            yToXScale = 640f / 480f
        )

        assertEquals(0.044f, metrics.blinkAvg, 0.001f)
        assertEquals(0.01f, metrics.horizontalOffset, 0.002f)
        assertEquals(0.03f, metrics.verticalOffset, 0.002f)
        assertTrue(metrics.isLookingRaw)
    }

    @Test
    fun `gazeSmoother uses two-frame OR so look return is immediate`() {
        val smoother = FaceAnalyzer.GazeSmoother()
        val onScreen = FaceAnalyzer.GazeMetrics(
            blinkAvg = 0.044f,
            horizontalOffset = 0.01f,
            verticalOffset = 0.03f,
            maxEyeLook = 0.10f,
            eyesOpen = true,
            isLookingRaw = true
        )
        val blink = FaceAnalyzer.GazeMetrics(
            blinkAvg = 0.72f,
            horizontalOffset = 0.02f,
            verticalOffset = 0.03f,
            maxEyeLook = 0.20f,
            eyesOpen = false,
            isLookingRaw = false
        )
        val lookAway = FaceAnalyzer.GazeMetrics(
            blinkAvg = 0.10f,
            horizontalOffset = 0.38f,
            verticalOffset = 0.22f,
            maxEyeLook = 0.70f,
            eyesOpen = true,
            isLookingRaw = false
        )

        assertTrue(smoother.update(onScreen).isLookingRaw)
        assertTrue(smoother.update(onScreen).isLookingRaw)
        assertTrue(smoother.update(blink).isLookingRaw)

        assertTrue(smoother.update(onScreen).isLookingRaw)
        assertTrue(smoother.update(onScreen).isLookingRaw)
        assertTrue(smoother.update(lookAway).isLookingRaw)
        assertFalse(smoother.update(lookAway).isLookingRaw)

        // The first on-screen frame flips attention straight back on.
        assertTrue(smoother.update(onScreen).isLookingRaw)
        assertTrue(smoother.update(onScreen).isLookingRaw)
    }
}
