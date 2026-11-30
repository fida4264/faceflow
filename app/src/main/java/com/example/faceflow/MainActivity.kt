package com.example.faceflow

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.faceflow.security.FaceAuthRepository
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.security.FaceSignatureExtractor
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.ui.AppFilterScreen
import com.example.faceflow.ui.CalibrationScreen
import com.example.faceflow.ui.GestureSettingsScreen
import com.example.faceflow.ui.LivePreviewScreen
import com.example.faceflow.ui.theme.FaceFlowTheme
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FaceFlowTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    FaceFlowSetupScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
private fun FaceFlowSetupScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repository = remember { AppContainer.settingsRepository(context.applicationContext) }
    val faceAuthRepository = remember { AppContainer.faceAuthRepository(context.applicationContext) }
    val settings by repository.settings.collectAsState()
    val serviceStatus by FaceControlService.status.collectAsState()

    var hasCameraPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var isAccessibilityEnabled by remember { mutableStateOf(isFaceControlServiceEnabled(context)) }
    var selectedTab by remember { mutableStateOf(0) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Refresh permission and accessibility status every time the user returns to the app.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = hasCameraPermission(context)
                isAccessibilityEnabled = isFaceControlServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tabs = listOf("Setup", "Gestures", "Calibrate", "Live", "Apps", "Faces")

    Column(
        modifier = modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "FaceFlow",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> SetupScreen(
                    hasCameraPermission = hasCameraPermission,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    serviceStatus = serviceStatus,
                    onRequestCameraPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenAccessibilitySettings = {
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    },
                    onToggleOverlay = {
                        if (serviceStatus.isOverlayEnabled) {
                            FaceControlService.turnOff()
                        } else {
                            FaceControlService.turnOn()
                        }
                    }
                )

                1 -> GestureSettingsScreen(repository = repository, settings = settings)
                2 -> CalibrationScreen(repository = repository, serviceStatus = serviceStatus)
                3 -> LivePreviewScreen()
                4 -> AppFilterScreen(
                    repository = repository,
                    settings = settings,
                    serviceStatus = serviceStatus
                )

                5 -> FaceSecurityScreen(
                    repository = faceAuthRepository,
                    serviceStatus = serviceStatus
                )
            }
        }
    }
}

