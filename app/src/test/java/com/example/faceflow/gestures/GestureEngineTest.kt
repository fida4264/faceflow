package com.example.faceflow.gestures

import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.gestures.detectors.HeadLeftDetector
import com.example.faceflow.gestures.detectors.HeadRightDetector
import com.example.faceflow.gestures.detectors.NodDownDetector
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureEngineTest {

    private fun raisedBrow(timestampMs: Long, yaw: Float = 0f, pitch: Float = 0f) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.85f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to 0.70f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to 0.70f
        ),
        yaw = yaw,
        pitch = pitch,
        faceFound = true,
        timestampMs = timestampMs
    )

    private fun neutralBrow(timestampMs: Long, yaw: Float = 0f, pitch: Float = 0f) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.05f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to 0.05f,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to 0.05f
        ),
        yaw = yaw,
        pitch = pitch,
        faceFound = true,
        timestampMs = timestampMs
    )

    private fun warmUpNeutralBaseline(
        engine: GestureEngine,
        startMs: Long = 0L,
        yaw: Float = 0f,
        pitch: Float = 0f
    ) {
        assertNull(engine.process(neutralBrow(startMs, yaw = yaw, pitch = pitch)))
        assertNull(engine.process(neutralBrow(startMs + 250L, yaw = yaw, pitch = pitch)))
        assertNull(engine.process(neutralBrow(startMs + 500L, yaw = yaw, pitch = pitch)))
    }

    @Test
    fun `enforces 550 ms global cooldown across consecutive raises`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)

        assertNull(engine.process(raisedBrow(600L)))
        val first = engine.process(raisedBrow(680L))
        assertEquals(GestureEvent(GestureType.EYEBROW_RAISE, 680L), first)

        assertNull(engine.process(neutralBrow(780L)))
        assertNull(engine.process(raisedBrow(820L)))
        assertNull(engine.process(raisedBrow(900L)))

        assertNull(engine.process(raisedBrow(1300L)))
        assertNull(engine.process(neutralBrow(1400L)))
        assertNull(engine.process(raisedBrow(1450L)))
        val second = engine.process(raisedBrow(1530L))
        assertEquals(GestureEvent(GestureType.EYEBROW_RAISE, 1530L), second)
    }

    @Test
    fun `reset clears cooldown and detector state`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)
        assertNull(engine.process(raisedBrow(600L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(680L))?.gesture)

        engine.reset()

        warmUpNeutralBaseline(engine, startMs = 800L)
        assertNull(engine.process(raisedBrow(1300L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(1380L))?.gesture)
    }

    @Test
    fun `enforces global cooldown across different phase 2 detectors`() {
        val engine = GestureEngine(
            detectors = listOf(
                EyebrowRaiseDetector(),
                HeadLeftDetector(),
                HeadRightDetector(),
                NodDownDetector()
            ),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)

        assertNull(engine.process(FaceSignals(yaw = -14f, faceFound = true, timestampMs = 600L)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(FaceSignals(yaw = -14f, faceFound = true, timestampMs = 680L))
        )

        assertNull(engine.process(FaceSignals(pitch = 18f, faceFound = true, timestampMs = 800L)))
        assertNull(engine.process(FaceSignals(pitch = 18f, faceFound = true, timestampMs = 880L)))

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 950L)))
        assertNull(engine.process(FaceSignals(yaw = 14f, faceFound = true, timestampMs = 1250L)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 1330L),
            engine.process(FaceSignals(yaw = 14f, faceFound = true, timestampMs = 1330L))
        )
    }

    @Test
    fun `captures tilted resting neutral pose so holding phone at minus 26 deg pitch never triggers NOD_DOWN`() {
        val engine = GestureEngine(
            detectors = listOf(
                HeadLeftDetector(),
                HeadRightDetector(),
                NodDownDetector()
            ),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L, yaw = 4f, pitch = -26f)
        assertEquals(-26f, engine.neutralPitchBaseline, 0.1f)
        assertEquals(4f, engine.neutralYawBaseline, 0.1f)

        for (t in 600L..2000L step 100L) {
            assertNull(engine.process(FaceSignals(yaw = 4f, pitch = -26f, faceFound = true, timestampMs = t)))
        }

        assertNull(engine.process(FaceSignals(yaw = 4f, pitch = -9f, faceFound = true, timestampMs = 2100L)))
        assertEquals(
            GestureEvent(GestureType.NOD_DOWN, 2180L),
            engine.process(FaceSignals(yaw = 4f, pitch = -9f, faceFound = true, timestampMs = 2180L))
        )

        assertNull(engine.process(FaceSignals(yaw = 4f, pitch = -26f, faceFound = true, timestampMs = 2300L)))
        assertNull(engine.process(FaceSignals(yaw = -10f, pitch = -26f, faceFound = true, timestampMs = 3000L)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 3080L),
            engine.process(FaceSignals(yaw = -10f, pitch = -26f, faceFound = true, timestampMs = 3080L))
        )
    }

    @Test
    fun `re-captures neutral baseline when faceFound transitions from false to true`() {
        val engine = GestureEngine(
            detectors = listOf(NodDownDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L, pitch = 0f)
        assertEquals(0f, engine.neutralPitchBaseline, 0.1f)

        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 600L)))
        warmUpNeutralBaseline(engine, startMs = 1000L, pitch = 26f)
        assertEquals(26f, engine.neutralPitchBaseline, 0.1f)

        assertNull(engine.process(FaceSignals(pitch = 26f, faceFound = true, timestampMs = 1600L)))
        assertNull(engine.process(FaceSignals(pitch = 26f, faceFound = true, timestampMs = 1800L)))

        assertNull(engine.process(FaceSignals(pitch = 42f, faceFound = true, timestampMs = 1900L)))
        assertEquals(
            GestureEvent(GestureType.NOD_DOWN, 1980L),
            engine.process(FaceSignals(pitch = 42f, faceFound = true, timestampMs = 1980L))
        )
    }

    @Test
    fun `slowly adapts baseline during gradual posture drift without triggering NOD_DOWN`() {
        val engine = GestureEngine(
            detectors = listOf(NodDownDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L, pitch = 0f)

        var t = 600L
        for (step in 1..24) {
            assertNull(
                engine.process(
                    FaceSignals(pitch = step.toFloat(), faceFound = true, timestampMs = t)
                )
            )
            t += 250L
        }
        assertNull(engine.process(FaceSignals(pitch = 24f, faceFound = true, timestampMs = t)))
    }

    @Test
    fun `eyebrow raise fires only once per raise-and-release cycle while held`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)

        assertNull(engine.process(raisedBrow(600L)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(raisedBrow(680L))
        )
        for (t in 760L..2600L step 80L) {
            assertNull(engine.process(raisedBrow(t)))
        }
    }

    @Test
    fun `look away pauses after 1200 ms without face and resumes after 250 ms with face`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 0L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 250L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 500L)))

        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 600L)))
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 1200L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1800L),
            engine.process(FaceSignals(faceFound = false, timestampMs = 1800L))
        )
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 1900L)))

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 2000L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 2200L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_RESUME, 2250L),
            engine.process(FaceSignals(faceFound = true, timestampMs = 2250L))
        )
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 2400L)))
    }

    @Test
    fun `look away pauses after 1200 ms with yaw beyond 35 degrees and resumes after 250 ms centered`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(FaceSignals(yaw = 0f, faceFound = true, timestampMs = 0L)))
        assertNull(engine.process(FaceSignals(yaw = 0f, faceFound = true, timestampMs = 250L)))
        assertNull(engine.process(FaceSignals(yaw = 0f, faceFound = true, timestampMs = 500L)))

        assertNull(engine.process(FaceSignals(yaw = 36f, faceFound = true, timestampMs = 600L)))
        assertNull(engine.process(FaceSignals(yaw = -36f, faceFound = true, timestampMs = 1200L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1800L),
            engine.process(FaceSignals(yaw = 40f, faceFound = true, timestampMs = 1800L))
        )
        assertNull(engine.process(FaceSignals(yaw = 36f, faceFound = true, timestampMs = 1900L)))

        assertNull(engine.process(FaceSignals(yaw = 20f, faceFound = true, timestampMs = 2000L)))
        assertNull(engine.process(FaceSignals(yaw = 8f, faceFound = true, timestampMs = 2200L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_RESUME, 2250L),
            engine.process(FaceSignals(yaw = 0f, faceFound = true, timestampMs = 2250L))
        )
        assertNull(engine.process(FaceSignals(yaw = 0f, faceFound = true, timestampMs = 2400L)))
    }

    @Test
    fun `look away pause bypasses directional gesture cooldown`() {
        val engine = GestureEngine(
            detectors = listOf(HeadLeftDetector()),
            cooldownMs = 2000L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)
        assertNull(engine.process(FaceSignals(yaw = -14f, faceFound = true, timestampMs = 600L)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(FaceSignals(yaw = -14f, faceFound = true, timestampMs = 680L))
        )

        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 700L)))
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 1300L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1900L),
            engine.process(FaceSignals(faceFound = false, timestampMs = 1900L))
        )
    }

    @Test
    fun `brief look away does not pause playback`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 0L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 500L)))
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 600L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 1700L)))

        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 1800L)))
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 2900L)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 3000L),
            engine.process(FaceSignals(faceFound = false, timestampMs = 3000L))
        )
    }

    @Test
    fun `reset clears auto-paused look away state`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 0L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 500L)))
        assertNull(engine.process(FaceSignals(faceFound = false, timestampMs = 600L)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            engine.process(FaceSignals(faceFound = false, timestampMs = 1800L))?.gesture
        )

        engine.reset()

        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 1900L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 2150L)))
        assertNull(engine.process(FaceSignals(faceFound = true, timestampMs = 2400L)))
    }
}
