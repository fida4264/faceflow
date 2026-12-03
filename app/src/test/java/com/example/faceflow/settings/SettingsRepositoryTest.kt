package com.example.faceflow.settings

import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.GestureCalibrationResult
import com.example.faceflow.gestures.GestureType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    private class FakeSettingsStore : SettingsStore {
        val values = mutableMapOf<String, Any>()

        @Suppress("UNCHECKED_CAST")
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] as? Boolean ?: defaultValue

        @Suppress("UNCHECKED_CAST")
        override fun getFloat(key: String, defaultValue: Float): Float =
            values[key] as? Float ?: defaultValue

        @Suppress("UNCHECKED_CAST")
        override fun getLong(key: String, defaultValue: Long): Long =
            values[key] as? Long ?: defaultValue

        override fun getString(key: String, defaultValue: String): String =
            values[key] as? String ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
        }

        override fun putFloat(key: String, value: Float) {
            values[key] = value
        }

        override fun putLong(key: String, value: Long) {
            values[key] = value
        }

        override fun putString(key: String, value: String) {
            values[key] = value
        }

        override fun clear() {
            values.clear()
        }
    }

    private fun calibrationResult(
        eyebrowThreshold: Float = 0.7f,
        headYawThreshold: Float = 18f,
        headPitchThreshold: Float = 22f
    ) = GestureCalibrationResult(
        neutralYaw = 2f,
        neutralPitch = -4f,
        neutralEyebrow = 0.1f,
        eyebrowThreshold = eyebrowThreshold,
        headYawThreshold = headYawThreshold,
        headPitchThreshold = headPitchThreshold,
        peakEyebrowDelta = 1f,
        peakLeftYawDelta = 25f,
        peakRightYawDelta = 28f,
        peakPitchDelta = 34f
    )

    @Test
    fun `starts with phase 2 defaults`() {
        val repository = SettingsRepository(FakeSettingsStore())
        val settings = repository.currentSettings

        assertEquals(AppSettings.DEFAULT_EYEBROW_THRESHOLD, settings.eyebrowThreshold, 0.001f)
        assertEquals(AppSettings.DEFAULT_YAW_THRESHOLD, settings.headYawThreshold, 0.001f)
        assertEquals(AppSettings.DEFAULT_PITCH_THRESHOLD, settings.headPitchThreshold, 0.001f)
        assertEquals(AppSettings.DEFAULT_HOLD_DURATION_MS, settings.holdDurationMs)
        assertEquals(AppSettings.DEFAULT_COOLDOWN_MS, settings.cooldownMs)
        assertEquals(AppSettings.DEFAULT_LOOK_AWAY_DELAY_MS, settings.lookAwayDelayMs)
        assertTrue(settings.lookAwayPauseEnabled)
        assertTrue(settings.isAppEnabled("com.instagram.android"))
        assertTrue(settings.isAppEnabled(null))
    }

    @Test
    fun `persists gesture mappings thresholds look away and app rules`() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)

        repository.setGestureEnabled(GestureType.EYEBROW_RAISE, false)
        repository.setGestureAction(GestureType.EYEBROW_RAISE, ActionType.TOGGLE_PLAY_PAUSE)
        repository.setGestureAction(GestureType.HEAD_LEFT, ActionType.BACK)
        repository.setEyebrowThreshold(0.7f)
        repository.setHeadYawThreshold(20f)
        repository.setHeadPitchThreshold(24f)
        repository.setHoldDurationMs(150L)
        repository.setCooldownMs(900L)
        repository.setLookAwayPauseEnabled(false)
        repository.setLookAwayDelayMs(2000L)
        repository.setAppFilterMode(AppFilterMode.ONLY_INCLUDED)
        repository.setAppEnabled("com.instagram.android", true)
        repository.setAppEnabled("com.example.blocked", false)

        val reloaded = SettingsRepository(store).currentSettings

        assertFalse(reloaded.gestureSettings[GestureType.EYEBROW_RAISE]!!.enabled)
        assertEquals(
            ActionType.TOGGLE_PLAY_PAUSE,
            reloaded.gestureSettings[GestureType.EYEBROW_RAISE]!!.action
        )
        assertEquals(ActionType.BACK, reloaded.gestureSettings[GestureType.HEAD_LEFT]!!.action)
        assertEquals(0.7f, reloaded.eyebrowThreshold, 0.001f)
        assertEquals(20f, reloaded.headYawThreshold, 0.001f)
        assertEquals(24f, reloaded.headPitchThreshold, 0.001f)
        assertEquals(150L, reloaded.holdDurationMs)
        assertEquals(900L, reloaded.cooldownMs)
        assertFalse(reloaded.lookAwayPauseEnabled)
        assertEquals(2000L, reloaded.lookAwayDelayMs)
        assertEquals(AppFilterMode.ONLY_INCLUDED, reloaded.appFilterMode)
        assertTrue(reloaded.isAppEnabled("com.instagram.android"))
        assertFalse(reloaded.isAppEnabled("com.example.blocked"))
        assertFalse(reloaded.isAppEnabled("com.example.unknown"))
    }

    @Test
    fun `app filter mode changes how unknown packages are treated`() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)

        repository.setAppEnabled("com.example.blocked", false)
        assertTrue(repository.currentSettings.isAppEnabled("com.example.unknown"))
        assertFalse(repository.currentSettings.isAppEnabled("com.example.blocked"))

        repository.setAppFilterMode(AppFilterMode.ONLY_INCLUDED)
        assertFalse(repository.currentSettings.isAppEnabled("com.example.unknown"))
        assertTrue(repository.currentSettings.isAppEnabled("com.instagram.android"))
    }

    @Test
    fun `applies calibration thresholds and derives release thresholds`() {
        val repository = SettingsRepository(FakeSettingsStore())

        repository.applyCalibration(calibrationResult())

        val settings = repository.currentSettings
        val calibration = settings.toCalibration()
        assertEquals(0.7f, settings.eyebrowThreshold, 0.001f)
        assertEquals(18f, settings.headYawThreshold, 0.001f)
        assertEquals(22f, settings.headPitchThreshold, 0.001f)
        assertEquals(0.385f, calibration.browReleaseDelta, 0.001f)
        assertEquals(9.9f, calibration.yawReturnDelta, 0.001f)
        assertEquals(12.1f, calibration.pitchReleaseDelta, 0.001f)
        assertEquals(2f, calibration.yawBaseline, 0.001f)
        assertEquals(-4f, calibration.pitchBaseline, 0.001f)
        assertTrue(calibration.hasCalibratedNeutral)
    }

    @Test
    fun `persists calibrated neutral pose and gaze offsets`() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)
        repository.applyCalibration(
            calibrationResult().copy(neutralGazeX = 0.05f, neutralGazeY = -0.04f)
        )

        val reloaded = SettingsRepository(store).currentSettings
        assertEquals(2f, reloaded.neutralYaw, 0.001f)
        assertEquals(-4f, reloaded.neutralPitch, 0.001f)
        assertTrue(reloaded.hasCalibratedNeutral)
        assertEquals(0.05f, reloaded.neutralGazeX, 0.001f)
        assertEquals(-0.04f, reloaded.neutralGazeY, 0.001f)
    }

    @Test
    fun `sanitizes legacy neutral gaze above 0_35 on load`() {
        val store = FakeSettingsStore()
        store.putFloat("calibration.neutralGazeX", 0.92f)
        store.putFloat("calibration.neutralGazeY", -0.38f)

        val reloaded = SettingsRepository(store).currentSettings

        assertEquals(0f, reloaded.neutralGazeX, 0.001f)
        assertEquals(0f, reloaded.neutralGazeY, 0.001f)
        assertEquals(0f, reloaded.toCalibration().neutralGazeX, 0.001f)
    }

    @Test
    fun `reset to defaults clears persisted values`() {
        val store = FakeSettingsStore()
        val repository = SettingsRepository(store)

        repository.setGestureEnabled(GestureType.HEAD_LEFT, false)
        repository.setEyebrowThreshold(0.8f)
        repository.resetToDefaults()

        assertTrue(store.values.isEmpty())
        assertTrue(repository.currentSettings.gestureSettings[GestureType.HEAD_LEFT]!!.enabled)
        assertEquals(
            AppSettings.DEFAULT_EYEBROW_THRESHOLD,
            repository.currentSettings.eyebrowThreshold,
            0.001f
        )
    }

    @Test
    fun `sanitizes invalid persisted values`() {
        val store = FakeSettingsStore()
        store.putFloat("sensitivity.eyebrowThreshold", Float.NaN)
        store.putFloat("sensitivity.headYawThreshold", -20f)
        store.putLong("sensitivity.cooldownMs", -1L)
        store.putString("gesture.EYEBROW_RAISE.action", "NOT_AN_ACTION")
        store.putString("appFilter.mode", "NOT_A_MODE")

        val settings = SettingsRepository(store).currentSettings

        assertEquals(AppSettings.DEFAULT_EYEBROW_THRESHOLD, settings.eyebrowThreshold, 0.001f)
        assertEquals(AppSettings.MIN_ANGLE_THRESHOLD, settings.headYawThreshold, 0.001f)
        assertEquals(AppSettings.MIN_COOLDOWN_MS, settings.cooldownMs)
        assertEquals(ActionType.SCROLL_DOWN, settings.gestureSettings[GestureType.EYEBROW_RAISE]!!.action)
        assertEquals(AppFilterMode.ALL_EXCEPT_EXCLUDED, settings.appFilterMode)
    }
}
