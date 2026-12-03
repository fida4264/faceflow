package com.example.faceflow.settings

import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureCalibrationResult
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.security.EnrolledFaceProfile
import com.example.faceflow.security.FaceAuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface SettingsStore {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getFloat(key: String, defaultValue: Float): Float
    fun getLong(key: String, defaultValue: Long): Long
    fun getString(key: String, defaultValue: String): String
    fun putBoolean(key: String, value: Boolean)
    fun putFloat(key: String, value: Float)
    fun putLong(key: String, value: Long)
    fun putString(key: String, value: String)
    fun clear()
}

class SettingsRepository(
    private val store: SettingsStore,
    faceAuthRepository: FaceAuthRepository? = null
) {

    private val lock = Any()
    private val mutableSettings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = mutableSettings.asStateFlow()

    // Face-auth data lives in its own preferences file, but exposing it here
    // keeps one settings entry point for screens that only need the repository.
    private val authRepository = faceAuthRepository ?: FaceAuthRepository(store)

    val currentSettings: AppSettings
        get() = mutableSettings.value

    val faceAuthEnabled: Boolean
        get() = authRepository.faceAuthEnabled

    val enrolledProfiles: List<EnrolledFaceProfile>
        get() = authRepository.enrolledProfiles

    val faceAuthConfig: StateFlow<com.example.faceflow.security.FaceAuthConfig>
        get() = authRepository.config

    fun setFaceAuthEnabled(enabled: Boolean) = authRepository.setFaceAuthEnabled(enabled)

    fun enrollFace(
        name: String,
        embedding: FloatArray,
        createdAt: Long = System.currentTimeMillis(),
        calibration: GestureCalibrationResult? = null
    ): EnrolledFaceProfile? = authRepository.enroll(name, embedding, createdAt, calibration)

    fun updateEnrolledFaceCalibration(
        id: String,
        calibration: GestureCalibrationResult
    ): Boolean = authRepository.updateProfileCalibration(id, calibration)

    fun renameEnrolledFace(id: String, newName: String): Boolean =
        authRepository.renameFace(id, newName)

    fun deleteEnrolledFace(id: String): Boolean = authRepository.deleteFace(id)

    fun setGestureEnabled(gesture: GestureType, enabled: Boolean) {
        update { settings ->
            val current = settings.gestureSettings[gesture] ?: return@update settings
            settings.copy(
                gestureSettings = settings.gestureSettings + (gesture to current.copy(enabled = enabled))
            )
        }
    }

    fun setGestureAction(gesture: GestureType, action: ActionType) {
        update { settings ->
            val current = settings.gestureSettings[gesture] ?: return@update settings
            settings.copy(
                gestureSettings = settings.gestureSettings + (gesture to current.copy(action = action))
            )
        }
    }

    fun setEyebrowThreshold(value: Float) {
        update { it.copy(eyebrowThreshold = value) }
    }

    fun setHeadYawThreshold(value: Float) {
        update { it.copy(headYawThreshold = value) }
    }

    fun setHeadPitchThreshold(value: Float) {
        update { it.copy(headPitchThreshold = value) }
    }

    fun setHoldDurationMs(value: Long) {
        update { it.copy(holdDurationMs = value) }
    }

    fun setCooldownMs(value: Long) {
        update { it.copy(cooldownMs = value) }
    }

    fun setLookAwayPauseEnabled(enabled: Boolean) {
        update { it.copy(lookAwayPauseEnabled = enabled) }
    }

    fun setLookAwayDelayMs(value: Long) {
        update { it.copy(lookAwayDelayMs = value) }
    }

    fun setAppFilterMode(mode: AppFilterMode) {
        update { it.copy(appFilterMode = mode) }
    }

    fun setAppEnabled(packageName: String, enabled: Boolean) {
        val normalized = packageName.trim()
        if (normalized.isEmpty()) return
        update { settings -> settings.copy(appRules = settings.appRules + (normalized to enabled)) }
    }

    fun applyCalibration(result: GestureCalibrationResult) {
        update { settings ->
            settings.copy(
                eyebrowThreshold = result.eyebrowThreshold,
                headYawThreshold = result.headYawThreshold,
                headPitchThreshold = result.headPitchThreshold,
                neutralYaw = result.neutralYaw,
                neutralPitch = result.neutralPitch,
                hasCalibratedNeutral = true,
                neutralGazeX = result.neutralGazeX,
                neutralGazeY = result.neutralGazeY,
                gazeThreshold = result.gazeThreshold,
                calibratedMaxGazeX = result.calibratedMaxGazeX,
                calibratedMaxGazeY = result.calibratedMaxGazeY
            )
        }
    }

    fun resetToDefaults() {
        synchronized(lock) {
            store.clear()
            mutableSettings.value = AppSettings()
        }
    }

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        synchronized(lock) {
            val updated = transform(mutableSettings.value).sanitized()
            persist(updated)
            mutableSettings.value = updated
            return updated
        }
    }

    private fun loadSettings(): AppSettings {
        val gestureSettings = AppSettings.CONFIGURABLE_GESTURES.associateWith { gesture ->
            val defaults = AppSettings.DEFAULT_GESTURE_SETTINGS[gesture] ?: GestureSetting()
            GestureSetting(
                enabled = store.getBoolean("$KEY_GESTURE${gesture.name}.enabled", defaults.enabled),
                action = ActionType.entries.firstOrNull {
                    it.name == store.getString("$KEY_GESTURE${gesture.name}.action", defaults.action.name)
                } ?: defaults.action
            )
        }

        val modeName = store.getString(KEY_APP_FILTER_MODE, AppFilterMode.ALL_EXCEPT_EXCLUDED.name)
        return AppSettings(
            gestureSettings = gestureSettings,
            eyebrowThreshold = store.getFloat(KEY_EYEBROW_THRESHOLD, AppSettings.DEFAULT_EYEBROW_THRESHOLD),
            headYawThreshold = store.getFloat(KEY_YAW_THRESHOLD, AppSettings.DEFAULT_YAW_THRESHOLD),
            headPitchThreshold = store.getFloat(KEY_PITCH_THRESHOLD, AppSettings.DEFAULT_PITCH_THRESHOLD),
            holdDurationMs = store.getLong(KEY_HOLD_DURATION_MS, AppSettings.DEFAULT_HOLD_DURATION_MS),
            cooldownMs = store.getLong(KEY_COOLDOWN_MS, AppSettings.DEFAULT_COOLDOWN_MS),
            lookAwayPauseEnabled = store.getBoolean(KEY_LOOK_AWAY_ENABLED, true),
            lookAwayDelayMs = store.getLong(KEY_LOOK_AWAY_DELAY_MS, AppSettings.DEFAULT_LOOK_AWAY_DELAY_MS),
            appFilterMode = AppFilterMode.entries.firstOrNull { it.name == modeName }
                ?: AppFilterMode.ALL_EXCEPT_EXCLUDED,
            appRules = decodeAppRules(
                store.getString(KEY_APP_RULES, encodeAppRules(AppSettings.DEFAULT_APP_RULES))
            ),
            neutralYaw = store.getFloat(KEY_NEUTRAL_YAW, 0f),
            neutralPitch = store.getFloat(KEY_NEUTRAL_PITCH, 0f),
            hasCalibratedNeutral = store.getBoolean(KEY_HAS_CALIBRATED_NEUTRAL, false),
            neutralGazeX = store.getFloat(KEY_NEUTRAL_GAZE_X, 0f),
            neutralGazeY = store.getFloat(KEY_NEUTRAL_GAZE_Y, 0f),
            gazeThreshold = store.getFloat(KEY_GAZE_THRESHOLD, Calibration.DEFAULT_MAX_GAZE_Y),
            calibratedMaxGazeX = store.getFloat(
                KEY_CALIBRATED_MAX_GAZE_X,
                Calibration.DEFAULT_MAX_GAZE_X
            ),
            calibratedMaxGazeY = store.getFloat(
                KEY_CALIBRATED_MAX_GAZE_Y,
                Calibration.DEFAULT_MAX_GAZE_Y
            )
        ).sanitized()
    }

    private fun persist(settings: AppSettings) {
        for (gesture in AppSettings.CONFIGURABLE_GESTURES) {
            val gestureSetting = settings.gestureSettings[gesture] ?: continue
            store.putBoolean("$KEY_GESTURE${gesture.name}.enabled", gestureSetting.enabled)
            store.putString("$KEY_GESTURE${gesture.name}.action", gestureSetting.action.name)
        }
        store.putFloat(KEY_EYEBROW_THRESHOLD, settings.eyebrowThreshold)
        store.putFloat(KEY_YAW_THRESHOLD, settings.headYawThreshold)
        store.putFloat(KEY_PITCH_THRESHOLD, settings.headPitchThreshold)
        store.putLong(KEY_HOLD_DURATION_MS, settings.holdDurationMs)
        store.putLong(KEY_COOLDOWN_MS, settings.cooldownMs)
        store.putBoolean(KEY_LOOK_AWAY_ENABLED, settings.lookAwayPauseEnabled)
        store.putLong(KEY_LOOK_AWAY_DELAY_MS, settings.lookAwayDelayMs)
        store.putString(KEY_APP_FILTER_MODE, settings.appFilterMode.name)
        store.putString(KEY_APP_RULES, encodeAppRules(settings.appRules))
        store.putFloat(KEY_NEUTRAL_YAW, settings.neutralYaw)
        store.putFloat(KEY_NEUTRAL_PITCH, settings.neutralPitch)
        store.putBoolean(KEY_HAS_CALIBRATED_NEUTRAL, settings.hasCalibratedNeutral)
        store.putFloat(KEY_NEUTRAL_GAZE_X, settings.neutralGazeX)
        store.putFloat(KEY_NEUTRAL_GAZE_Y, settings.neutralGazeY)
        store.putFloat(KEY_GAZE_THRESHOLD, settings.gazeThreshold)
        store.putFloat(KEY_CALIBRATED_MAX_GAZE_X, settings.calibratedMaxGazeX)
        store.putFloat(KEY_CALIBRATED_MAX_GAZE_Y, settings.calibratedMaxGazeY)
    }

    private fun AppSettings.sanitized(): AppSettings = copy(
        gestureSettings = AppSettings.CONFIGURABLE_GESTURES.associateWith { gesture ->
            gestureSettings[gesture] ?: AppSettings.DEFAULT_GESTURE_SETTINGS[gesture] ?: GestureSetting()
        },
        eyebrowThreshold = eyebrowThreshold.finiteOrDefault(AppSettings.DEFAULT_EYEBROW_THRESHOLD)
            .coerceIn(AppSettings.MIN_EYEBROW_THRESHOLD, AppSettings.MAX_EYEBROW_THRESHOLD),
        headYawThreshold = headYawThreshold.finiteOrDefault(AppSettings.DEFAULT_YAW_THRESHOLD)
            .coerceIn(AppSettings.MIN_ANGLE_THRESHOLD, AppSettings.MAX_ANGLE_THRESHOLD),
        headPitchThreshold = headPitchThreshold.finiteOrDefault(AppSettings.DEFAULT_PITCH_THRESHOLD)
            .coerceIn(AppSettings.MIN_ANGLE_THRESHOLD, AppSettings.MAX_ANGLE_THRESHOLD),
        holdDurationMs = holdDurationMs.coerceIn(
            AppSettings.MIN_HOLD_DURATION_MS,
            AppSettings.MAX_HOLD_DURATION_MS
        ),
        cooldownMs = cooldownMs.coerceIn(AppSettings.MIN_COOLDOWN_MS, AppSettings.MAX_COOLDOWN_MS),
        lookAwayDelayMs = lookAwayDelayMs.coerceIn(
            AppSettings.MIN_LOOK_AWAY_DELAY_MS,
            AppSettings.MAX_LOOK_AWAY_DELAY_MS
        ),
        appRules = appRules.filterKeys { it.isNotBlank() },
        neutralYaw = neutralYaw.finiteOrDefault(0f).coerceIn(-45f, 45f),
        neutralPitch = neutralPitch.finiteOrDefault(0f).coerceIn(-45f, 45f),
        neutralGazeX = Calibration.sanitizeNeutralGaze(neutralGazeX),
        neutralGazeY = Calibration.sanitizeNeutralGaze(neutralGazeY),
        gazeThreshold = Calibration.sanitizeGazeThreshold(gazeThreshold),
        calibratedMaxGazeX = Calibration.sanitizeMaxGazeX(calibratedMaxGazeX),
        calibratedMaxGazeY = Calibration.sanitizeMaxGazeY(calibratedMaxGazeY)
    )

    private fun Float.finiteOrDefault(default: Float): Float =
        if (isFinite()) this else default

    private fun encodeAppRules(rules: Map<String, Boolean>): String =
        rules.toSortedMap().entries.joinToString(",") { (packageName, enabled) ->
            "$packageName:$enabled"
        }

    private fun decodeAppRules(encoded: String): Map<String, Boolean> {
        if (encoded.isBlank()) return AppSettings.DEFAULT_APP_RULES
        val rules = encoded.split(',')
            .mapNotNull { entry ->
                val separator = entry.indexOf(':')
                if (separator <= 0) return@mapNotNull null
                val packageName = entry.substring(0, separator).trim()
                val enabled = entry.substring(separator + 1).trim().toBooleanStrictOrNull()
                if (packageName.isEmpty() || enabled == null) null else packageName to enabled
            }
            .toMap()
        return rules.ifEmpty { AppSettings.DEFAULT_APP_RULES }
    }

    companion object {
        private const val KEY_GESTURE = "gesture."
        private const val KEY_EYEBROW_THRESHOLD = "sensitivity.eyebrowThreshold"
        private const val KEY_YAW_THRESHOLD = "sensitivity.headYawThreshold"
        private const val KEY_PITCH_THRESHOLD = "sensitivity.headPitchThreshold"
        private const val KEY_HOLD_DURATION_MS = "sensitivity.holdDurationMs"
        private const val KEY_COOLDOWN_MS = "sensitivity.cooldownMs"
        private const val KEY_LOOK_AWAY_ENABLED = "lookAway.enabled"
        private const val KEY_LOOK_AWAY_DELAY_MS = "lookAway.delayMs"
        private const val KEY_APP_FILTER_MODE = "appFilter.mode"
        private const val KEY_APP_RULES = "appFilter.rules"
        private const val KEY_NEUTRAL_YAW = "calibration.neutralYaw"
        private const val KEY_NEUTRAL_PITCH = "calibration.neutralPitch"
        private const val KEY_HAS_CALIBRATED_NEUTRAL = "calibration.hasCalibratedNeutral"
        private const val KEY_NEUTRAL_GAZE_X = "calibration.neutralGazeX"
        private const val KEY_NEUTRAL_GAZE_Y = "calibration.neutralGazeY"
        private const val KEY_GAZE_THRESHOLD = "sensitivity.gazeThreshold"
        private const val KEY_CALIBRATED_MAX_GAZE_X = "calibration.maxGazeX"
        private const val KEY_CALIBRATED_MAX_GAZE_Y = "calibration.maxGazeY"
    }
}
