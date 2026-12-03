package com.example.faceflow.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.ui.components.BiometricFaceScanner
import com.example.faceflow.ui.components.BiometricScanResult
import com.example.faceflow.ui.theme.BodyMedium
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.EmeraldActive
import com.example.faceflow.ui.theme.EmeraldDeep
import com.example.faceflow.ui.theme.HeadlineLarge
import com.example.faceflow.ui.theme.LabelLarge
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.TitleLarge
import kotlinx.coroutines.delay

private enum class OnboardingStage {
    PERMISSIONS,
    FACE_SCAN
}

/**
 * Clean 2-stage first-run onboarding:
 * (a) Grant Camera & Accessibility permissions with live status checkmarks, then
 * (b) Run the 6-step Apple Face-ID-style BiometricFaceScanner and auto-save as Admin.
 */
@Composable
fun OnboardingScreen(
    hasCameraPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    serviceStatus: FaceServiceStatus,
    onRequestCameraPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOnboardingComplete: (BiometricScanResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val accessibilityReady = isAccessibilityEnabled && serviceStatus.isServiceConnected
    val allPermissionsReady = hasCameraPermission && accessibilityReady
    var stage by remember { mutableStateOf(OnboardingStage.PERMISSIONS) }

    // Smoothly auto-advance into Stage 2 once both permissions are granted and service is bound.
    LaunchedEffect(allPermissionsReady) {
        if (allPermissionsReady && stage == OnboardingStage.PERMISSIONS) {
            delay(500L)
            stage = OnboardingStage.FACE_SCAN
        }
    }

    AnimatedContent(
        targetState = stage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "onboardingStage",
        modifier = modifier.fillMaxSize()
    ) { currentStage ->
        when (currentStage) {
            OnboardingStage.PERMISSIONS -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer)
                            .border(BorderStroke(1.dp, scheme.outline), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Face,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Text(
                        text = "Welcome to FaceFlow",
                        style = HeadlineLarge,
                        color = scheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Control any app hands-free with natural face & head gestures.",
                        style = BodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    SurfaceCard(
                        corner = 20.dp,
                        padding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(scheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "On-device only: camera frames are processed locally with no internet permission and never leave your phone.",
                                style = BodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    SurfaceCard(corner = 24.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = "Step 1 of 2 · Permissions",
                                style = TitleLarge,
                                color = scheme.onSurface
                            )

                            PermissionCheckRow(
                                title = "Front Camera",
                                subtitle = "Reads head & eyebrow gestures locally",
                                granted = hasCameraPermission,
                                actionLabel = "Grant",
                                onAction = onRequestCameraPermission
                            )

                            PermissionCheckRow(
                                title = "Accessibility Service",
                                subtitle = when {
                                    accessibilityReady -> "Enabled and connected"
                                    isAccessibilityEnabled -> "Connecting to FaceFlow service…"
                                    else -> "Performs scrolls & swipes you choose"
                                },
                                granted = accessibilityReady,
                                actionLabel = "Enable",
                                onAction = onOpenAccessibilitySettings
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(
                                if (allPermissionsReady) scheme.primary else scheme.surfaceVariant
                            )
                            .clickable(enabled = allPermissionsReady) {
                                stage = OnboardingStage.FACE_SCAN
                            }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (allPermissionsReady) {
                                "Start Full-Face Scan"
                            } else {
                                "Grant both permissions to continue"
                            },
                            style = LabelLarge,
                            color = if (allPermissionsReady) {
                                scheme.onPrimary
                            } else {
                                scheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            OnboardingStage.FACE_SCAN -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    BiometricFaceScanner(
                        title = "Admin Face ID & Gestures",
                        subtitle = "6 quick scans · Auto-saves after the final step",
                        onComplete = onOnboardingComplete
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCheckRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val checkColor = if (isDarkPalette()) EmeraldActive else EmeraldDeep

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (granted) checkColor else scheme.surfaceVariant)
                .border(
                    BorderStroke(1.dp, if (granted) checkColor else scheme.outline),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (granted) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "$title granted",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = TitleLarge, color = scheme.onSurface)
            Text(text = subtitle, style = BodySmall, color = scheme.onSurfaceVariant)
        }

        if (!granted) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(text = actionLabel, style = LabelMedium, color = scheme.onPrimaryContainer)
            }
        } else {
            Text(text = "Ready", style = LabelMedium, color = checkColor)
        }
    }
}
