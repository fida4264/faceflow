package com.example.faceflow.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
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

    fun execute(action: ActionType) {
        if (action == ActionType.NONE) return

        val swipe = ActionSwipePlans.forAction(action)
        if (swipe != null) {
            dispatchSwipe(swipe)
            return
        }

        // LIKE_REEL is the only gesture allowed to tap the screen. Every other
        // gesture stays a non-tapping swipe or a media key.
        val tap = ActionTapPlans.forAction(action)
        if (tap != null) {
            dispatchDoubleTap(tap)
            return
        }

        when (action) {
            ActionType.TOGGLE_PLAY_PAUSE -> dispatchMediaKeyToggle()
            else -> Log.d(TAG, "Blocked unsupported action: ${action.name}")
        }
    }

    private fun dispatchSwipe(plan: ActionSwipePlan) {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch ${plan.action.name}: invalid screen dimensions ($width x $height)")
            return
        }

        // Long, constant-axis drags stay well above touch slop, so Android treats
        // them as scroll/swipe gestures and never as a stationary click.
        val path = Path().apply {
            moveTo(plan.startX(width), plan.startY(height))
            lineTo(plan.endX(width), plan.endY(height))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, plan.durationMs)
        dispatchStroke(plan.action, stroke)
    }

    private fun dispatchDoubleTap(plan: ActionTapPlan) {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch ${plan.action.name}: invalid screen dimensions ($width x $height)")
            return
        }

        val x = plan.startX(width)
        val y = plan.startY(height)

        // Tap 1: 45 ms center tap, then after completion wait 95 ms and send Tap 2.
        val tap1Path = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.5f, y)
        }
        val tap1 = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(tap1Path, 0L, plan.strokeDurationMs))
            .build()

        val dispatched = service.dispatchGesture(
            tap1,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Log.d(TAG, "Gesture completed: ${plan.action.name} tap1")
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        dispatchTap2(plan, x, y)
                    }, plan.tap2DelayAfterTap1CompleteMs)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Log.w(TAG, "Gesture cancelled: ${plan.action.name} tap1")
                }
            },
            null
        )
        if (!dispatched) {
            Log.w(TAG, "dispatchGesture returned false for ${plan.action.name} tap1")
        }
    }

    private fun dispatchTap2(plan: ActionTapPlan, x: Float, y: Float) {
        val tap2Path = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.5f, y)
        }
        val tap2 = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(tap2Path, 0L, plan.strokeDurationMs))
            .build()
        val dispatched = service.dispatchGesture(
            tap2,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Log.d(TAG, "Gesture completed: ${plan.action.name} tap2")
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Log.w(TAG, "Gesture cancelled: ${plan.action.name} tap2")
                }
            },
            null
        )
        if (!dispatched) {
            Log.w(TAG, "dispatchGesture returned false for ${plan.action.name} tap2")
        }
    }

    private fun dispatchMediaKeyToggle() {
        // Media keys are ignored safely when no media session is active; they never
        // place a tap on screen that could open an app, link, file, or chat.
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        )
        Log.d(TAG, "Dispatched KEYCODE_MEDIA_PLAY_PAUSE")
    }

    private fun dispatchStroke(
        action: ActionType,
        stroke: GestureDescription.StrokeDescription
    ) {
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        dispatchGesture(action, gesture)
    }

    private fun dispatchGesture(action: ActionType, gesture: GestureDescription) {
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
    }
}
