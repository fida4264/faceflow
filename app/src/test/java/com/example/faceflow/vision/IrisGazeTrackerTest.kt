package com.example.faceflow.vision

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.security.FaceLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IrisGazeTrackerTest {

    private fun face(
        mirrored: Boolean = false,
        gazeFraction: Float = 0.5f,
        verticalIrisOffset: Float = 0f,
        eyelidHalfHeight: Float = 0.01f
    ): List<FaceLandmark> {
        val points = MutableList(478) { FaceLandmark(0f, 0f, 0f) }
        val outerX = if (mirrored) 0.06f else 0f
        val innerX = if (mirrored) 0f else 0.06f
        val eyeY = 0.10f

        fun set(index: Int, x: Float, y: Float) {
            points[index] = FaceLandmark(x, y, 0f)
        }

        listOf(
            Quad(outer = 33, inner = 133, upper = 159, lower = 145, iris = 468),
            Quad(outer = 263, inner = 362, upper = 386, lower = 374, iris = 473)
        ).forEach { eye ->
            set(eye.outer, outerX, eyeY)
            set(eye.inner, innerX, eyeY)
            set(eye.upper, 0.03f, eyeY - eyelidHalfHeight)
            set(eye.lower, 0.03f, eyeY + eyelidHalfHeight)
            set(
                eye.iris,
                outerX + gazeFraction * (innerX - outerX),
                eyeY + verticalIrisOffset
            )
        }
        return points
    }

    @Test
    fun `centered irises yield zero deviation in normal and mirrored cameras`() {
        for (mirrored in listOf(false, true)) {
            val snapshot = IrisGazeTracker.track(face(mirrored = mirrored), emptyMap(), true)
            assertEquals(0f, snapshot.gazeOffsetX, 0.0001f)
            assertEquals(0f, snapshot.gazeOffsetY, 0.0001f)
            assertTrue(snapshot.eyeOpen)
        }
    }

    @Test
    fun `small natural offset stays below the on-screen limit`() {
        val snapshot = IrisGazeTracker.track(face(gazeFraction = 0.54f), emptyMap(), true)
        assertEquals(0.04f, snapshot.gazeOffsetX, 0.0001f)
        assertTrue(snapshot.gazeOffsetX <= Calibration.GAZE_ON_SCREEN_LIMIT)
    }

    @Test
    fun `sideways glance produces more than 0_16 horizontal deviation`() {
        for (mirrored in listOf(false, true)) {
            val snapshot = IrisGazeTracker.track(
                face(mirrored = mirrored, gazeFraction = 0.70f),
                emptyMap(),
                true
            )
            assertEquals(0.20f, snapshot.gazeOffsetX, 0.0001f)
            assertTrue(snapshot.gazeOffsetX > 0.16f)
        }
    }

    @Test
    fun `vertical deviation uses eye width so squinting does not fake a glance`() {
        val open = IrisGazeTracker.track(face(verticalIrisOffset = 0.012f), emptyMap(), true)
        val squinting = IrisGazeTracker.track(
            face(verticalIrisOffset = 0.012f, eyelidHalfHeight = 0.008f),
            emptyMap(),
            true
        )

        assertEquals(0.20f, open.gazeOffsetY, 0.0001f)
        assertEquals(0.20f, squinting.gazeOffsetY, 0.0001f)
        assertTrue(squinting.gazeOffsetY > 0.16f)
        assertTrue(squinting.eyeOpen)
    }

    @Test
    fun `portrait aspect ratio keeps natural open eyes marked open`() {
        // In a 480x640 portrait frame, y is compressed by 0.75 relative to x;
        // passing yToXScale = 640/480 restores true pixel aspect ratio.
        val portraitEye = face(eyelidHalfHeight = 0.005f)
        val snapshot = IrisGazeTracker.track(
            landmarks = portraitEye,
            blendshapes = emptyMap(),
            faceFound = true,
            yToXScale = 640f / 480f
        )
        assertTrue(snapshot.eyeOpen)
        assertEquals(0f, snapshot.gazeOffsetX, 0.0001f)
        assertEquals(0f, snapshot.gazeOffsetY, 0.0001f)
    }

    private data class Quad(
        val outer: Int,
        val inner: Int,
        val upper: Int,
        val lower: Int,
        val iris: Int
    )
}