@Composable
private fun FaceSecurityScreen(
    repository: FaceAuthRepository,
    serviceStatus: FaceServiceStatus
) {
    val config by repository.config.collectAsState()
    var name by remember { mutableStateOf("") }
    var captureSession by remember { mutableStateOf(0L) }
    var isCapturing by remember { mutableStateOf(false) }
    var captureProgress by remember { mutableFloatStateOf(0f) }
    var captureMessage by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(captureSession) {
        if (captureSession == 0L) return@LaunchedEffect
        val subjectName = name.trim()
        if (subjectName.isEmpty()) return@LaunchedEffect
        if (!FaceControlService.turnOn()) {
            captureMessage = "Enable the FaceFlow Accessibility Service before enrolling a face."
            return@LaunchedEffect
        }

        isCapturing = true
        captureProgress = 0f
        captureMessage = "Look straight at the camera and keep still."
        val startedAtMs = SystemClock.elapsedRealtime()
        val startTimestampMs = FaceControlService.liveSignals.value.timestampMs
        val samples = mutableListOf<FloatArray>()
        var lastTimestampMs = Long.MIN_VALUE
        var finished = false

        // Stop after two seconds, but allow extra time for the camera to start.
        withTimeoutOrNull(ENROLLMENT_TIMEOUT_MS) {
            FaceControlService.liveSignals.takeWhile { !finished }.collect { signals ->
                if (signals.timestampMs <= startTimestampMs ||
                    signals.timestampMs == lastTimestampMs
                ) {
                    return@collect
                }

                val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
                val isCentered = signals.faceFound &&
                    abs(signals.yaw) <= ENROLLMENT_YAW_LIMIT_DEG &&
                    abs(signals.pitch) <= ENROLLMENT_PITCH_LIMIT_DEG &&
                    abs(signals.roll) <= ENROLLMENT_ROLL_LIMIT_DEG
                val signature = signals.signature
                if (isCentered && signature != null && FaceSignatureExtractor.isValid(signature)) {
                    lastTimestampMs = signals.timestampMs
                    samples += signature.copyOf()
                }

                captureProgress = (samples.size.toFloat() / ENROLLMENT_FRAME_COUNT).coerceIn(0f, 1f)
                captureMessage = "Captured ${samples.size} / $ENROLLMENT_FRAME_COUNT valid frames"
                if (samples.size >= ENROLLMENT_FRAME_COUNT ||
                    elapsedMs >= ENROLLMENT_DURATION_MS
                ) {
                    finished = true
                }
            }
        }

        isCapturing = false
        if (samples.size < ENROLLMENT_FRAME_COUNT) {
            captureMessage =
                "Only captured ${samples.size} / $ENROLLMENT_FRAME_COUNT valid frames. Look straight at the camera and try again."
            return@LaunchedEffect
        }

        val averaged = FaceSignatureExtractor.average(samples)
        if (averaged == null || repository.enroll(subjectName, averaged) == null) {
            captureMessage = "Could not save this face. Please try again."
        } else {
            captureMessage =
                "Enrolled $subjectName. Turn on the restriction switch below to require enrolled faces."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Face Security (Authorized Faces)",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Face geometry signatures are averaged and stored only on this device. No photos or camera frames are saved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Only respond to enrolled faces")
                    Switch(
                        checked = config.enabled,
                        enabled = config.profiles.isNotEmpty(),
                        onCheckedChange = { repository.setEnabled(it) }
                    )
                }
                Text(
                    text = if (config.profiles.isEmpty()) {
                        "Enroll at least one face before enabling this."
                    } else {
                        when (serviceStatus.authState) {
                            FaceAuthState.AUTHORIZED -> "Current camera view: authorized"
                            FaceAuthState.UNAUTHORIZED -> "Current camera view: unknown face (gestures blocked)"
                            FaceAuthState.DISABLED -> "Restriction is OFF"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Match threshold: %.2f".format(config.threshold))
                Slider(
                    value = config.threshold,
                    valueRange = FaceAuthRepository.MIN_THRESHOLD..FaceAuthRepository.MAX_THRESHOLD,
                    onValueChange = { repository.setThreshold(it) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Enroll New Face",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Enter a name, then look straight at the camera for 2 seconds. FaceFlow samples 15 valid frames and averages their geometry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Person name") },
                    singleLine = true,
                    enabled = !isCapturing,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { captureSession += 1L },
                    enabled = !isCapturing && name.isNotBlank() && serviceStatus.isServiceConnected,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isCapturing) "Capturing…" else "Start 2s capture")
                }
                if (isCapturing) {
                    LinearProgressIndicator(
                        progress = { captureProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!serviceStatus.isServiceConnected) {
                    Text(
                        text = "Enable the FaceFlow Accessibility Service on the Setup tab first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (captureMessage.isNotBlank()) {
                    Text(text = captureMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Text(
            text = "Enrolled faces (${config.profiles.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (config.profiles.isEmpty()) {
            Text(
                text = "No faces enrolled yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        for (profile in config.profiles.sortedBy { it.createdAt }) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = profile.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Saved at ${profile.createdAt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = { repository.deleteFace(profile.id) }) {
                            Text("Delete")
                        }
                    }
                    if (renamingId == profile.id) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            label = { Text("New name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (repository.renameFace(profile.id, renameText)) {
                                        renamingId = null
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save name")
                            }
                            OutlinedButton(
                                onClick = { renamingId = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel")
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                renamingId = profile.id
                                renameText = profile.name
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Rename")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupScreen(
    hasCameraPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    serviceStatus: FaceServiceStatus,
    onRequestCameraPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Control any app hands-free with face and head gestures.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Privacy & Permissions Disclosure",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "• Camera: Used to detect facial expressions and head movements in real time using the front camera. All frames stay on your device and are never saved or sent anywhere.\n" +
                        "• Accessibility Service: Used only to show the floating ON/PAUSE bubble and perform the actions you choose in other apps.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        SetupStepCard(
            title = "1. Front Camera Permission",
            statusText = if (hasCameraPermission) "Granted" else "Not granted",
            isReady = hasCameraPermission,
            buttonLabel = if (hasCameraPermission) "Camera Ready" else "Grant Camera Permission",
            buttonEnabled = !hasCameraPermission,
            onClick = onRequestCameraPermission
        )

        SetupStepCard(
            title = "2. Accessibility Service",
            statusText = if (isAccessibilityEnabled) "Enabled" else "Disabled",
            isReady = isAccessibilityEnabled,
            buttonLabel = "Open Accessibility Settings",
            buttonEnabled = true,
            onClick = onOpenAccessibilitySettings
        )

        val canControlOverlay =
            hasCameraPermission && isAccessibilityEnabled && serviceStatus.isServiceConnected
        val overlayStatusText = when {
            !hasCameraPermission || !isAccessibilityEnabled -> "Setup required"
            !serviceStatus.isServiceConnected -> "Connecting…"
            serviceStatus.isPausedByApp && serviceStatus.isOverlayEnabled -> "ON (Paused for app)"
            serviceStatus.isOverlayEnabled &&
                serviceStatus.authState == FaceAuthState.UNAUTHORIZED ->
                "ON (Locked: unknown face)"

            serviceStatus.isOverlayEnabled &&
                serviceStatus.bubbleState == BubbleState.ACTIVE -> "ON (Active)"

            serviceStatus.isOverlayEnabled -> "ON (Paused)"
            else -> "OFF (Hidden)"
        }
        val overlayButtonLabel = when {
            !canControlOverlay -> "Complete Steps 1 & 2 First"
            serviceStatus.isOverlayEnabled -> "Turn FaceFlow OFF"
            else -> "Turn FaceFlow ON"
        }

        SetupStepCard(
            title = "3. FaceFlow Control",
            statusText = overlayStatusText,
            isReady = serviceStatus.isOverlayEnabled,
            buttonLabel = overlayButtonLabel,
            buttonEnabled = canControlOverlay,
            onClick = onToggleOverlay
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Quick start",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. Grant Camera permission and enable the Accessibility Service above (the bubble stays hidden until you turn FaceFlow ON).\n" +
                        "2. Tap \"Turn FaceFlow ON\" above to show the floating bubble and start tracking.\n" +
                        "3. Tap the bubble anytime to pause/resume; turn OFF above or swipe FaceFlow from Recent Apps to hide the bubble and stop the camera.\n" +
                        "4. Open the Gestures tab to change mappings and sensitivity, Calibrate for your face, or Apps to pause in selected apps.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SetupStepCard(
    title: String,
    statusText: String,
    isReady: Boolean,
    buttonLabel: String,
    buttonEnabled: Boolean,
    onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isReady) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            if (buttonEnabled) {
                Button(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
                }
            } else {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

private const val ENROLLMENT_DURATION_MS = 2_000L
private const val ENROLLMENT_TIMEOUT_MS = 5_000L
private const val ENROLLMENT_FRAME_COUNT = 15
private const val ENROLLMENT_YAW_LIMIT_DEG = 10f
private const val ENROLLMENT_PITCH_LIMIT_DEG = 10f
private const val ENROLLMENT_ROLL_LIMIT_DEG = 15f

private fun hasCameraPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
}

private fun isFaceControlServiceEnabled(context: Context): Boolean {
    if (FaceControlService.isServiceConnected) return true
    val accessibilityManager =
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
    val enabledServices = accessibilityManager.getEnabledAccessibilityServiceList(
        AccessibilityServiceInfo.FEEDBACK_ALL_MASK
    )
    return enabledServices.any { info ->
        info.resolveInfo?.serviceInfo?.packageName == context.packageName &&
            info.resolveInfo?.serviceInfo?.name == FaceControlService::class.java.name
    }
}
