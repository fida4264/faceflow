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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.faceflow.security.FaceAuthConfig
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.ui.screens.ControlScreen
import com.example.faceflow.ui.screens.FaceFlowHeader
import com.example.faceflow.ui.screens.FloatingPillNavigation
import com.example.faceflow.ui.screens.FlowTab
import com.example.faceflow.ui.screens.GesturesScreen
import com.example.faceflow.ui.screens.OnboardingScreen
import com.example.faceflow.ui.screens.PrivacyPolicyDialog
import com.example.faceflow.ui.screens.SecurityScreen
import com.example.faceflow.ui.theme.FaceFlowTheme
import com.example.faceflow.ui.theme.ThemeMode
import com.example.faceflow.ui.theme.ThemePreferenceStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val themeStore = ThemePreferenceStore(applicationContext)
        setContent {
            var themeMode by remember { mutableStateOf(themeStore.load()) }
            FaceFlowTheme(themeMode = themeMode) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    FaceFlowSetupScreen(
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            themeStore.save(it)
                        },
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
private fun FaceFlowSetupScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repository = remember { AppContainer.settingsRepository(context.applicationContext) }
    val faceAuthRepository = remember { AppContainer.faceAuthRepository(context.applicationContext) }
    val settings by repository.settings.collectAsState()
    val authConfig by faceAuthRepository.config.collectAsState()
    val serviceStatus by FaceControlService.status.collectAsState()

    var hasCameraPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var isAccessibilityEnabled by remember { mutableStateOf(isFaceControlServiceEnabled(context)) }
    var selectedTab by remember { mutableStateOf(FlowTab.CONTROL) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Refresh permission and service state when the user comes back from system settings.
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
        modifier = modifier.background(MaterialTheme.colorScheme.background)
    ) {
        FaceFlowHeader(
            authState = serviceStatus.authState,
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            onOpenPrivacy = { showPrivacyPolicy = true }
        )

        AnimatedContent(
            targetState = authConfig.adminFaceEnrolled,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboardingOrMain",
            modifier = Modifier.weight(1f)
        ) { isEnrolled ->
            if (!isEnrolled) {
                OnboardingScreen(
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
                    onOnboardingComplete = { result ->
                        faceAuthRepository.enroll(
                            name = "Admin",
                            embedding = result.embedding,
                            calibration = result.calibration
                        )
                        faceAuthRepository.setEnabled(true)
                        faceAuthRepository.setAdminFaceEnrolled(true)
                        repository.applyCalibration(result.calibration)
                        FaceControlService.applyCalibration()
                        selectedTab = FlowTab.CONTROL
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            FlowTab.CONTROL -> ControlScreen(
                                hasCameraPermission = hasCameraPermission,
                                isAccessibilityEnabled = isAccessibilityEnabled,
                                isFaceLockEnabled = isRestricting(authConfig),
                                serviceStatus = serviceStatus,
                                settings = settings,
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
                                },
                                onOpenGestures = { selectedTab = FlowTab.GESTURES },
                                onOpenSecurity = { selectedTab = FlowTab.SECURITY }
                            )

                            FlowTab.GESTURES -> GesturesScreen(
                                repository = repository,
                                settings = settings,
                                serviceStatus = serviceStatus,
                                faceAuthRepository = faceAuthRepository
                            )

                            FlowTab.SECURITY -> SecurityScreen(
                                repository = faceAuthRepository,
                                settingsRepository = repository,
                                settings = settings,
                                serviceStatus = serviceStatus,
                                onOpenControl = { selectedTab = FlowTab.CONTROL }
                            )
                        }
                    }

                    FloatingPillNavigation(
                        selected = selectedTab,
                        onSelect = { selectedTab = it }
                    )
                }
            }
        }
    }

    if (showPrivacyPolicy) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })
    }
}

private fun isRestricting(config: FaceAuthConfig): Boolean = config.isRestrictingFaces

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
