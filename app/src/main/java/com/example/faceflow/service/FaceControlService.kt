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
import androidx.lifecycle.lifecycleScope
import com.example.faceflow.AppContainer
import com.example.faceflow.actions.ActionExecutor
import com.example.faceflow.actions.ActionType
import com.example.faceflow.camera.CameraPipeline
import com.example.faceflow.gestures.GestureEngine
import com.example.faceflow.gestures.GestureEvent
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.overlay.BubbleController
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.security.FaceAuthConfig
import com.example.faceflow.security.FaceAuthRepository
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.settings.SettingsRepository
import com.example.faceflow.vision.FaceAnalyzer
import com.example.faceflow.vision.FaceSignals
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FaceServiceStatus(
    val isServiceConnected: Boolean = false,
    val isOverlayEnabled: Boolean = false,
    val bubbleState: BubbleState = BubbleState.OFF,
    val isPausedByApp: Boolean = false,
    val foregroundPackage: String? = null,
    val authState: FaceAuthState = FaceAuthState.DISABLED
)

/**
 * Heart of FaceFlow: hosts the floating bubble overlay, runs CameraX + MediaPipe
 * face tracking while active, and dispatches configured actions to foreground apps.
 */
class FaceControlService : AccessibilityService(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val mainHandler = Handler(Looper.getMainLooper())

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var faceAuthRepository: FaceAuthRepository
    private lateinit var actionExecutor: ActionExecutor
    private lateinit var gestureEngine: GestureEngine
    private lateinit var faceAnalyzer: FaceAnalyzer
    private lateinit var cameraPipeline: CameraPipeline
    private lateinit var bubbleController: BubbleController

    private var settingsJob: Job? = null
    private var authJob: Job? = null
    private var currentSettings = AppSettings()
    private var currentFaceAuthConfig = FaceAuthConfig()
    private var currentAuthState = FaceAuthState.DISABLED
    private var foregroundPackage: String? = null
    private var isActive = false
    private var isOverlayVisible = false
    private var isPausedByApp = false
    private var currentBubbleState = BubbleState.OFF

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

        settingsRepository = AppContainer.settingsRepository(applicationContext)
        faceAuthRepository = AppContainer.faceAuthRepository(applicationContext)
        currentSettings = settingsRepository.currentSettings
        currentFaceAuthConfig = faceAuthRepository.currentConfig
        actionExecutor = ActionExecutor(this)
        gestureEngine = GestureEngine(faceAuthConfig = currentFaceAuthConfig)
        applySettings(currentSettings)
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

        settingsJob?.cancel()
        settingsJob = lifecycleScope.launch {
            settingsRepository.settings.collect { settings -> applySettings(settings) }
        }

        authJob?.cancel()
        authJob = lifecycleScope.launch {
            faceAuthRepository.config.collect { config -> applyFaceAuth(config) }
        }

        // Keep the floating bubble hidden until the user explicitly turns FaceFlow ON in MainActivity.
        isActive = false
        isOverlayVisible = false
        currentBubbleState = BubbleState.OFF
        currentAuthState = gestureEngine.authState
        _status.value = FaceServiceStatus(
            isServiceConnected = true,
            isOverlayEnabled = false,
            bubbleState = BubbleState.OFF,
            isPausedByApp = isPausedByApp,
            foregroundPackage = foregroundPackage,
            authState = currentAuthState
        )
        Log.d(TAG, "FaceControlService connected; bubble stays hidden until turned ON")
    }

    private fun applySettings(settings: AppSettings) {
        currentSettings = settings
        gestureEngine.configure(
            newCalibration = settings.toCalibration(),
            newCooldownMs = settings.cooldownMs,
            enabledGestures = settings.enabledGestureTypes,
            newLookAwayEnabled = settings.lookAwayPauseEnabled,
            faceAuthConfig = currentFaceAuthConfig
        )
        updateForegroundRestriction()
        Log.d(
            TAG,
            "Settings applied: brow=${settings.eyebrowThreshold}, " +
                "yaw=${settings.headYawThreshold}, pitch=${settings.headPitchThreshold}, " +
                "hold=${settings.holdDurationMs}ms, cooldown=${settings.cooldownMs}ms"
        )
    }

    private fun applyFaceAuth(config: FaceAuthConfig) {
        currentFaceAuthConfig = config
        if (::gestureEngine.isInitialized) {
            gestureEngine.configure(
                newCalibration = currentSettings.toCalibration(),
                newCooldownMs = currentSettings.cooldownMs,
                enabledGestures = currentSettings.enabledGestureTypes,
                newLookAwayEnabled = currentSettings.lookAwayPauseEnabled,
                faceAuthConfig = config
            )
            syncAuthState()
        }
        Log.d(
            TAG,
            "Face auth configured: enabled=${config.enabled}, " +
                "profiles=${config.profiles.size}, threshold=${"%.2f".format(config.threshold)}"
        )
    }

    private fun syncAuthState() {
        if (!::gestureEngine.isInitialized) return
        val newState = gestureEngine.authState
        if (newState == currentAuthState) return
        currentAuthState = newState
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "Face auth state: $newState")
    }

    private fun turnOnOverlay() {
        if (!startTracking()) return
        isOverlayVisible = true
        bubbleController.show()
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "FaceFlow turned ON from app; bubble shown")
    }

    private fun turnOffOverlay() {
        pauseTracking()
        isOverlayVisible = false
        currentAuthState = FaceAuthState.DISABLED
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
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "Face tracking ACTIVE")
        return true
    }

    private fun pauseTracking() {
        if (isActive) {
            isActive = false
            _lastGesture.value = null
            _liveSignals.value = FaceSignals()
            cameraPipeline.stop()
            gestureEngine.reset()
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                lifecycleRegistry.currentState = Lifecycle.State.STARTED
            }
            Log.d(TAG, "Face tracking PAUSED")
        }
        publishStatus(effectiveBubbleState())
    }

    private fun effectiveBubbleState(): BubbleState = when {
        !isOverlayVisible -> BubbleState.OFF
        !isActive || isPausedByApp -> BubbleState.PAUSED
        currentAuthState == FaceAuthState.UNAUTHORIZED -> BubbleState.UNAUTHORIZED
        else -> BubbleState.ACTIVE
    }

    private fun publishStatus(requestedBubbleState: BubbleState = effectiveBubbleState()) {
        currentBubbleState = requestedBubbleState
        if (::bubbleController.isInitialized && isOverlayVisible) {
            bubbleController.setState(requestedBubbleState)
        }
        _status.value = FaceServiceStatus(
            isServiceConnected = instance != null,
            isOverlayEnabled = isOverlayVisible,
            bubbleState = requestedBubbleState,
            isPausedByApp = isPausedByApp,
            foregroundPackage = foregroundPackage,
            authState = currentAuthState
        )
    }

    private fun handleFaceSignals(signals: FaceSignals) {
        _liveSignals.value = signals
        if (!isActive || isPausedByApp) return

        val event = gestureEngine.process(signals)
        syncAuthState()
        if (event == null) return
        _lastGesture.value = event
        Log.d(TAG, "Gesture detected: ${event.gesture} at ${event.timestampMs} ms")

        val action = actionForGesture(event.gesture)
        when (event.gesture) {
            GestureType.LOOK_AWAY_PAUSE -> Log.d(TAG, "Look-away: PAUSE")
            GestureType.LOOK_AWAY_RESUME -> Log.d(TAG, "Look-away: RESUME")
            else -> Unit
        }
        if (action == ActionType.NONE) {
            Log.d(TAG, "No action mapped for ${event.gesture}")
            return
        }
        actionExecutor.execute(action)
    }

    private fun actionForGesture(gesture: GestureType): ActionType = when (gesture) {
        GestureType.LOOK_AWAY_PAUSE,
        GestureType.LOOK_AWAY_RESUME -> {
            if (currentSettings.lookAwayPauseEnabled) ActionType.TOGGLE_PLAY_PAUSE else ActionType.NONE
        }

        else -> currentSettings.gestureSettings[gesture]
            ?.takeIf { it.enabled }
            ?.action
            ?: ActionType.NONE
    }

    private fun setForegroundPackage(packageName: String) {
        if (packageName == foregroundPackage) return
        foregroundPackage = packageName
        Log.d(TAG, "Foreground app: $packageName")
        updateForegroundRestriction()
    }

    private fun updateForegroundRestriction() {
        val shouldPause = !currentSettings.isAppEnabled(foregroundPackage)
        if (shouldPause != isPausedByApp) {
            isPausedByApp = shouldPause
            if (::gestureEngine.isInitialized) {
                gestureEngine.reset()
            }
            if (shouldPause) {
                Log.d(TAG, "Gestures paused for foreground app: $foregroundPackage")
            } else {
                Log.d(TAG, "Gestures resumed for foreground app: $foregroundPackage")
            }
        }
        publishStatus(effectiveBubbleState())
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.d(TAG, "App task removed from Recent Apps; hiding bubble and stopping camera")
        runOnMainThread { turnOffOverlay() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        runOnMainThread { setForegroundPackage(packageName) }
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
        settingsJob?.cancel()
        authJob?.cancel()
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

        private val _liveSignals = MutableStateFlow(FaceSignals())
        val liveSignals: StateFlow<FaceSignals> = _liveSignals.asStateFlow()

        private val _lastGesture = MutableStateFlow<GestureEvent?>(null)
        val lastGesture: StateFlow<GestureEvent?> = _lastGesture.asStateFlow()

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
