package com.example.faceflow.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.min

enum class BubbleState {
    OFF,
    ACTIVE,
    PAUSED,
    NO_FACE,
    UNAUTHORIZED
}

/**
 * Tiny floating indicator hosted by the accessibility overlay window.
 *
 * The dot stays 28 dp at 22% opacity so it never flickers while gesture scores
 * fluctuate. A long press opens a compact quick-settings sheet; a drag docks it
 * to the nearest screen edge.
 */
class BubbleController(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLookAwayToggle: (Boolean) -> Unit = {},
    private val onOpenApp: () -> Unit = {}
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val mainHandler = Handler(Looper.getMainLooper())

    private var bubbleView: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentState: BubbleState = BubbleState.PAUSED
    private var lockScreenHidden = false

    private var longPressRunnable: Runnable? = null
    private var longPressTriggered = false

    private var quickSettingsView: FrameLayout? = null
    private var trackingRow: TextView? = null
    private var lookAwayRow: TextView? = null
    private var isTracking = false
    private var lookAwayEnabled = true

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (bubbleView != null) return

        val sizePx = dp(BUBBLE_SIZE_DP)
        val edgeMarginPx = dp(EDGE_MARGIN_DP)
        val (screenWidth, screenHeight) = getScreenSize()

        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_INDICATOR)
            setStroke(
                (1f * density).toInt().coerceAtLeast(1),
                Color.argb(120, 255, 255, 255)
            )
        }

        val container = FrameLayout(context).apply {
            background = dot
            elevation = 4f * density
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - sizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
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
                    longPressTriggered = false
                    bubbleView?.alpha = TOUCH_ALPHA
                    scheduleLongPress()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (longPressTriggered) return@setOnTouchListener true

                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                        cancelLongPress()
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
                    cancelLongPress()
                    if (isDragging && !longPressTriggered) {
                        dockToNearestEdge(params, screenWidth)
                        updateLayoutSafely(container, params)
                    } else if (!longPressTriggered) {
                        onTap()
                    }
                    bubbleView?.alpha = IDLE_ALPHA
                    longPressTriggered = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    cancelLongPress()
                    bubbleView?.alpha = IDLE_ALPHA
                    longPressTriggered = false
                    true
                }

                else -> false
            }
        }

        try {
            container.alpha = IDLE_ALPHA
            container.visibility = if (lockScreenHidden) View.GONE else View.VISIBLE
            windowManager.addView(container, params)
            bubbleView = container
            layoutParams = params
            Log.d(TAG, "Floating indicator added to window")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to add floating indicator", t)
        }
    }

    /**
     * Kept in sync with the service status. The dot itself stays visually
     * constant on purpose, but the state drives logs and quick settings.
     */
    fun setState(state: BubbleState) {
        if (currentState == state) return
        currentState = state
        Log.d(TAG, "Bubble state: $state")
    }

    /** Completely hide the overlay while the phone is locked. */
    fun setLockScreenHidden(hidden: Boolean) {
        lockScreenHidden = hidden
        if (hidden) hideQuickSettings()
        bubbleView?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun setQuickSettingsState(isTracking: Boolean, lookAwayEnabled: Boolean) {
        this.isTracking = isTracking
        this.lookAwayEnabled = lookAwayEnabled
        updateQuickSettingsLabels()
    }

    fun hide() {
        cancelLongPress()
        hideQuickSettings()
        val view = bubbleView ?: return
        try {
            windowManager.removeView(view)
            Log.d(TAG, "Floating indicator removed")
        } catch (t: Throwable) {
            Log.w(TAG, "Error removing floating indicator", t)
        } finally {
            bubbleView = null
            layoutParams = null
        }
    }

    private fun scheduleLongPress() {
        cancelLongPress()
        val runnable = Runnable {
            if (bubbleView == null) return@Runnable
            longPressTriggered = true
            bubbleView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            toggleQuickSettings()
        }
        longPressRunnable = runnable
        mainHandler.postDelayed(runnable, LONG_PRESS_MS)
    }

    private fun cancelLongPress() {
        longPressRunnable?.let { mainHandler.removeCallbacks(it) }
        longPressRunnable = null
    }

    private fun toggleQuickSettings() {
        if (quickSettingsView != null) {
            hideQuickSettings()
        } else {
            showQuickSettings()
        }
    }

    private fun showQuickSettings() {
        if (quickSettingsView != null) return

        val root = FrameLayout(context).apply {
            setBackgroundColor(SCRIM_COLOR)
            isClickable = true
            setOnClickListener { hideQuickSettings() }
        }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
            background = roundedRect(PANEL_COLOR, dp(20).toFloat())
            elevation = dp(8).toFloat()
            isClickable = true
        }

        panel.addView(
            TextView(context).apply {
                text = "FaceFlow"
                setTextColor(TEXT_COLOR)
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        panel.addView(
            TextView(context).apply {
                text = "Quick settings"
                setTextColor(MUTED_TEXT_COLOR)
                textSize = 12f
                setPadding(0, dp(2), 0, dp(4))
            }
        )

        trackingRow = actionRow {
            onTap()
        }.also { panel.addView(it) }

        lookAwayRow = actionRow {
            lookAwayEnabled = !lookAwayEnabled
            updateQuickSettingsLabels()
            onLookAwayToggle(lookAwayEnabled)
        }.also { panel.addView(it) }

        panel.addView(
            actionRow {
                hideQuickSettings()
                onOpenApp()
            }.apply { text = "Open FaceFlow app" }
        )
        panel.addView(
            actionRow {
                hideQuickSettings()
            }.apply {
                text = "Close"
                setTextColor(MUTED_TEXT_COLOR)
            }
        )

        val (screenWidth, _) = getScreenSize()
        val panelWidth = min(dp(300), (screenWidth - dp(48)).coerceAtLeast(dp(220)))
        root.addView(
            panel,
            FrameLayout.LayoutParams(
                panelWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            windowManager.addView(root, params)
            quickSettingsView = root
            updateQuickSettingsLabels()
            Log.d(TAG, "Quick settings opened")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to open quick settings", t)
            quickSettingsView = null
            trackingRow = null
            lookAwayRow = null
        }
    }

    private fun hideQuickSettings() {
        val view = quickSettingsView ?: return
        try {
            windowManager.removeView(view)
            Log.d(TAG, "Quick settings closed")
        } catch (t: Throwable) {
            Log.w(TAG, "Error closing quick settings", t)
        } finally {
            quickSettingsView = null
            trackingRow = null
            lookAwayRow = null
        }
    }

    private fun updateQuickSettingsLabels() {
        trackingRow?.text = if (isTracking) "Pause tracking" else "Resume tracking"
        lookAwayRow?.text = "Look-away auto-pause: ${if (lookAwayEnabled) "On" else "Off"}"
    }

    private fun actionRow(onClick: () -> Unit): TextView = TextView(context).apply {
        setTextColor(TEXT_COLOR)
        textSize = 15f
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedRect(ROW_COLOR, dp(14).toFloat())
        isClickable = true
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
        }
    }

    private fun roundedRect(color: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
        }

    /** Snap instantly (no animation) to the nearest left/right screen edge. */
    private fun dockToNearestEdge(params: WindowManager.LayoutParams, screenWidth: Int) {
        val edgeMarginPx = dp(EDGE_MARGIN_DP)
        val centerX = params.x + params.width / 2
        params.x = if (centerX < screenWidth / 2) {
            edgeMarginPx
        } else {
            (screenWidth - params.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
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

    private fun dp(value: Int): Int = (value * density).toInt()

    companion object {
        private const val TAG = "FaceFlow"
        private const val BUBBLE_SIZE_DP = 28
        private const val EDGE_MARGIN_DP = 6
        private const val LONG_PRESS_MS = 500L
        private const val COLOR_INDICATOR = 0xFFE2E8F0.toInt()
        private const val IDLE_ALPHA = 0.22f
        private const val TOUCH_ALPHA = 0.85f
        private const val SCRIM_COLOR = 0x66000000
        private const val PANEL_COLOR = 0xFF1E293B.toInt()
        private const val ROW_COLOR = 0xFF334155.toInt()
        private const val TEXT_COLOR = 0xFFF1F5F9.toInt()
        private const val MUTED_TEXT_COLOR = 0xFF94A3B8.toInt()
    }
}
