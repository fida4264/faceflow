package com.example.faceflow.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.overlay.BubbleState
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.settings.GestureSetting
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.EmeraldActive
import com.example.faceflow.ui.theme.EmeraldDeep
import com.example.faceflow.ui.theme.HeadlineMedium
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.TitleMedium

@Composable
fun ControlScreen(
    hasCameraPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    isFaceLockEnabled: Boolean,
    serviceStatus: FaceServiceStatus,
    settings: AppSettings,
    onRequestCameraPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenGestures: () -> Unit,
    onOpenSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val signals by FaceControlService.liveSignals.collectAsState()
    val canControl = hasCameraPermission && isAccessibilityEnabled && serviceStatus.isServiceConnected
    val isOn = serviceStatus.isOverlayEnabled
    val activeColor = if (isOn) {
        if (isDarkPalette()) EmeraldActive else EmeraldDeep
    } else {
        scheme.surfaceVariant
    }
    val haloColor = if (isOn) activeColor.copy(alpha = 0.14f) else scheme.surfaceVariant.copy(alpha = 0.6f)
    val innerColor = if (isOn) activeColor.copy(alpha = 0.18f) else scheme.surfaceVariant
    val pulse = rememberInfiniteTransition(label = "powerAura")
    val auraScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable<Float>(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraScale"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isOn) 1f else 0.95f,
        animationSpec = fluidSpring<Float>(),
        label = "powerScale"
    )
    val animatedActiveColor by animateColorAsState(
        targetValue = activeColor,
        animationSpec = fluidSpring<Color>(),
        label = "powerColour"
    )

    val cameraReady = hasCameraPermission
    val accessReady = isAccessibilityEnabled
    val systemChecksPassed = cameraReady && accessReady
    var checklistExpanded by remember { mutableStateOf(!systemChecksPassed) }
    LaunchedEffect(systemChecksPassed) {
        if (systemChecksPassed) checklistExpanded = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SurfaceCard(
            padding = androidx.compose.foundation.layout.PaddingValues(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .clip(CircleShape)
                    .background(haloColor)
                    .graphicsLayer { scaleX = auraScale; scaleY = auraScale },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .clip(CircleShape)
                        .background(innerColor)
                        .border(
                            BorderStroke(1.dp, activeColor.copy(alpha = 0.3f)),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .graphicsLayer { scaleX = buttonScale; scaleY = buttonScale }
                            .clip(CircleShape)
                            .background(animatedActiveColor)
                            .clickable(enabled = canControl) { onToggleOverlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = PowerGlyph,
                                contentDescription = null,
                                tint = if (isOn) scheme.onSecondary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = when {
                                    !canControl -> "Setup"
                                    isOn -> "Active"
                                    else -> "Paused"
                                },
                                style = LabelMedium,
                                color = if (isOn) scheme.onSecondary else scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = when {
                    !canControl -> "Finish setup"
                    isOn -> "FaceFlow Active"
                    else -> "FaceFlow Paused"
                },
                style = HeadlineMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    !hasCameraPermission -> "Grant camera access to start hands-free control"
                    !isAccessibilityEnabled -> "Enable the FaceFlow accessibility service"
                    !serviceStatus.isServiceConnected -> "Connecting to the FaceFlow service…"
                    serviceStatus.isPausedByApp -> "Paused automatically for this app"
                    serviceStatus.bubbleState == BubbleState.NO_FACE -> "No face detected — step back into view"
                    serviceStatus.bubbleState == BubbleState.UNAUTHORIZED -> "Locked: this face is not enrolled"
                    isOn -> "Hands-free gesture tracking is running smoothly"
                    else -> "Tap the power button to start tracking"
                },
                style = BodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryChip(
                    text = if (isOn && signals.faceFound) "Face Detected" else "No Face",
                    icon = EyeGlyph,
                    tint = if (isOn && signals.faceFound) {
                        if (isDarkPalette()) EmeraldActive else EmeraldDeep
                    } else {
                        scheme.onSurfaceVariant
                    }
                )
                TelemetryChip(
                    text = when (serviceStatus.authState) {
                        FaceAuthState.AUTHORIZED -> "Auth Verified"
                        FaceAuthState.UNAUTHORIZED -> "Auth Locked"
                        FaceAuthState.DISABLED -> "Auth Off"
                    },
                    icon = Icons.Filled.CheckCircle,
                    tint = when (serviceStatus.authState) {
                        FaceAuthState.AUTHORIZED -> if (isDarkPalette()) EmeraldActive else EmeraldDeep
                        FaceAuthState.UNAUTHORIZED -> com.example.faceflow.ui.theme.AmberPending
                        FaceAuthState.DISABLED -> scheme.onSurfaceVariant
                    }
                )
            }
        }

        SurfaceCard {
            Column(
                modifier = Modifier.animateContentSize(fluidSpring<IntSize>()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checklistExpanded = !checklistExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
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
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = scheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (systemChecksPassed) "All Permissions Ready" else "Complete Setup",
                                style = TitleMedium,
                                color = scheme.onSurface
                            )
                            Text(
                                text = "${listOf(cameraReady, accessReady, isFaceLockEnabled).count { it }} of 3 checks passed",
                                style = BodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    ChevronIcon(checklistExpanded)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(scheme.surfaceVariant)
                        .border(BorderStroke(1.dp, scheme.outline), CircleShape)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SetupPill("Camera", cameraReady, Modifier.weight(1f))
                    SetupPill("Access", accessReady, Modifier.weight(1f))
                    SetupPill("Face Lock", isFaceLockEnabled, Modifier.weight(1f))
                }

                if (checklistExpanded) {
                    Text(
                        text = "On-device only: camera frames are analysed locally and never stored or sent. Accessibility is used solely to draw the bubble and perform the gestures you choose.",
                        style = BodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    SetupRow(
                        title = "Front camera",
                        status = if (cameraReady) "Granted" else "Not granted",
                        ready = cameraReady,
                        actionLabel = "Grant",
                        onAction = onRequestCameraPermission,
                        actionEnabled = !cameraReady
                    )
                    SetupRow(
                        title = "Accessibility service",
                        status = if (accessReady) "Enabled" else "Disabled",
                        ready = accessReady,
                        actionLabel = "Open",
                        onAction = onOpenAccessibilitySettings,
                        actionEnabled = true
                    )
                    SetupRow(
                        title = "Face lock",
                        status = if (isFaceLockEnabled) "Active" else "Optional",
                        ready = isFaceLockEnabled,
                        actionLabel = "Manage",
                        onAction = onOpenSecurity,
                        actionEnabled = true
                    )
                }
            }
        }

        val enabledTiles = listOf(
            GestureType.EYEBROW_RAISE,
            GestureType.HEAD_LEFT,
            GestureType.HEAD_RIGHT,
            GestureType.DOUBLE_BLINK
        ).mapNotNull { gesture ->
            settings.gestureSettings[gesture]?.takeIf { it.enabled }?.let { gesture to it }
        }
        SectionHeading("Active Gestures", "${enabledTiles.size} Enabled")
        for (row in enabledTiles.chunked(2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for ((gesture, setting) in row) {
                    GestureTile(
                        gesture = gesture,
                        setting = setting,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenGestures() }
                    )
                }
                if (row.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
        if (enabledTiles.isEmpty()) {
            Text(
                text = "No gestures enabled. Open the Gestures tab to choose actions.",
                style = BodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SetupPill(label: String, ready: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(scheme.surface)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (ready) if (isDarkPalette()) EmeraldActive else EmeraldDeep else scheme.outline,
                modifier = Modifier.size(14.dp)
            )
            Text(text = label, style = LabelMedium, color = scheme.onSurface)
        }
    }
}

@Composable
private fun SetupRow(
    title: String,
    status: String,
    ready: Boolean,
    actionLabel: String,
    actionEnabled: Boolean,
    onAction: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(text = title, style = com.example.faceflow.ui.theme.TitleLarge, color = scheme.onSurface)
            Text(
                text = status,
                style = BodySmall,
                color = if (ready) scheme.primary else scheme.error
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (actionEnabled) scheme.primaryContainer else scheme.surfaceVariant)
                .clickable(enabled = actionEnabled, onClick = onAction)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(text = actionLabel, style = LabelMedium, color = scheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun GestureTile(
    gesture: GestureType,
    setting: GestureSetting,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .height(112.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (gesture) {
                    GestureType.EYEBROW_RAISE -> Icons.Filled.KeyboardArrowUp
                    GestureType.HEAD_LEFT -> Icons.Filled.KeyboardArrowLeft
                    GestureType.HEAD_RIGHT -> Icons.Filled.KeyboardArrowRight
                    GestureType.DOUBLE_BLINK -> Icons.Filled.Favorite
                    else -> Icons.Filled.CheckCircle
                },
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Column {
            Text(text = gestureLabel(gesture), style = TitleMedium, color = scheme.onSurface)
            Text(text = actionLabel(setting.action), style = BodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

private fun gestureLabel(gesture: GestureType): String = when (gesture) {
    GestureType.EYEBROW_RAISE -> "Eyebrow Raise"
    GestureType.HEAD_LEFT -> "Head Left"
    GestureType.HEAD_RIGHT -> "Head Right"
    GestureType.DOUBLE_BLINK -> "Double Blink"
    GestureType.LOOK_AWAY_PAUSE,
    GestureType.LOOK_AWAY_RESUME -> "Look-Away Auto-Pause"
}

private fun actionLabel(action: ActionType): String = when (action) {
    ActionType.SCROLL_DOWN -> "Scroll Down"
    ActionType.SCROLL_UP -> "Previous Reel"
    ActionType.SWIPE_LEFT -> "Swipe Left"
    ActionType.SWIPE_RIGHT -> "Swipe Right"
    ActionType.TOGGLE_PLAY_PAUSE -> "Play / Pause"
    ActionType.LIKE_REEL -> "Like Reel"
    ActionType.BACK -> "Back"
    ActionType.HOME -> "Home"
    ActionType.RECENTS -> "Recents"
    ActionType.NONE -> "None"
}
