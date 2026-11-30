package com.example.faceflow.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.faceflow.actions.ActionExecutor
import com.example.faceflow.actions.ActionType
import com.example.faceflow.camera.CameraPipeline
import com.example.faceflow.gestures.GestureEngine
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.gestures.detectors.HeadLeftDetector
import com.example.faceflow.gestures.detectors.HeadRightDetector
import com.example.faceflow.gestures.detectors.NodDownDetector
import com.example.faceflow.overlay.BubbleController
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.vision.FaceAnalyzer
import com.example.faceflow.vision.FaceSignals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FaceServiceStatus(
    val isServiceConnected: Boolean = false,
    val isOverlayEnabled: Boolean = false,
    val bubbleState: BubbleState = BubbleState.OFF
)

/**
 * Heart of FaceFlow: hosts the floating bubble overlay, runs CameraX + MediaPipe
 * face tracking while active, and dispatches scroll/swipe gestures to any foreground app.
 */
class FaceControlService : AccessibilityService(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val mainHandler = Handler(Looper.getMainLooper())

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private lateinit var actionExecutor: ActionExecutor
    private lateinit var gestureEngine: GestureEngine
    private lateinit var faceAnalyzer: FaceAnalyzer
    private lateinit var cameraPipeline: CameraPipeline
    private lateinit var bubbleController: BubbleController

    private var isActive = false
    private var isOverlayVisible = false

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        Log.d(TAG, "FaceControlService created")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // AccessibilityService is not a ComponentActivity/LifecycleService, so we drive
        // LifecycleRegistry manually so CameraX can bind to this service's lifecycle.
        lifecycleRegistry.currentState = Lifecycle.State.STARTED

        actionExecutor = ActionExecutor(this)
        gestureEngine = GestureEngine(
            detectors = listOf(
                EyebrowRaiseDetector(),
                HeadLeftDetector(),
                HeadRightDetector(),
                NodDownDetector()
            ),
            cooldownMs = GestureEngine.DEFAULT_COOLDOWN_MS
        )
        faceAnalyzer = FaceAnalyzer(this) { signals ->
            mainHandler.post { handleFaceSignals(signals) }
        }
        cameraPipeline = CameraPipeline(
            context = this,
            lifecycleOwner = this,
            faceAnalyzer = faceAnalyzer,
            onCameraError = { message ->
                mainHandler.post {
                    Log.e(TAG, "Camera error in FaceControlService: $message")
                    Toast.makeText(this, "Camera error: $message", Toast.LENGTH_LONG).show()
                    pauseTracking()
                }
            }
        )
        bubbleController = BubbleController(this) {
            toggleTracking()
        }

        // Keep the floating bubble hidden until the user explicitly turns FaceFlow ON in MainActivity.
        isActive = false
        isOverlayVisible = false
        _status.value = FaceServiceStatus(
            isServiceConnected = true,
            isOverlayEnabled = false,
            bubbleState = BubbleState.OFF
        )
        Log.d(TAG, "FaceControlService connected; bubble stays hidden until turned ON")
    }

    private fun turnOnOverlay() {
        if (!startTracking()) return
        isOverlayVisible = true
        bubbleController.show()
        bubbleController.setState(BubbleState.ACTIVE)
        publishStatus(BubbleState.ACTIVE)
        Log.d(TAG, "FaceFlow turned ON from app; bubble shown")
    }

    private fun turnOffOverlay() {
        pauseTracking()
        isOverlayVisible = false
        if (::bubbleController.isInitialized) {
            bubbleController.setState(BubbleState.OFF)
            bubbleController.hide()
        }
        publishStatus(BubbleState.OFF)
        Log.d(TAG, "FaceFlow turned OFF; camera stopped and bubble hidden")
    }

    private fun toggleTracking() {
        if (isActive) {
            pauseTracking()
        } else {
            startTracking()
        }
    }

    private fun startTracking(): Boolean {
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission) {
            Log.w(TAG, "Cannot start tracking: CAMERA permission not granted")
            Toast.makeText(
                this,
                "Grant Camera permission in FaceFlow first",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }

        isActive = true
        gestureEngine.reset()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        cameraPipeline.start()
        if (::bubbleController.isInitialized) {
            bubbleController.setState(BubbleState.ACTIVE)
        }
        publishStatus(BubbleState.ACTIVE)
        Log.d(TAG, "Face tracking ACTIVE")
        return true
    }

    private fun pauseTracking() {
        if (isActive) {
            isActive = false
            cameraPipeline.stop()
            gestureEngine.reset()
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                lifecycleRegistry.currentState = Lifecycle.State.STARTED
            }
            Log.d(TAG, "Face tracking PAUSED")
        }
        val state = if (isOverlayVisible) BubbleState.PAUSED else BubbleState.OFF
        if (::bubbleController.isInitialized && isOverlayVisible) {
            bubbleController.setState(BubbleState.PAUSED)
        }
        publishStatus(state)
    }

    private fun publishStatus(bubbleState: BubbleState) {
        _status.value = FaceServiceStatus(
            isServiceConnected = instance != null,
            isOverlayEnabled = isOverlayVisible,
            bubbleState = bubbleState
        )
    }

    private fun handleFaceSignals(signals: FaceSignals) {
        if (!isActive) return

        val event = gestureEngine.process(signals) ?: return
        Log.d(TAG, "Gesture detected: ${event.gesture} at ${event.timestampMs} ms")

        when (event.gesture) {
            GestureType.EYEBROW_RAISE -> actionExecutor.execute(ActionType.SCROLL_DOWN)
            GestureType.HEAD_LEFT -> actionExecutor.execute(ActionType.SWIPE_LEFT)
            GestureType.HEAD_RIGHT -> actionExecutor.execute(ActionType.SWIPE_RIGHT)
            GestureType.NOD_DOWN -> actionExecutor.execute(ActionType.SCROLL_UP)
            GestureType.LOOK_AWAY_PAUSE -> {
                Log.d(TAG, "Look-away: PAUSE")
                actionExecutor.execute(ActionType.TOGGLE_PLAY_PAUSE)
            }

            GestureType.LOOK_AWAY_RESUME -> {
                Log.d(TAG, "Look-away: RESUME")
                actionExecutor.execute(ActionType.TOGGLE_PLAY_PAUSE)
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.d(TAG, "App task removed from Recent Apps; hiding bubble and stopping camera")
        runOnMainThread { turnOffOverlay() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Phase 2 does not inspect accessibility window events.
    }

    override fun onInterrupt() {
        Log.w(TAG, "FaceControlService interrupted; pausing tracking")
        pauseTracking()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        turnOffOverlay()
        instance = null
        _status.value = FaceServiceStatus()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        turnOffOverlay()
        instance = null
        _status.value = FaceServiceStatus()
        if (::cameraPipeline.isInitialized) {
            cameraPipeline.release()
        }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        Log.d(TAG, "FaceControlService destroyed")
        super.onDestroy()
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val TAG = "FaceFlow"

        @Volatile
        private var instance: FaceControlService? = null

        private val _status = MutableStateFlow(FaceServiceStatus())
        val status: StateFlow<FaceServiceStatus> = _status.asStateFlow()

        val isServiceConnected: Boolean
            get() = _status.value.isServiceConnected

        fun turnOn(): Boolean {
            val service = instance ?: return false
            service.runOnMainThread { service.turnOnOverlay() }
            return true
        }

        fun turnOff() {
            val service = instance ?: return
            service.runOnMainThread { service.turnOffOverlay() }
        }
    }
}
