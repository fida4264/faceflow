package com.example.faceflow.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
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
import com.example.faceflow.overlay.BubbleController
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.vision.FaceAnalyzer
import com.example.faceflow.vision.FaceSignals

/**
 * Heart of FaceFlow: hosts the floating bubble overlay, runs CameraX + MediaPipe
 * face tracking while active, and dispatches scroll gestures to any foreground app.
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

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        Log.d(TAG, "FaceControlService created")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
        // AccessibilityService is not a ComponentActivity/LifecycleService, so we drive
        // LifecycleRegistry manually so CameraX can bind to this service's lifecycle.
        lifecycleRegistry.currentState = Lifecycle.State.STARTED

        actionExecutor = ActionExecutor(this)
        gestureEngine = GestureEngine(
            detectors = listOf(EyebrowRaiseDetector()),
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

        bubbleController.show()
        bubbleController.setState(BubbleState.PAUSED)
        Log.d(TAG, "FaceControlService connected; bubble shown in PAUSED state")
    }

    private fun toggleTracking() {
        if (isActive) {
            pauseTracking()
        } else {
            startTracking()
        }
    }

    private fun startTracking() {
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
            return
        }

        isActive = true
        gestureEngine.reset()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        cameraPipeline.start()
        bubbleController.setState(BubbleState.ACTIVE)
        Log.d(TAG, "Face tracking ACTIVE")
    }

    private fun pauseTracking() {
        if (!isActive) return
        isActive = false
        cameraPipeline.stop()
        gestureEngine.reset()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }
        bubbleController.setState(BubbleState.PAUSED)
        Log.d(TAG, "Face tracking PAUSED")
    }

    private fun handleFaceSignals(signals: FaceSignals) {
        if (!isActive) return

        val event = gestureEngine.process(signals) ?: return
        Log.d(TAG, "Gesture detected: ${event.gesture} at ${event.timestampMs} ms")

        when (event.gesture) {
            GestureType.EYEBROW_RAISE -> actionExecutor.execute(ActionType.SCROLL_DOWN)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Phase 1 does not inspect accessibility window events.
    }

    override fun onInterrupt() {
        Log.w(TAG, "FaceControlService interrupted; pausing tracking")
        pauseTracking()
    }

    override fun onDestroy() {
        isServiceConnected = false
        isActive = false
        if (::bubbleController.isInitialized) {
            bubbleController.hide()
        }
        if (::cameraPipeline.isInitialized) {
            cameraPipeline.release()
        }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        Log.d(TAG, "FaceControlService destroyed")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FaceFlow"

        @Volatile
        var isServiceConnected: Boolean = false
            private set
    }
}
