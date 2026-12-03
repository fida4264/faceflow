package com.example.faceflow.gestures

import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.gestures.detectors.HeadLeftDetector
import com.example.faceflow.gestures.detectors.HeadRightDetector
import com.example.faceflow.security.FaceAuthConfig
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.security.FaceProfile
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureEngineTest {

    private fun raisedBrow(
        timestampMs: Long,
        yaw: Float = 0f,
        pitch: Float = 0f,
        brow: Float = 0.85f,
        looking: Boolean = true,
        faceFound: Boolean = looking,
        maxEyeLook: Float = 0f,
        gazeX: Float = 0f,
        gazeY: Float = 0f
    ) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to brow,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to brow,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to brow
        ),
        yaw = yaw,
        pitch = pitch,
        faceFound = faceFound,
        isLookingAtScreen = looking,
        gazeOffsetX = gazeX,
        gazeOffsetY = gazeY,
        maxEyeLook = maxEyeLook,
        timestampMs = timestampMs
    )

    private fun neutralBrow(
        timestampMs: Long,
        yaw: Float = 0f,
        pitch: Float = 0f,
        looking: Boolean = true,
        brow: Float = 0.05f,
        gazeX: Float = 0f,
        gazeY: Float = 0f
    ) = FaceSignals(
        blendshapes = mapOf(
            EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to brow,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to brow,
            EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to brow
        ),
        yaw = yaw,
        pitch = pitch,
        faceFound = looking,
        isLookingAtScreen = looking,
        gazeOffsetX = gazeX,
        gazeOffsetY = gazeY,
        timestampMs = timestampMs
    )

    private fun pose(
        timestampMs: Long,
        yaw: Float = 0f,
        pitch: Float = 0f,
        looking: Boolean = true,
        faceFound: Boolean = looking,
        gazeX: Float = 0f,
        gazeY: Float = 0f,
        maxEyeLook: Float = 0f
    ) = FaceSignals(
        yaw = yaw,
        pitch = pitch,
        faceFound = faceFound,
        isLookingAtScreen = looking,
        gazeOffsetX = gazeX,
        gazeOffsetY = gazeY,
        maxEyeLook = maxEyeLook,
        timestampMs = timestampMs
    )

    private fun gaze(
        timestampMs: Long,
        looking: Boolean,
        faceFound: Boolean = looking,
        gazeX: Float = 0f,
        gazeY: Float = 0f
    ) = FaceSignals(
        faceFound = faceFound,
        isLookingAtScreen = looking,
        gazeOffsetX = gazeX,
        gazeOffsetY = gazeY,
        timestampMs = timestampMs
    )

    private fun warmUpNeutralBaseline(
        engine: GestureEngine,
        startMs: Long = 0L,
        yaw: Float = 0f,
        pitch: Float = 0f,
        gazeX: Float = 0f,
        gazeY: Float = 0f
    ) {
        assertNull(
            engine.process(neutralBrow(startMs, yaw = yaw, pitch = pitch, gazeX = gazeX, gazeY = gazeY))
        )
        assertNull(
            engine.process(
                neutralBrow(startMs + 250L, yaw = yaw, pitch = pitch, gazeX = gazeX, gazeY = gazeY)
            )
        )
        assertNull(
            engine.process(
                neutralBrow(startMs + 500L, yaw = yaw, pitch = pitch, gazeX = gazeX, gazeY = gazeY)
            )
        )
    }

    private fun signalFor(gesture: GestureType, timestampMs: Long, looking: Boolean): FaceSignals =
        when (gesture) {
            GestureType.EYEBROW_RAISE -> raisedBrow(timestampMs, looking = looking)
            GestureType.HEAD_LEFT -> pose(timestampMs, yaw = -16f, looking = looking)
            GestureType.HEAD_RIGHT -> pose(timestampMs, yaw = 10f, looking = looking)
            else -> throw IllegalArgumentException("Not a directional gesture: $gesture")
        }

    @Test
    fun `enforces 600 ms global cooldown across consecutive raises`() {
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
    fun `enforces global cooldown and neutral gate across different detectors`() {
        val engine = GestureEngine(
            detectors = listOf(
                EyebrowRaiseDetector(),
                HeadLeftDetector(),
                HeadRightDetector()
            ),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)

        assertNull(engine.process(pose(600L, yaw = -14f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(pose(680L, yaw = -14f))
        )

        assertNull(engine.process(pose(800L, pitch = 18f)))
        assertNull(engine.process(pose(880L, pitch = 18f)))

        assertNull(engine.process(pose(950L)))
        assertNull(engine.process(pose(1400L, yaw = 8f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 1480L),
            engine.process(pose(1480L, yaw = 8f))
        )
    }

    @Test
    fun `holding the phone at any pitch never triggers a scroll`() {
        val engine = GestureEngine(
            detectors = listOf(
                HeadLeftDetector(),
                HeadRightDetector()
            ),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, startMs = 0L, yaw = 4f, pitch = -26f)
        assertEquals(-26f, engine.neutralPitchBaseline, 0.1f)
        assertEquals(4f, engine.neutralYawBaseline, 0.1f)

        // Pitch is completely ignored now: nodding or tilting the phone through
        // this whole range must never emit a gesture.
        var t = 600L
        for (pitch in listOf(-40f, -26f, -9f, 0f, 20f, 40f)) {
            repeat(10) {
                assertNull(engine.process(pose(t, yaw = 4f, pitch = pitch)))
                t += 100L
            }
        }

        assertNull(engine.process(pose(t, yaw = 4f, pitch = -9f)))
        t += 100L
        assertNull(engine.process(pose(t, yaw = 4f, pitch = -9f)))

        assertNull(engine.process(pose(t + 100L, yaw = -10f, pitch = -26f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, t + 180L),
            engine.process(pose(t + 180L, yaw = -10f, pitch = -26f))
        )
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
    fun `every directional gesture requires eyes on screen and resets pending hold timers`() {
        val directionalGestures = listOf(
            GestureType.EYEBROW_RAISE,
            GestureType.HEAD_LEFT,
            GestureType.HEAD_RIGHT
        )
        for (gesture in directionalGestures) {
            val engine = GestureEngine(cooldownMs = 700L)
            warmUpNeutralBaseline(engine)

            assertNull(engine.process(signalFor(gesture, 600L, looking = false)))
            assertNull(engine.process(signalFor(gesture, 680L, looking = false)))
            assertNull(engine.process(neutralBrow(760L)))
            assertNull(engine.process(signalFor(gesture, 840L, looking = true)))
            assertEquals(
                gesture,
                engine.process(signalFor(gesture, 920L, looking = true))?.gesture
            )
        }
    }

    @Test
    fun `look away pauses after 700 ms of gaze off screen and resumes after 120 ms back`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(gaze(0L, looking = true)))
        assertNull(engine.process(gaze(250L, looking = true)))
        assertNull(engine.process(gaze(500L, looking = true)))

        assertNull(engine.process(gaze(600L, looking = false)))
        assertNull(engine.process(gaze(1200L, looking = false)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1300L),
            engine.process(gaze(1300L, looking = false))
        )
        assertNull(engine.process(gaze(1500L, looking = false)))

        assertNull(engine.process(gaze(1700L, looking = true)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_RESUME, 1820L),
            engine.process(gaze(1820L, looking = true))
        )
        assertNull(engine.process(gaze(2100L, looking = true)))
    }

    @Test
    fun `face leaving the frame also drives look away pause and resume`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(gaze(0L, looking = true)))
        assertNull(engine.process(gaze(500L, looking = true)))

        assertNull(engine.process(gaze(600L, looking = false, faceFound = false)))
        assertNull(engine.process(gaze(1200L, looking = false, faceFound = false)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            engine.process(gaze(1300L, looking = false, faceFound = false))?.gesture
        )

        assertNull(engine.process(gaze(1600L, looking = true)))
        assertEquals(
            GestureType.LOOK_AWAY_RESUME,
            engine.process(gaze(1720L, looking = true))?.gesture
        )
    }

    @Test
    fun `brief gaze away does not pause playback`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(gaze(0L, looking = true)))
        assertNull(engine.process(gaze(500L, looking = true)))
        assertNull(engine.process(gaze(600L, looking = false)))
        assertNull(engine.process(gaze(1300L, looking = true)))

        assertNull(engine.process(gaze(1500L, looking = false)))
        assertNull(engine.process(gaze(2200L, looking = true)))
        assertNull(engine.process(gaze(2400L, looking = false)))
        assertNull(engine.process(gaze(3100L, looking = true)))
        assertNull(engine.process(gaze(3300L, looking = false)))
        assertNull(engine.process(gaze(3900L, looking = false)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            engine.process(gaze(4100L, looking = false))?.gesture
        )
    }

    @Test
    fun `look away pause bypasses directional gesture cooldown`() {
        val engine = GestureEngine(
            detectors = listOf(HeadLeftDetector()),
            cooldownMs = 2000L
        )

        warmUpNeutralBaseline(engine, startMs = 0L)
        assertNull(engine.process(pose(600L, yaw = -14f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(pose(680L, yaw = -14f))
        )

        assertNull(engine.process(gaze(700L, looking = false)))
        assertNull(engine.process(gaze(1300L, looking = false)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1450L),
            engine.process(gaze(1450L, looking = false))
        )
    }

    @Test
    fun `reset clears auto-paused look away state`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 550L)

        assertNull(engine.process(gaze(0L, looking = true)))
        assertNull(engine.process(gaze(500L, looking = true)))
        assertNull(engine.process(gaze(600L, looking = false)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            engine.process(gaze(1350L, looking = false))?.gesture
        )

        engine.reset()

        assertNull(engine.process(gaze(1900L, looking = true)))
        assertNull(engine.process(gaze(2150L, looking = true)))
        assertNull(engine.process(gaze(2400L, looking = true)))
    }

    @Test
    fun `single winner is the largest normalized margin and losers lose their hold timers`() {
        val engine = GestureEngine(
            detectors = listOf(
                EyebrowRaiseDetector(),
                HeadLeftDetector(),
                HeadRightDetector()
            ),
            cooldownMs = 700L
        )
        warmUpNeutralBaseline(engine)

        assertNull(engine.process(raisedBrow(600L, yaw = -30f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(raisedBrow(680L, yaw = -30f))
        )

        for (t in 760L..1300L step 80L) {
            assertNull(engine.process(raisedBrow(t, yaw = -30f)))
        }
        assertNull(engine.process(neutralBrow(1400L)))
        assertNull(engine.process(raisedBrow(1500L)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 1580L),
            engine.process(raisedBrow(1580L))
        )
    }

    @Test
    fun `largest normalized margin can also be the eyebrow rather than the head turn`() {
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector(), HeadLeftDetector()),
            cooldownMs = 700L
        )
        warmUpNeutralBaseline(engine)

        assertNull(engine.process(raisedBrow(600L, yaw = -14f, brow = 1.0f)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(raisedBrow(680L, yaw = -14f, brow = 1.0f))
        )
        assertNull(engine.process(raisedBrow(760L, yaw = -14f, brow = 1.0f)))
    }

    @Test
    fun `next gesture requires signals below 45 percent of trigger as well as hysteresis`() {
        val engine = GestureEngine(
            detectors = listOf(HeadLeftDetector(), HeadRightDetector()),
            cooldownMs = 650L
        )
        warmUpNeutralBaseline(engine)

        assertNull(engine.process(pose(600L, yaw = -14f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 680L),
            engine.process(pose(680L, yaw = -14f))
        )

        // Past cooldown (680 + 720 > 650), -4.5 deg is 50% of 9.0 deg (> 45% re-arm limit),
        // so the engine must stay disarmed and block other gestures until <= 4.05 deg.
        for (t in 760L..1400L step 80L) {
            assertNull(engine.process(pose(t, yaw = -4.5f)))
        }
        assertNull(engine.process(pose(1500L, yaw = -4.0f)))
        assertNull(engine.process(pose(1600L, yaw = 8f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 1680L),
            engine.process(pose(1680L, yaw = 8f))
        )
    }

    @Test
    fun `light 7_5 degree right turn fires after 45 ms and re-arms below 3_2`() {
        val engine = GestureEngine(
            detectors = listOf(HeadRightDetector()),
            cooldownMs = 550L
        )
        warmUpNeutralBaseline(engine, startMs = 0L)

        // 7.4 degrees stays below the trigger, even while held.
        assertNull(engine.process(pose(600L, yaw = 7.4f)))
        assertNull(engine.process(pose(680L, yaw = 7.4f)))

        // A light 8 degree turn only needs a 45 ms hold.
        assertNull(engine.process(pose(700L, yaw = 8f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 745L),
            engine.process(pose(745L, yaw = 8f))
        )

        // Holding the turn never fires again.
        assertNull(engine.process(pose(820L, yaw = 8f)))

        // 3.3 degrees is still above the 3.2 degree re-arm point; 3.1 releases it.
        assertNull(engine.process(pose(1000L, yaw = 3.3f)))
        assertNull(engine.process(pose(1100L, yaw = 3.1f)))

        // Past the 550 ms cooldown, one more 45 ms hold fires again.
        assertNull(engine.process(pose(1300L, yaw = 8f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 1345L),
            engine.process(pose(1345L, yaw = 8f))
        )
    }

    private fun blinkFrame(
        timestampMs: Long,
        blinkAvg: Float,
        looking: Boolean = blinkAvg < 0.60f,
        faceFound: Boolean = true,
        signature: FloatArray? = null
    ) = FaceSignals(
        faceFound = faceFound,
        isLookingAtScreen = looking,
        blinkAvg = blinkAvg,
        signature = signature,
        timestampMs = timestampMs
    )

    @Test
    fun `double blink triggers once when authorized and looking at screen`() {
        val owner = FloatArray(16) { 0f }.also { it[0] = 1f }
        val profile = FaceProfile("1", "Owner", owner, 100L)
        val engine = GestureEngine(
            detectors = emptyList(),
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            ),
            cooldownMs = 550L
        )

        // Warm up neutral baseline while authorized and looking at screen.
        assertNull(engine.process(blinkFrame(0L, blinkAvg = 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(250L, blinkAvg = 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(500L, blinkAvg = 0.05f, looking = true, signature = owner)))
        assertEquals(FaceAuthState.AUTHORIZED, engine.authState)

        // Single-frame closure at 15 FPS counts, even if isLookingAtScreen drops during blink.
        assertNull(engine.process(blinkFrame(600L, blinkAvg = 0.55f, looking = false, signature = owner)))
        // A look-away frame while the eyes are still shut must NOT cancel the blink.
        assertNull(engine.process(blinkFrame(650L, blinkAvg = 0.60f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(700L, blinkAvg = 0.10f, looking = true, signature = owner)))

        // Blink 2 within 850 ms: triggers DOUBLE_BLINK once.
        assertNull(engine.process(blinkFrame(800L, blinkAvg = 0.75f, looking = false, signature = owner)))
        assertEquals(
            GestureEvent(GestureType.DOUBLE_BLINK, 900L),
            engine.process(blinkFrame(900L, blinkAvg = 0.10f, looking = true, signature = owner))
        )
    }

    @Test
    fun `double blink only counts blinks whose eyes reopen while looking at the screen`() {
        val owner = FloatArray(16) { 0f }.also { it[0] = 1f }
        val profile = FaceProfile("1", "Owner", owner, 100L)
        val engine = GestureEngine(
            detectors = emptyList(),
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            ),
            cooldownMs = 550L
        )

        assertNull(engine.process(blinkFrame(0L, blinkAvg = 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(250L, blinkAvg = 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(500L, blinkAvg = 0.05f, looking = true, signature = owner)))

        // Eyes reopen while looking away: this blink must not count.
        assertNull(engine.process(blinkFrame(600L, blinkAvg = 0.70f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(700L, blinkAvg = 0.10f, looking = false, signature = owner)))

        // First valid blink (reopens while looking at the screen).
        assertNull(engine.process(blinkFrame(800L, blinkAvg = 0.70f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(900L, blinkAvg = 0.10f, looking = true, signature = owner)))

        // Second valid blink within 850 ms completes the double blink.
        assertNull(engine.process(blinkFrame(1000L, blinkAvg = 0.70f, looking = false, signature = owner)))
        assertEquals(
            GestureEvent(GestureType.DOUBLE_BLINK, 1100L),
            engine.process(blinkFrame(1100L, blinkAvg = 0.10f, looking = true, signature = owner))
        )
    }

    @Test
    fun `double blink enforces 900 ms cooldown and rejects triple blinks and unauth`() {
        val owner = FloatArray(16) { 0f }.also { it[0] = 1f }
        val stranger = FloatArray(16) { 0f }.also { it[1] = 1f }
        val profile = FaceProfile("1", "Owner", owner, 100L)
        val engine = GestureEngine(
            detectors = emptyList(),
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            ),
            cooldownMs = 550L
        )

        assertNull(engine.process(blinkFrame(0L, 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(250L, 0.05f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(500L, 0.05f, looking = true, signature = owner)))

        // Trigger initial DOUBLE_BLINK at t = 900 ms.
        assertNull(engine.process(blinkFrame(600L, 0.70f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(700L, 0.10f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(800L, 0.70f, looking = false, signature = owner)))
        assertEquals(
            GestureEvent(GestureType.DOUBLE_BLINK, 900L),
            engine.process(blinkFrame(900L, 0.10f, looking = true, signature = owner))
        )

        // 3rd blink during 900 ms cooldown must be ignored
        assertNull(engine.process(blinkFrame(1100L, 0.70f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(1200L, 0.10f, looking = true, signature = owner)))

        // After cooldown, need another full double blink sequence
        assertNull(engine.process(blinkFrame(2000L, 0.70f, looking = false, signature = owner)))
        assertNull(engine.process(blinkFrame(2100L, 0.10f, looking = true, signature = owner)))
        assertNull(engine.process(blinkFrame(2200L, 0.70f, looking = false, signature = owner)))
        assertEquals(
            GestureEvent(GestureType.DOUBLE_BLINK, 2300L),
            engine.process(blinkFrame(2300L, 0.10f, looking = true, signature = owner))
        )

        // An unrecognized face cannot trigger DOUBLE_BLINK.
        assertNull(engine.process(blinkFrame(3100L, 0.75f, looking = false, signature = stranger)))
        assertNull(engine.process(blinkFrame(3200L, 0.10f, looking = true, signature = stranger)))
        assertNull(engine.process(blinkFrame(3300L, 0.75f, looking = false, signature = stranger)))
        assertNull(engine.process(blinkFrame(3400L, 0.10f, looking = true, signature = stranger)))
    }

    @Test
    fun `engine trusts the attention flag and ignores raw gaze offsets`() {
        val engine = GestureEngine(
            calibration = Calibration(
                neutralGazeX = 0.12f,
                neutralGazeY = -0.10f,
                gazeTriggerDelta = 0.14f
            ),
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 550L
        )

        warmUpNeutralBaseline(engine, gazeX = 0.30f, gazeY = 0.30f)
        assertNull(engine.process(raisedBrow(600L, gazeX = 0.30f, gazeY = 0.30f)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(raisedBrow(680L, gazeX = 0.30f, gazeY = 0.30f))
        )
    }

    @Test
    fun `legacy neutral gaze of 0_92 is sanitized and does not block gestures`() {
        val calibration = Calibration(neutralGazeX = 0.92f, neutralGazeY = -0.92f)
        assertEquals(0f, calibration.neutralGazeX, 0.0001f)
        assertEquals(0f, calibration.neutralGazeY, 0.0001f)

        val engine = GestureEngine(
            calibration = calibration,
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 550L
        )
        warmUpNeutralBaseline(engine, gazeX = 0.03f, gazeY = 0.02f)
        assertNull(engine.process(raisedBrow(600L, gazeX = 0.03f, gazeY = 0.02f)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(raisedBrow(680L, gazeX = 0.03f, gazeY = 0.02f))
        )
    }

    @Test
    fun `look away uses the attention flag and ignores gaze magnitude`() {
        val engine = GestureEngine(detectors = emptyList(), cooldownMs = 650L)

        assertNull(engine.process(gaze(0L, looking = true, gazeX = 0.30f, gazeY = 0.30f)))
        assertNull(engine.process(gaze(600L, looking = false, gazeX = 0.02f, gazeY = 0.02f)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1300L),
            engine.process(gaze(1300L, looking = false, gazeX = 0.02f, gazeY = 0.02f))
        )
        assertNull(engine.process(gaze(1500L, looking = true, gazeX = 0.30f, gazeY = 0.30f)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_RESUME, 1620L),
            engine.process(gaze(1620L, looking = true, gazeX = 0.30f, gazeY = 0.30f))
        )
    }

    @Test
    fun `strict face auth blocks unrecognized face every frame and relocks after 400 ms`() {
        val owner = FloatArray(16) { 0.5f }
        // Orthogonal geometry: cosine similarity with the enrolled vector is 0.
        val stranger = FloatArray(16) { 0f }.also { it[0] = 1f }
        val profile = FaceProfile("1", "Owner", owner, 100L)
        val engine = GestureEngine(
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            ),
            cooldownMs = 650L
        )

        fun faceFrame(
            timestampMs: Long,
            embedding: FloatArray,
            faceFound: Boolean = true,
            yaw: Float = 0f,
            brow: Float = 0.05f
        ) = FaceSignals(
            blendshapes = mapOf(
                EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to brow,
                EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_LEFT to brow,
                EyebrowRaiseDetector.BLENDSHAPE_BROW_OUTER_UP_RIGHT to brow
            ),
            yaw = yaw,
            faceFound = faceFound,
            isLookingAtScreen = faceFound,
            signature = embedding,
            timestampMs = timestampMs
        )

        fun ownerFrame(timestampMs: Long, faceFound: Boolean = true, brow: Float = 0.05f) =
            faceFrame(timestampMs, owner, faceFound, brow = brow)

        fun strangerFrame(timestampMs: Long, yaw: Float = 0f, brow: Float = 0.05f) =
            faceFrame(timestampMs, stranger, yaw = yaw, brow = brow)

        // Owner is verified on every frame and completes the neutral baseline.
        assertNull(engine.process(ownerFrame(0L)))
        assertNull(engine.process(ownerFrame(100L)))
        assertNull(engine.process(ownerFrame(200L)))
        assertNull(engine.process(ownerFrame(500L)))
        assertEquals(FaceAuthState.AUTHORIZED, engine.authState)
        assertEquals("Owner", engine.matchedFaceProfile?.name)

        // A different face is blocked immediately, even while the short state
        // debounce still reports AUTHORIZED to the bubble.
        assertNull(engine.process(strangerFrame(600L, yaw = -16f, brow = 0.85f)))
        assertNull(engine.process(strangerFrame(700L, yaw = -16f, brow = 0.85f)))
        assertEquals(FaceAuthState.AUTHORIZED, engine.authState)
        assertNull(engine.matchedFaceProfile)

        // After more than 400 ms of mismatch the session state locks too.
        assertNull(engine.process(strangerFrame(1001L, yaw = -16f, brow = 0.85f)))
        assertEquals(FaceAuthState.UNAUTHORIZED, engine.authState)
        assertNull(engine.process(strangerFrame(1100L, yaw = -16f, brow = 0.85f)))

        // A missing face is unauthorized on the very first frame.
        assertNull(engine.process(ownerFrame(1200L, faceFound = false)))
        assertEquals(FaceAuthState.UNAUTHORIZED, engine.authState)
        assertNull(engine.matchedFaceProfile)

        // The enrolled face restores access, and legitimate gestures work again.
        assertNull(engine.process(ownerFrame(1300L)))
        assertEquals(FaceAuthState.AUTHORIZED, engine.authState)
        assertEquals("Owner", engine.matchedFaceProfile?.name)
        assertNull(engine.process(ownerFrame(1400L)))
        assertNull(engine.process(ownerFrame(1480L, brow = 0.85f)))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 1560L),
            engine.process(ownerFrame(1560L, brow = 0.85f))
        )
    }

    @Test
    fun `strict face auth blocks when enabled with empty profiles and accepts multiple enrolled users`() {
        val admin = FloatArray(16) { 0f }.also { it[0] = 1f }
        val guest = FloatArray(16) { 0f }.also { it[1] = 1f }
        val stranger = FloatArray(16) { 0f }.also { it[2] = 1f }

        val emptyEngine = GestureEngine(
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = emptyList()
            ),
            cooldownMs = 550L
        )
        assertEquals(FaceAuthState.UNAUTHORIZED, emptyEngine.authState)
        assertNull(
            emptyEngine.process(
                FaceSignals(
                    blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.90f),
                    faceFound = true,
                    isLookingAtScreen = true,
                    signature = admin,
                    timestampMs = 0L
                )
            )
        )
        assertEquals(FaceAuthState.UNAUTHORIZED, emptyEngine.authState)

        val multiUserEngine = GestureEngine(
            faceAuthConfig = FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(
                    FaceProfile("1", "Admin", admin, 100L),
                    FaceProfile("2", "Guest", guest, 200L)
                )
            ),
            cooldownMs = 550L
        )

        fun signal(ts: Long, sig: FloatArray, brow: Float = 0.05f) = FaceSignals(
            blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to brow),
            faceFound = true,
            isLookingAtScreen = true,
            signature = sig,
            timestampMs = ts
        )

        // Warm up neutral baseline as Admin.
        assertNull(multiUserEngine.process(signal(0L, admin)))
        assertNull(multiUserEngine.process(signal(250L, admin)))
        assertNull(multiUserEngine.process(signal(500L, admin)))
        assertEquals(FaceAuthState.AUTHORIZED, multiUserEngine.authState)
        assertEquals("Admin", multiUserEngine.matchedFaceProfile?.name)

        // Guest is also enrolled and can perform gestures.
        assertNull(multiUserEngine.process(signal(600L, guest, brow = 0.85f)))
        assertEquals(FaceAuthState.AUTHORIZED, multiUserEngine.authState)
        assertEquals("Guest", multiUserEngine.matchedFaceProfile?.name)
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            multiUserEngine.process(signal(680L, guest, brow = 0.85f))
        )

        // Stranger is blocked immediately and locks after > 400 ms.
        assertNull(multiUserEngine.process(signal(1400L, stranger, brow = 0.85f)))
        assertNull(multiUserEngine.process(signal(1801L, stranger, brow = 0.85f)))
        assertEquals(FaceAuthState.UNAUTHORIZED, multiUserEngine.authState)
    }

    @Test
    fun `updateCalibration updates thresholds without clearing face auth state`() {
        val sig = FloatArray(16) { 0.5f }
        val profile = com.example.faceflow.security.FaceProfile("1", "Admin", sig, 100L)
        val engine = GestureEngine(
            faceAuthConfig = com.example.faceflow.security.FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            )
        )

        // Authorize over 3 frames
        val authFrame = FaceSignals(faceFound = true, isLookingAtScreen = true, signature = sig, timestampMs = 0L)
        assertNull(engine.process(authFrame.copy(timestampMs = 0L)))
        assertNull(engine.process(authFrame.copy(timestampMs = 100L)))
        assertNull(engine.process(authFrame.copy(timestampMs = 200L)))
        assertEquals(com.example.faceflow.security.FaceAuthState.AUTHORIZED, engine.authState)

        engine.updateCalibration(Calibration(browTriggerDelta = 0.30f, browReleaseDelta = 0.16f))
        assertEquals(com.example.faceflow.security.FaceAuthState.AUTHORIZED, engine.authState)
    }

    @Test
    fun `live logcat gesture values fire EYEBROW_RAISE HEAD_LEFT and HEAD_RIGHT when looking is true`() {
        val engine = GestureEngine(cooldownMs = 650L)
        warmUpNeutralBaseline(engine, startMs = 0L, yaw = 1.4f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f)

        val browFrame1 = FaceSignals(
            blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.829f),
            yaw = 1.4f,
            pitch = -2.8f,
            faceFound = true,
            isLookingAtScreen = true,
            gazeOffsetX = 0.02f,
            gazeOffsetY = 0.03f,
            timestampMs = 600L
        )
        assertNull(engine.process(browFrame1))
        assertEquals(
            GestureEvent(GestureType.EYEBROW_RAISE, 680L),
            engine.process(browFrame1.copy(timestampMs = 680L))
        )

        assertNull(engine.process(neutralBrow(780L, yaw = 1.4f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f)))

        assertNull(engine.process(pose(1400L, yaw = -18.0f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_LEFT, 1480L),
            engine.process(pose(1480L, yaw = -18.0f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f))
        )

        assertNull(engine.process(pose(1600L, yaw = 1.4f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f)))

        assertNull(engine.process(pose(2200L, yaw = 31.8f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f)))
        assertEquals(
            GestureEvent(GestureType.HEAD_RIGHT, 2280L),
            engine.process(pose(2280L, yaw = 31.8f, pitch = -2.8f, gazeX = 0.02f, gazeY = 0.03f))
        )
    }

    @Test
    fun `rotating eyes away with gazeDx 0_38 gazeDy 0_22 pauses after 850 ms and resumes on return`() {
        val engine = GestureEngine(cooldownMs = 650L)
        warmUpNeutralBaseline(engine, startMs = 0L, gazeX = 0.02f, gazeY = 0.03f)

        assertNull(engine.process(gaze(600L, looking = false, faceFound = true, gazeX = 0.38f, gazeY = 0.22f)))
        assertNull(engine.process(gaze(1200L, looking = false, faceFound = true, gazeX = 0.38f, gazeY = 0.22f)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_PAUSE, 1450L),
            engine.process(gaze(1450L, looking = false, faceFound = true, gazeX = 0.38f, gazeY = 0.22f))
        )

        assertNull(engine.process(gaze(1600L, looking = true, faceFound = true, gazeX = 0.02f, gazeY = 0.03f)))
        assertEquals(
            GestureEvent(GestureType.LOOK_AWAY_RESUME, 1850L),
            engine.process(gaze(1850L, looking = true, faceFound = true, gazeX = 0.02f, gazeY = 0.03f))
        )
    }

    @Test
    fun `sudden 22 degree yaw jerk is suppressed even when a hold matures`() {
        val blockedMessages = mutableListOf<String>()
        val engine = GestureEngine(
            detectors = listOf(HeadRightDetector()),
            cooldownMs = 650L,
            onBlocked = { blockedMessages += it }
        )
        warmUpNeutralBaseline(engine, startMs = 0L)

        // Start a valid hold, then jolt 25° in one frame. The hold would mature
        // on the jolt frame, but the velocity guard must suppress the swipe.
        assertNull(engine.process(pose(600L, yaw = 10f)))
        assertNull(engine.process(pose(660L, yaw = 35f)))
        assertNull(engine.process(pose(720L, yaw = 35f)))

        assertTrue(blockedMessages.any { it.contains("sudden jerk") })
    }

    @Test
    fun `logs blocked reason when faceAuth lookAway or cooldown suppresses a triggered threshold`() {
        val blockedMessages = mutableListOf<String>()
        val enrolled = FloatArray(16) { 0.5f }
        // Perpendicular to the enrolled vector so cosine similarity is below 0.80.
        val unknown = FloatArray(16) { 0f }.also { it[0] = 1f }
        val profile = com.example.faceflow.security.FaceProfile("1", "Owner", enrolled, 100L)

        val authBlockedEngine = GestureEngine(
            faceAuthConfig = com.example.faceflow.security.FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = listOf(profile)
            ),
            onBlocked = { blockedMessages += it }
        )
        assertNull(
            authBlockedEngine.process(
                FaceSignals(
                    blendshapes = mapOf(EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP to 0.829f),
                    faceFound = true,
                    isLookingAtScreen = true,
                    signature = unknown,
                    timestampMs = 0L
                )
            )
        )
        org.junit.Assert.assertTrue(
            blockedMessages.any {
                it.startsWith("GestureEngine blocked: faceAuthEnabled=true") &&
                    it.contains("authState=UNAUTHORIZED")
            }
        )

        blockedMessages.clear()
        val engine = GestureEngine(
            cooldownMs = 650L,
            onBlocked = { blockedMessages += it }
        )
        warmUpNeutralBaseline(engine, startMs = 0L)

        assertNull(engine.process(raisedBrow(600L, looking = false, faceFound = true)))
        org.junit.Assert.assertTrue(
            blockedMessages.any { it.startsWith("GestureEngine blocked: not looking at screen") }
        )

        blockedMessages.clear()
        assertNull(engine.process(neutralBrow(700L)))
        assertNull(engine.process(raisedBrow(800L)))
        assertEquals(GestureType.EYEBROW_RAISE, engine.process(raisedBrow(880L))?.gesture)
        assertNull(engine.process(neutralBrow(960L)))
        assertNull(engine.process(pose(1050L, yaw = 20f)))
        assertNull(engine.process(pose(1130L, yaw = 20f)))
        org.junit.Assert.assertTrue(
            blockedMessages.any { it.startsWith("GestureEngine blocked: cooldown active") }
        )
    }

    @Test
    fun `logs blocked reason when look away suppresses a met gesture threshold`() {
        val blockedMessages = mutableListOf<String>()
        val engine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector()),
            cooldownMs = 650L,
            onBlocked = { blockedMessages += it }
        )
        warmUpNeutralBaseline(engine)

        assertNull(engine.process(raisedBrow(600L, gazeX = 0.38f, gazeY = 0.22f, looking = false)))
        assertNull(engine.process(raisedBrow(1200L, gazeX = 0.38f, gazeY = 0.22f, looking = false)))
        assertEquals(
            GestureType.LOOK_AWAY_PAUSE,
            engine.process(raisedBrow(1450L, gazeX = 0.38f, gazeY = 0.22f, looking = false))?.gesture
        )
        org.junit.Assert.assertTrue(
            blockedMessages.any { it.startsWith("GestureEngine blocked: look-away LOOK_AWAY_PAUSE suppresses EYEBROW_RAISE") }
        )
    }
}
