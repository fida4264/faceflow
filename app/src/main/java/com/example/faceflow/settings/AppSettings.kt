package com.example.faceflow.settings

import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType

enum class AppFilterMode {
    ALL_EXCEPT_EXCLUDED,
    ONLY_INCLUDED
}

data class GestureSetting(
    val enabled: Boolean = true,
    val action: ActionType = ActionType.NONE
)

data class AppSettings(
    val gestureSettings: Map<GestureType, GestureSetting> = DEFAULT_GESTURE_SETTINGS,
    val eyebrowThreshold: Float = DEFAULT_EYEBROW_THRESHOLD,
    val headYawThreshold: Float = DEFAULT_YAW_THRESHOLD,
    val headPitchThreshold: Float = DEFAULT_PITCH_THRESHOLD,
    val holdDurationMs: Long = DEFAULT_HOLD_DURATION_MS,
    val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    val lookAwayPauseEnabled: Boolean = true,
    val lookAwayDelayMs: Long = DEFAULT_LOOK_AWAY_DELAY_MS,
    val appFilterMode: AppFilterMode = AppFilterMode.ALL_EXCEPT_EXCLUDED,
    val appRules: Map<String, Boolean> = DEFAULT_APP_RULES,
    val neutralYaw: Float = 0f,
    val neutralPitch: Float = 0f,
    val hasCalibratedNeutral: Boolean = false,
    val neutralGazeX: Float = 0f,
    val neutralGazeY: Float = 0f,
    val gazeThreshold: Float = Calibration.DEFAULT_MAX_GAZE_Y,
    val calibratedMaxGazeX: Float = Calibration.DEFAULT_MAX_GAZE_X,
    val calibratedMaxGazeY: Float = Calibration.DEFAULT_MAX_GAZE_Y
) {
    val enabledGestureTypes: Set<GestureType>
        get() = gestureSettings.filterValues { it.enabled }.keys

    fun isAppEnabled(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) {
            return appFilterMode == AppFilterMode.ALL_EXCEPT_EXCLUDED
        }
        return when (appFilterMode) {
            AppFilterMode.ALL_EXCEPT_EXCLUDED -> appRules[packageName] != false
            AppFilterMode.ONLY_INCLUDED -> appRules[packageName] == true
        }
    }

    fun toCalibration(): Calibration = Calibration(
        browTriggerDelta = eyebrowThreshold,
        browReleaseDelta = (eyebrowThreshold * RELEASE_RATIO).coerceAtMost(eyebrowThreshold),
        yawTriggerDelta = headYawThreshold,
        yawReturnDelta = (headYawThreshold * RELEASE_RATIO).coerceAtMost(headYawThreshold),
        pitchTriggerDelta = headPitchThreshold,
        pitchReleaseDelta = (headPitchThreshold * RELEASE_RATIO).coerceAtMost(headPitchThreshold),
        holdDurationMs = holdDurationMs,
        lookAwayPauseMs = lookAwayDelayMs,
        yawBaseline = neutralYaw,
        pitchBaseline = neutralPitch,
        hasCalibratedNeutral = hasCalibratedNeutral,
        neutralGazeX = neutralGazeX,
        neutralGazeY = neutralGazeY,
        gazeTriggerDelta = gazeThreshold,
        calibratedMaxGazeX = calibratedMaxGazeX,
        calibratedMaxGazeY = calibratedMaxGazeY
    )

    companion object {
        const val DEFAULT_EYEBROW_THRESHOLD = Calibration.DEFAULT_BROW_TRIGGER
        const val DEFAULT_YAW_THRESHOLD = Calibration.DEFAULT_HEAD_TRIGGER
        const val DEFAULT_PITCH_THRESHOLD = Calibration.DEFAULT_HEAD_TRIGGER
        const val DEFAULT_HOLD_DURATION_MS = Calibration.DEFAULT_HOLD_DURATION_MS
        const val DEFAULT_COOLDOWN_MS = 550L
        const val DEFAULT_LOOK_AWAY_DELAY_MS = Calibration.DEFAULT_LOOK_AWAY_PAUSE_MS
        const val MIN_EYEBROW_THRESHOLD = 0.05f
        const val MAX_EYEBROW_THRESHOLD = 0.95f
        const val MIN_ANGLE_THRESHOLD = 3f
        const val MAX_ANGLE_THRESHOLD = 45f
        const val MIN_HOLD_DURATION_MS = 0L
        const val MAX_HOLD_DURATION_MS = 1000L
        const val MIN_COOLDOWN_MS = 550L
        const val MAX_COOLDOWN_MS = 5000L
        const val MIN_LOOK_AWAY_DELAY_MS = 300L
        const val MAX_LOOK_AWAY_DELAY_MS = 5000L
        private const val RELEASE_RATIO = 0.55f

        val CONFIGURABLE_GESTURES = listOf(
            GestureType.EYEBROW_RAISE,
            GestureType.HEAD_LEFT,
            GestureType.HEAD_RIGHT,
            GestureType.DOUBLE_BLINK
        )

        val DEFAULT_GESTURE_SETTINGS = mapOf(
            GestureType.EYEBROW_RAISE to GestureSetting(true, ActionType.SCROLL_DOWN),
            GestureType.HEAD_LEFT to GestureSetting(true, ActionType.SWIPE_LEFT),
            GestureType.HEAD_RIGHT to GestureSetting(true, ActionType.SWIPE_RIGHT),
            GestureType.DOUBLE_BLINK to GestureSetting(true, ActionType.LIKE_REEL)
        )

        val SUGGESTED_APPS = linkedMapOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "com.android.chrome" to "Chrome",
            "com.zhiliaoapp.musically" to "TikTok"
        )

        val DEFAULT_APP_RULES: Map<String, Boolean> = SUGGESTED_APPS.keys.associateWith { true }
    }
}
