package com.example.faceflow

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.ui.theme.FaceFlowTheme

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

    var hasCameraPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var isAccessibilityEnabled by remember { mutableStateOf(isFaceControlServiceEnabled(context)) }
    val serviceStatus by FaceControlService.status.collectAsState()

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

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "FaceFlow",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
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
                        "• Accessibility Service: Used only to show the floating ON/PAUSE bubble and perform scroll/swipe gestures in other apps.",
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
            onClick = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        )

        SetupStepCard(
            title = "2. Accessibility Service",
            statusText = if (isAccessibilityEnabled) "Enabled" else "Disabled",
            isReady = isAccessibilityEnabled,
            buttonLabel = "Open Accessibility Settings",
            buttonEnabled = true,
            onClick = {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        val canControlOverlay = hasCameraPermission && isAccessibilityEnabled && serviceStatus.isServiceConnected
        val overlayStatusText = when {
            !hasCameraPermission || !isAccessibilityEnabled -> "Setup required"
            !serviceStatus.isServiceConnected -> "Connecting…"
            serviceStatus.isOverlayEnabled && serviceStatus.bubbleState == BubbleState.ACTIVE -> "ON (Active)"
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
            onClick = {
                if (serviceStatus.isOverlayEnabled) {
                    FaceControlService.turnOff()
                } else {
                    FaceControlService.turnOn()
                }
            }
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "How to use",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. Grant Camera permission and enable the Accessibility Service above (the bubble stays hidden until you turn FaceFlow ON).\n" +
                        "2. Tap \"Turn FaceFlow ON\" above to show the floating bubble and start tracking.\n" +
                        "3. Tap the bubble anytime to pause/resume; turn OFF above or swipe FaceFlow from Recent Apps to hide the bubble and stop the camera.\n" +
                        "4. Gestures:\n" +
                        "   • Raise eyebrows → Scroll down\n" +
                        "   • Nod head down → Scroll up\n" +
                        "   • Turn head left & back → Swipe left\n" +
                        "   • Turn head right & back → Swipe right",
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
