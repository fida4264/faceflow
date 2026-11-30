package com.example.faceflow.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager

/**
 * Translates high-level [ActionType] commands into AccessibilityService gestures.
 */
class ActionExecutor(
    private val service: AccessibilityService
) {
    private val windowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val audioManager = service.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    fun execute(action: ActionType) {
        when (action) {
            ActionType.SCROLL_DOWN -> performVerticalSwipe(
                action = action,
                startYFraction = 0.75f,
                endYFraction = 0.25f
            )

            ActionType.SCROLL_UP -> performVerticalSwipe(
                action = action,
                startYFraction = 0.25f,
                endYFraction = 0.75f
            )

            ActionType.SWIPE_LEFT -> performHorizontalSwipe(
                action = action,
                startXFraction = 0.80f,
                endXFraction = 0.20f
            )

            ActionType.SWIPE_RIGHT -> performHorizontalSwipe(
                action = action,
                startXFraction = 0.20f,
                endXFraction = 0.80f
            )

            ActionType.TOGGLE_PLAY_PAUSE -> togglePlayPause()

            ActionType.BACK -> performGlobal(ActionType.BACK, AccessibilityService.GLOBAL_ACTION_BACK)

            ActionType.HOME -> performGlobal(ActionType.HOME, AccessibilityService.GLOBAL_ACTION_HOME)

            ActionType.RECENTS -> performGlobal(ActionType.RECENTS, AccessibilityService.GLOBAL_ACTION_RECENTS)

            ActionType.NONE -> Unit
        }
    }

    private fun performVerticalSwipe(
        action: ActionType,
        startYFraction: Float,
        endYFraction: Float
    ) {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch ${action.name}: invalid screen dimensions ($width x $height)")
            return
        }

        // Keep X strictly constant at 50% of screen width so Android never treats it as diagonal.
        val fixedX = width * CENTER_FRACTION
        dispatchSwipeStroke(
            action = action,
            startX = fixedX,
            startY = height * startYFraction,
            endX = fixedX,
            endY = height * endYFraction
        )
    }

    private fun performHorizontalSwipe(
        action: ActionType,
        startXFraction: Float,
        endXFraction: Float
    ) {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch ${action.name}: invalid screen dimensions ($width x $height)")
            return
        }

        // Keep Y strictly constant at 50% of screen height so Android never treats it as diagonal.
        val fixedY = height * CENTER_FRACTION
        dispatchSwipeStroke(
            action = action,
            startX = width * startXFraction,
            startY = fixedY,
            endX = width * endXFraction,
            endY = fixedY
        )
    }

    private fun togglePlayPause() {
        // Media keys handle YouTube/Spotify/Chrome cleanly; Reels-style players often
        // ignore them, so fall back to a centre tap only when playback state did not change.
        val wasPlaying = audioManager.isMusicActive
        dispatchMediaKeyToggle()

        mainHandler.postDelayed({
            val didToggle = audioManager.isMusicActive != wasPlaying
            if (didToggle) {
                Log.d(TAG, "Media key toggled playback")
            } else {
                Log.d(TAG, "Media key ignored; dispatching center tap fallback")
                performCenterTap()
            }
        }, MEDIA_TOGGLE_SETTLE_MS)
    }

    private fun dispatchMediaKeyToggle() {
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        Log.d(TAG, "Dispatched KEYCODE_MEDIA_PLAY_PAUSE")
    }

    private fun performCenterTap() {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch ${ActionType.TOGGLE_PLAY_PAUSE.name}: invalid screen dimensions ($width x $height)")
            return
        }

        val path = Path().apply {
            moveTo(width * CENTER_FRACTION, height * CENTER_FRACTION)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        dispatchStroke(ActionType.TOGGLE_PLAY_PAUSE, stroke)
    }

    private fun dispatchSwipeStroke(
        action: ActionType,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float
    ) {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SWIPE_DURATION_MS)
        dispatchStroke(action, stroke)
    }

    private fun dispatchStroke(
        action: ActionType,
        stroke: GestureDescription.StrokeDescription
    ) {
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        val dispatched = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Log.d(TAG, "Gesture completed: ${action.name}")
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    // Some apps (e.g. games or banking apps) or concurrent touches can cancel gestures.
                    Log.w(TAG, "Gesture cancelled: ${action.name}")
                }
            },
            null
        )

        if (!dispatched) {
            Log.w(TAG, "dispatchGesture returned false for ${action.name}")
        }
    }

    private fun performGlobal(action: ActionType, globalAction: Int) {
        val dispatched = service.performGlobalAction(globalAction)
        if (dispatched) {
            Log.d(TAG, "Global action completed: ${action.name}")
        } else {
            Log.w(TAG, "performGlobalAction returned false for ${action.name}")
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    companion object {
        private const val TAG = "FaceFlow"
        private const val CENTER_FRACTION = 0.50f
        private const val SWIPE_DURATION_MS = 250L
        private const val TAP_DURATION_MS = 100L
        private const val MEDIA_TOGGLE_SETTLE_MS = 200L
    }
}
