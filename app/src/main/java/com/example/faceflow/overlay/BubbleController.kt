package com.example.faceflow.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.hypot

enum class BubbleState {
    OFF,
    ACTIVE,
    PAUSED,
    NO_FACE,
    UNAUTHORIZED
}

/**
 * Manages the draggable floating control bubble using TYPE_ACCESSIBILITY_OVERLAY,
 * which works without requesting the "draw over other apps" permission.
 */
class BubbleController(
    private val context: Context,
    private val onTap: () -> Unit
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var bubbleView: FrameLayout? = null
    private var labelView: TextView? = null
    private var backgroundDrawable: GradientDrawable? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentState: BubbleState = BubbleState.PAUSED

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (bubbleView != null) return

        val sizePx = (BUBBLE_SIZE_DP * density).toInt()
        val (screenWidth, screenHeight) = getScreenSize()

        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_PAUSED)
            setStroke((2f * density).toInt(), Color.WHITE)
        }
        backgroundDrawable = drawable

        val label = TextView(context).apply {
            text = "PAUSED"
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        labelView = label

        val container = FrameLayout(context).apply {
            background = drawable
            elevation = 8f * density
            addView(
                label,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - sizePx - (16f * density).toInt()).coerceAtLeast(0)
            y = (screenHeight / 4).coerceAtLeast(0)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val (w, h) = getScreenSize()
                        params.x = (initialX + dx).toInt().coerceIn(0, (w - sizePx).coerceAtLeast(0))
                        params.y = (initialY + dy).toInt().coerceIn(0, (h - sizePx).coerceAtLeast(0))
                        updateLayoutSafely(container, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        onTap()
                    }
                    true
                }

                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            bubbleView = container
            layoutParams = params
            setState(currentState)
            Log.d(TAG, "Floating bubble added to window")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to add floating bubble", t)
        }
    }

    fun setState(state: BubbleState) {
        currentState = state
        val drawable = backgroundDrawable ?: return
        val label = labelView ?: return

        when (state) {
            BubbleState.ACTIVE -> {
                drawable.setColor(COLOR_ACTIVE)
                label.text = "ON"
            }

            BubbleState.PAUSED -> {
                drawable.setColor(COLOR_PAUSED)
                label.text = "PAUSE"
            }

            BubbleState.NO_FACE -> {
                drawable.setColor(COLOR_NO_FACE)
                label.text = "NO FACE"
            }

            BubbleState.OFF -> {
                drawable.setColor(COLOR_OFF)
                label.text = "OFF"
            }

            BubbleState.UNAUTHORIZED -> {
                drawable.setColor(COLOR_UNAUTHORIZED)
                label.text = "LOCK"
            }
        }
    }

    fun hide() {
        val view = bubbleView ?: return
        try {
            windowManager.removeView(view)
            Log.d(TAG, "Floating bubble removed")
        } catch (t: Throwable) {
            Log.w(TAG, "Error removing floating bubble", t)
        } finally {
            bubbleView = null
            labelView = null
            backgroundDrawable = null
            layoutParams = null
        }
    }

    private fun updateLayoutSafely(view: View, params: WindowManager.LayoutParams) {
        if (bubbleView == null) return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to update bubble layout", t)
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
        private const val BUBBLE_SIZE_DP = 58f
        private const val COLOR_ACTIVE = 0xE62E7D32.toInt()
        private const val COLOR_PAUSED = 0xCC37474F.toInt()
        private const val COLOR_NO_FACE = 0xE6EF6C00.toInt()
        private const val COLOR_UNAUTHORIZED = 0xE6FF8F00.toInt()
        private const val COLOR_OFF = 0xCC212121.toInt()
    }
}
