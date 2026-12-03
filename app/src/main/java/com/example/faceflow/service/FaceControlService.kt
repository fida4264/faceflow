package com.example.faceflow.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.app.KeyguardManager
import android.graphics.Bitmap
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
import com.example.faceflow.vision.FacePresenceTracker
import com.example.faceflow.vision.FaceSignals
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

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
    private lateinit var keyguardManager: KeyguardManager
    private var isScreenReceiverRegistered = false
    private var isLockScreenHidden = false

    // Screen/keyguard broadcasts let us drop the overlay and stop camera frames
    // before the lock screen appears, then bring the bubble back on unlock.
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> hideForLockScreen()
                Intent.ACTION_SCREEN_ON -> {
                    if (keyguardManager.isKeyguardLocked) {
                        hideForLockScreen()
                    } else {
                        restoreAfterUnlock()
                    }
                }

                Intent.ACTION_USER_PRESENT -> restoreAfterUnlock()
            }
        }
    }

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
    private val defaultHomePackage: String? by lazy {
        runCatching {
            packageManager.resolveActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY
            )?.activityInfo?.packageName
        }.getOrNull()
    }
    private var isActive = false
    private var isOverlayVisible = false
    private var isPausedByApp = false
    private var currentBubbleState = BubbleState.OFF
    private val facePresenceTracker = FacePresenceTracker()
    private var isFaceMissing = false
    @Volatile
    private var isScannerSessionActive = false
    // True only when normal tracking was running before a scanner took the
    // camera. The scanner reuses the same CameraX instance, so we restore this
    // exact state when it closes instead of opening a second camera.
    private var resumeTrackingAfterScanner = false
    private var activeProfileId: String? = null

    override fun onCreate() {
        super.onCreate()
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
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
        gestureEngine = GestureEngine(
            faceAuthConfig = currentFaceAuthConfig,
            onBlocked = { message -> Log.d(TAG, message) }
        )
        faceAnalyzer = FaceAnalyzer(this) { signals ->
            mainHandler.post { handleFaceSignals(signals) }
        }
        applySettings(currentSettings)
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
        bubbleController = BubbleController(
            context = this,
            onTap = { toggleTracking() },
            onLookAwayToggle = { enabled ->
                settingsRepository.setLookAwayPauseEnabled(enabled)
            },
            onOpenApp = { openFaceFlowApp() }
        )

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            screenFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenReceiverRegistered = true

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
        activeProfileId = null
        val calibration = settings.toCalibration()
        gestureEngine.configure(
            newCalibration = calibration,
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
                "gazeX=${calibration.calibratedMaxGazeX}, gazeY=${calibration.calibratedMaxGazeY}, " +
                "hold=${settings.holdDurationMs}ms, cooldown=${settings.cooldownMs}ms"
        )
    }

    private fun applyFaceAuth(config: FaceAuthConfig) {
        currentFaceAuthConfig = config
        activeProfileId = null
        if (::gestureEngine.isInitialized) {
            val calibration = currentSettings.toCalibration()
            gestureEngine.configure(
                newCalibration = calibration,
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
        // If the user turns the feature off mid-scan, the scanner must not bring
        // tracking back when it exits.
        resumeTrackingAfterScanner = false
        pauseTracking()
        isOverlayVisible = false
        isLockScreenHidden = false
        currentAuthState = FaceAuthState.DISABLED
        if (::bubbleController.isInitialized) {
            bubbleController.setState(BubbleState.OFF)
            bubbleController.hide()
        }
        publishStatus(BubbleState.OFF)
        Log.d(TAG, "FaceFlow turned OFF; camera stopped and bubble hidden")
    }

    private fun hideForLockScreen() {
        runOnMainThread {
            if (!isOverlayVisible) return@runOnMainThread
            if (!isLockScreenHidden) {
                isLockScreenHidden = true
                bubbleController.setLockScreenHidden(true)
            }
            // The camera use case is unbound but tracking intent (isActive) is
            // preserved, so a previously paused bubble stays paused on unlock.
            if (::cameraPipeline.isInitialized) {
                cameraPipeline.stop()
            }
            if (::gestureEngine.isInitialized) {
                gestureEngine.reset()
            }
            resetFacePresence()
            publishStatus(effectiveBubbleState())
            Log.d(TAG, "Lock screen: bubble hidden and camera frames paused")
        }
    }

    private fun restoreAfterUnlock() {
        runOnMainThread {
            if (keyguardManager.isKeyguardLocked) return@runOnMainThread
            if (!isLockScreenHidden) return@runOnMainThread
            isLockScreenHidden = false
            if (::bubbleController.isInitialized) {
                bubbleController.setLockScreenHidden(false)
            }
            if (isActive && !isPausedByApp && ::cameraPipeline.isInitialized) {
                cameraPipeline.start()
            }
            publishStatus(effectiveBubbleState())
            Log.d(TAG, "Device unlocked: bubble restored")
        }
    }

    private fun toggleTracking() {
        if (isActive) {
            pauseTracking()
        } else {
            startTracking()
        }
    }

    private fun openFaceFlowApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent == null) {
            Log.w(TAG, "Could not resolve FaceFlow launch intent")
            return
        }
        try {
            startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to open FaceFlow app", t)
        }
    }

    private fun startTracking(): Boolean {
        if (keyguardManager.isKeyguardLocked) {
            Log.w(TAG, "Cannot start tracking while the lock screen is up")
            return false
        }
        if (isScannerSessionActive) {
            Log.d(TAG, "Tracking stays paused while the enrollment scanner owns the camera")
            return false
        }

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
        resetFacePresence()
        gestureEngine.reset()
        currentAuthState = gestureEngine.authState
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        cameraPipeline.start()
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "Face tracking ACTIVE")
        return true
    }

    private fun pauseTracking() {
        resetFacePresence()
        if (isActive) {
            isActive = false
            _lastGesture.value = null
            _liveSignals.value = FaceSignals()
            if (!isScannerSessionActive) {
                cameraPipeline.stop()
                if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    lifecycleRegistry.currentState = Lifecycle.State.STARTED
                }
            }
            gestureEngine.reset()
            currentAuthState = gestureEngine.authState
            Log.d(TAG, "Face tracking PAUSED")
        }
        publishStatus(effectiveBubbleState())
    }

    private fun effectiveBubbleState(): BubbleState = when {
        !isOverlayVisible -> BubbleState.OFF
        !isActive || isPausedByApp -> BubbleState.PAUSED
        isFaceMissing -> BubbleState.NO_FACE
        currentAuthState == FaceAuthState.UNAUTHORIZED -> BubbleState.UNAUTHORIZED
        else -> BubbleState.ACTIVE
    }

    private fun publishStatus(requestedBubbleState: BubbleState = effectiveBubbleState()) {
        currentBubbleState = requestedBubbleState
        if (::bubbleController.isInitialized) {
            if (isOverlayVisible) {
                bubbleController.setState(requestedBubbleState)
            }
            bubbleController.setQuickSettingsState(
                isTracking = isActive && !isPausedByApp && !isLockScreenHidden,
                lookAwayEnabled = currentSettings.lookAwayPauseEnabled
            )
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
        if (isScannerSessionActive) return
        if (!isActive || isPausedByApp || isLockScreenHidden) {
            resetFacePresence()
            return
        }

        // Home launchers and FaceFlow itself must never receive swipes/keys, even
        // if the window-state event that would pause us arrives a frame late.
        if (isGestureBlockedForeground(foregroundPackage)) {
            isPausedByApp = true
            resetFacePresence()
            gestureEngine.reset()
            publishStatus(effectiveBubbleState())
            return
        }

        updateFacePresence(signals)

        val event = gestureEngine.process(signals)
        syncAuthState()
        syncMatchedProfileCalibration()
        if (event == null) {
            if (!isGestureSessionValid(signals)) {
                _lastGesture.value = null
            }
            return
        }
        val isLookAwayEvent = event.gesture == GestureType.LOOK_AWAY_PAUSE ||
            event.gesture == GestureType.LOOK_AWAY_RESUME
        val canDispatch = if (isLookAwayEvent) {
            !currentFaceAuthConfig.faceAuthEnabled ||
                gestureEngine.authState == FaceAuthState.AUTHORIZED
        } else {
            isGestureSessionValid(signals)
        }
        if (!canDispatch) {
            Log.d(TAG, "Auth/gaze changed before dispatch; dropping ${event.gesture}")
            return
        }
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

    /**
     * Final safety net before any gesture reaches an app. When face security is
     * off there is nothing to enforce; when it is on, only an AUTHORIZED face
     * looking at the screen may act.
     */
    private fun isGestureSessionValid(signals: FaceSignals): Boolean {
        if (!signals.isLookingAtScreen || !signals.faceFound) return false
        if (!currentFaceAuthConfig.faceAuthEnabled) return true
        return gestureEngine.authState == FaceAuthState.AUTHORIZED
    }

    private fun updateFacePresence(signals: FaceSignals) {
        val noFace = facePresenceTracker.update(
            faceFound = signals.faceFound,
            timestampMs = signals.timestampMs
        )
        if (noFace == isFaceMissing) return
        isFaceMissing = noFace
        publishStatus(effectiveBubbleState())
        if (noFace) {
            Log.d(TAG, "No face for 3 s; bubble state NO_FACE")
        } else {
            Log.d(TAG, "Face reacquired; bubble state ${effectiveBubbleState()}")
        }
    }

    private fun resetFacePresence() {
        facePresenceTracker.reset()
        isFaceMissing = false
    }

    private fun syncMatchedProfileCalibration() {
        if (!::gestureEngine.isInitialized) return
        val matched = gestureEngine.matchedFaceProfile
        if (matched == null) {
            if (activeProfileId != null) {
                activeProfileId = null
                val defaultCal = currentSettings.toCalibration()
                gestureEngine.updateCalibration(defaultCal)
            }
            return
        }
        if (matched.id == activeProfileId) return
        activeProfileId = matched.id
        val profileCal = matched.calibration ?: return
        val cal = currentSettings.toCalibration().copy(
            browTriggerDelta = profileCal.eyebrowThreshold,
            browReleaseDelta = (profileCal.eyebrowThreshold * 0.55f).coerceAtMost(profileCal.eyebrowThreshold),
            yawTriggerDelta = profileCal.headYawThreshold,
            yawReturnDelta = (profileCal.headYawThreshold * 0.55f).coerceAtMost(profileCal.headYawThreshold),
            pitchTriggerDelta = profileCal.headPitchThreshold,
            pitchReleaseDelta = (profileCal.headPitchThreshold * 0.55f).coerceAtMost(profileCal.headPitchThreshold),
            yawBaseline = profileCal.neutralYaw,
            pitchBaseline = profileCal.neutralPitch,
            hasCalibratedNeutral = true,
            neutralGazeX = profileCal.neutralGazeX,
            neutralGazeY = profileCal.neutralGazeY,
            gazeTriggerDelta = profileCal.gazeThreshold,
            calibratedMaxGazeX = profileCal.calibratedMaxGazeX,
            calibratedMaxGazeY = profileCal.calibratedMaxGazeY
        )
        gestureEngine.updateCalibration(cal)
        Log.d(
            TAG,
            "Applied personalized calibration for profile: ${matched.name}, " +
                "gazeX=${cal.calibratedMaxGazeX}, gazeY=${cal.calibratedMaxGazeY}"
        )
    }

    private fun startScannerSessionInternal(): Boolean {
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCameraPermission) {
            Log.w(TAG, "Cannot start scanner session: CAMERA permission not granted")
            return false
        }
        if (isScannerSessionActive) return true

        // Remember tracking intent even while paused for the FaceFlow foreground app
        // so leaving SecurityScreen still resumes tracking when switching apps.
        resumeTrackingAfterScanner = isActive && !isLockScreenHidden
        isScannerSessionActive = true
        if (isActive) {
            pauseTracking()
        }

        if (::cameraPipeline.isInitialized) {
            cameraPipeline.onPreviewFrame = { bmp ->
                mainHandler.post {
                    if (isScannerSessionActive) {
                        _previewBitmap.value = bmp
                    }
                }
            }
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
            cameraPipeline.start()
        }
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "Biometric scanner session started (normal tracking paused)")
        return true
    }

    private fun endScannerSessionInternal(allowResume: Boolean = true) {
        // The scanner composable and the Security screen both close on completion.
        // Ignore the second call so it cannot stop the tracking we just restored.
        if (!isScannerSessionActive) return
        isScannerSessionActive = false
        if (::cameraPipeline.isInitialized) {
            cameraPipeline.onPreviewFrame = null
        }
        _previewBitmap.value = null
        _lastGesture.value = null
        if (::gestureEngine.isInitialized) {
            gestureEngine.reset()
        }

        val shouldResume = allowResume && resumeTrackingAfterScanner && !isLockScreenHidden
        resumeTrackingAfterScanner = false
        if (shouldResume) {
            startTracking()
        } else if (::cameraPipeline.isInitialized) {
            cameraPipeline.stop()
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                lifecycleRegistry.currentState = Lifecycle.State.STARTED
            }
        }
        publishStatus(effectiveBubbleState())
        Log.d(TAG, "Biometric scanner session ended (tracking resumed=$shouldResume)")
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
        val isProtected = isGestureBlockedForeground(foregroundPackage)
        val shouldPause = isProtected || !currentSettings.isAppEnabled(foregroundPackage)
        if (shouldPause != isPausedByApp) {
            isPausedByApp = shouldPause
            if (::gestureEngine.isInitialized) {
                gestureEngine.reset()
            }
            if (shouldPause) {
                val reason = if (isProtected) "protected home/self screen" else "app rule"
                Log.d(TAG, "Gestures paused for foreground app: $foregroundPackage ($reason)")
            } else {
                Log.d(TAG, "Gestures resumed for foreground app: $foregroundPackage")
            }
        }
        publishStatus(effectiveBubbleState())
    }

    /** FaceFlow and any Home launcher are always gesture-free zones. */
    private fun isGestureBlockedForeground(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (packageName == this.packageName || packageName == FACE_FLOW_PACKAGE) return true
        if (packageName == defaultHomePackage) return true

        val normalized = packageName.lowercase(Locale.ROOT)
        return normalized.contains("launcher") ||
            normalized.contains("home") ||
            normalized.contains("trebuchet")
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
        endScannerSessionInternal(allowResume = false)
        turnOffOverlay()
        instance = null
        _status.value = FaceServiceStatus()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        endScannerSessionInternal(allowResume = false)
        turnOffOverlay()
        if (isScreenReceiverRegistered) {
            unregisterReceiver(screenStateReceiver)
            isScreenReceiverRegistered = false
        }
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
        private const val FACE_FLOW_PACKAGE = "com.example.faceflow"

        @Volatile
        private var instance: FaceControlService? = null

        private val _status = MutableStateFlow(FaceServiceStatus())
        val status: StateFlow<FaceServiceStatus> = _status.asStateFlow()

        private val _liveSignals = MutableStateFlow(FaceSignals())
        val liveSignals: StateFlow<FaceSignals> = _liveSignals.asStateFlow()

        private val _lastGesture = MutableStateFlow<GestureEvent?>(null)
        val lastGesture: StateFlow<GestureEvent?> = _lastGesture.asStateFlow()

        private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
        val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

        val isServiceConnected: Boolean
            get() = _status.value.isServiceConnected

        fun startScannerSession(): Boolean {
            val service = instance ?: return false
            val started = AtomicBoolean(false)
            service.runOnMainThread { started.set(service.startScannerSessionInternal()) }
            return started.get()
        }

        fun endScannerSession() {
            val service = instance ?: return
            service.runOnMainThread { service.endScannerSessionInternal() }
        }

        fun turnOn(): Boolean {
            val service = instance ?: return false
            service.runOnMainThread { service.turnOnOverlay() }
            return true
        }

        fun turnOff() {
            val service = instance ?: return
            service.runOnMainThread { service.turnOffOverlay() }
        }

        fun recenter() {
            val service = instance ?: return
            service.runOnMainThread {
                if (service::gestureEngine.isInitialized) {
                    service.gestureEngine.recenterNeutralBaseline()
                }
            }
        }

        /** Apply freshly saved calibration immediately, without waiting for the settings Flow. */
        fun applyCalibration() {
            val service = instance ?: return
            service.runOnMainThread {
                if (!service::gestureEngine.isInitialized) return@runOnMainThread
                service.applySettings(service.settingsRepository.currentSettings)
                Log.d(TAG, "Saved calibration applied to GestureEngine")
            }
        }
    }
}
