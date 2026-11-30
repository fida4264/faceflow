package com.example.faceflow.actions

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager

/**
 * Translates high-level [ActionType] commands into AccessibilityService gestures.
 */
class ActionExecutor(
    private val service: AccessibilityService
) {
    private val windowManager =
        service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    fun execute(action: ActionType) {
        when (action) {
            ActionType.SCROLL_DOWN -> performVerticalSwipe(startYFraction = 0.70f, endYFraction = 0.30f)
            ActionType.NONE -> Unit
        }
    }

    private fun performVerticalSwipe(startYFraction: Float, endYFraction: Float) {
        val (width, height) = getScreenSize()
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "Cannot dispatch gesture: invalid screen dimensions ($width x $height)")
            return
        }

        val centerX = width * 0.5f
        val startY = height * startYFraction
        val endY = height * endYFraction

        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SWIPE_DURATION_MS)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        val dispatched = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Log.d(TAG, "Gesture completed: SCROLL_DOWN")
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    // Some apps (e.g. games or banking apps) or concurrent touches can cancel gestures.
                    Log.w(TAG, "Gesture cancelled: SCROLL_DOWN")
                }
            },
            null
        )

        if (!dispatched) {
            Log.w(TAG, "dispatchGesture returned false for SCROLL_DOWN")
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
        private const val SWIPE_DURATION_MS = 250L
    }
}
