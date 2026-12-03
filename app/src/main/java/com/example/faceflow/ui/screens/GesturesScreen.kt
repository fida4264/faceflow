package com.example.faceflow.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.security.FaceAuthRepository
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.settings.GestureSetting
import com.example.faceflow.settings.SettingsRepository
import com.example.faceflow.ui.LivePreviewScreen
import com.example.faceflow.ui.components.BiometricFaceScanner
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.LabelLarge
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.MonoSmall
import com.example.faceflow.ui.theme.TitleLarge
import com.example.faceflow.ui.theme.TitleMedium

@Composable
fun GesturesScreen(
    repository: SettingsRepository,
    settings: AppSettings,
    serviceStatus: FaceServiceStatus,
    faceAuthRepository: FaceAuthRepository? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var showCalibration by remember { mutableStateOf(false) }
    var showLivePreview by remember { mutableStateOf(false) }
    var fineTuneExpanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (fineTuneExpanded) 180f else 0f,
        animationSpec = fluidSpring<Float>(),
        label = "fineTuneChevron"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            scheme.primaryContainer.copy(alpha = 0.85f),
                            scheme.surface,
                            scheme.secondaryContainer.copy(alpha = 0.65f)
                        )
                    )
                )
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = "Guided Calibration", style = TitleLarge, color = scheme.onSurface)
                        Text(
                            text = "Personalize thresholds in 8 seconds",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(scheme.surface.copy(alpha = 0.8f))
                            .border(BorderStroke(1.dp, scheme.outline), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(scheme.primary)
                        .clickable { showCalibration = true }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Run Guided Calibration",
                            style = LabelLarge,
                            color = scheme.onPrimary
                        )
                    }
                }
            }
        }

        val configurable = listOf(
            MappingGesture(
                gesture = GestureType.EYEBROW_RAISE,
                title = "Eyebrow Raise",
                icon = Icons.Filled.KeyboardArrowUp,
                setting = settings.gestureSettings[GestureType.EYEBROW_RAISE],
                enabled = settings.gestureSettings[GestureType.EYEBROW_RAISE]?.enabled == true,
                onToggle = { repository.setGestureEnabled(GestureType.EYEBROW_RAISE, it) },
                onAction = { repository.setGestureAction(GestureType.EYEBROW_RAISE, it) }
            ),
            MappingGesture(
                gesture = GestureType.HEAD_LEFT,
                title = "Head Left",
                icon = Icons.Filled.KeyboardArrowLeft,
                setting = settings.gestureSettings[GestureType.HEAD_LEFT],
                enabled = settings.gestureSettings[GestureType.HEAD_LEFT]?.enabled == true,
                onToggle = { repository.setGestureEnabled(GestureType.HEAD_LEFT, it) },
                onAction = { repository.setGestureAction(GestureType.HEAD_LEFT, it) }
            ),
            MappingGesture(
                gesture = GestureType.HEAD_RIGHT,
                title = "Head Right",
                icon = Icons.Filled.KeyboardArrowRight,
                setting = settings.gestureSettings[GestureType.HEAD_RIGHT],
                enabled = settings.gestureSettings[GestureType.HEAD_RIGHT]?.enabled == true,
                onToggle = { repository.setGestureEnabled(GestureType.HEAD_RIGHT, it) },
                onAction = { repository.setGestureAction(GestureType.HEAD_RIGHT, it) }
            ),
            MappingGesture(
                gesture = GestureType.DOUBLE_BLINK,
                title = "Double Blink",
                icon = Icons.Filled.Favorite,
                setting = settings.gestureSettings[GestureType.DOUBLE_BLINK],
                enabled = settings.gestureSettings[GestureType.DOUBLE_BLINK]?.enabled == true,
                onToggle = { repository.setGestureEnabled(GestureType.DOUBLE_BLINK, it) },
                onAction = { repository.setGestureAction(GestureType.DOUBLE_BLINK, it) }
            )
        )

        SectionHeading("Gesture Mapping", "5 Available")
        for (item in configurable) {
            MappingCard(item)
        }
        MappingCard(
            MappingGesture(
                gesture = GestureType.LOOK_AWAY_PAUSE,
                title = "Look-Away Auto-Pause",
                icon = Icons.Filled.Person,
                setting = GestureSetting(settings.lookAwayPauseEnabled, ActionType.TOGGLE_PLAY_PAUSE),
                enabled = settings.lookAwayPauseEnabled,
                onToggle = { repository.setLookAwayPauseEnabled(it) },
                onAction = { }
            ),
            fixedAction = true
        )

        SurfaceCard(corner = 20.dp) {
            Column(
                modifier = Modifier.animateContentSize(fluidSpring<IntSize>()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { fineTuneExpanded = !fineTuneExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(text = "Fine-Tune Sensitivity", style = TitleMedium, color = scheme.onSurface)
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevronRotation)
                    )
                }

                if (fineTuneExpanded) {
                    DesignSlider(
                        label = "Eyebrow",
                        value = settings.eyebrowThreshold,
                        range = AppSettings.MIN_EYEBROW_THRESHOLD..AppSettings.MAX_EYEBROW_THRESHOLD,
                        display = "%.2f".format(settings.eyebrowThreshold),
                        onChange = { repository.setEyebrowThreshold(it) }
                    )
                    DesignSlider(
                        label = "Yaw",
                        value = settings.headYawThreshold,
                        range = AppSettings.MIN_ANGLE_THRESHOLD..AppSettings.MAX_ANGLE_THRESHOLD,
                        display = "%.0f°".format(settings.headYawThreshold),
                        onChange = { repository.setHeadYawThreshold(it) }
                    )
                    DesignSlider(
                        label = "Look-Away Delay",
                        value = settings.lookAwayDelayMs.toFloat(),
                        range = AppSettings.MIN_LOOK_AWAY_DELAY_MS.toFloat()..AppSettings.MAX_LOOK_AWAY_DELAY_MS.toFloat(),
                        display = "%.1fs".format(settings.lookAwayDelayMs / 1000f),
                        onChange = { repository.setLookAwayDelayMs(it.toLong()) }
                    )
                    DesignSlider(
                        label = "Hold Duration",
                        value = settings.holdDurationMs.toFloat(),
                        range = AppSettings.MIN_HOLD_DURATION_MS.toFloat()..AppSettings.MAX_HOLD_DURATION_MS.toFloat(),
                        display = "${settings.holdDurationMs} ms",
                        onChange = { repository.setHoldDurationMs(it.toLong()) }
                    )
                    DesignSlider(
                        label = "Cooldown",
                        value = settings.cooldownMs.toFloat(),
                        range = AppSettings.MIN_COOLDOWN_MS.toFloat()..AppSettings.MAX_COOLDOWN_MS.toFloat(),
                        display = "${settings.cooldownMs} ms",
                        onChange = { repository.setCooldownMs(it.toLong()) }
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable { repository.resetToDefaults() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(text = "Reset Defaults", style = LabelMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable { showLivePreview = true }
                .padding(8.dp)
        ) {
            Text(text = "Open live telemetry", style = LabelMedium, color = scheme.primary)
        }
    }

    if (showCalibration) {
        ScannerDialog(onDismiss = { showCalibration = false }) {
            BiometricFaceScanner(
                title = "Guided Calibration",
                subtitle = "5 quick scans · Auto-saves after the final step",
                onComplete = { result ->
                    repository.applyCalibration(result.calibration)
                    faceAuthRepository?.currentConfig?.profiles
                        ?.firstOrNull { it.name.equals("Admin", ignoreCase = true) }
                        ?.let { admin ->
                            faceAuthRepository.updateProfileCalibration(admin.id, result.calibration)
                        }
                    FaceControlService.applyCalibration()
                    Toast.makeText(context, "Calibration saved", Toast.LENGTH_SHORT).show()
                    showCalibration = false
                },
                onCancel = { showCalibration = false }
            )
        }
    }
    if (showLivePreview) {
        WizardDialog(onDismiss = { showLivePreview = false }) {
            LivePreviewScreen()
        }
    }
}

@Composable
private fun ScannerDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surface)
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                content()
            }
        }
    }
}

private data class MappingGesture(
    val gesture: GestureType,
    val title: String,
    val icon: ImageVector,
    val setting: GestureSetting?,
    val enabled: Boolean,
    val onToggle: (Boolean) -> Unit,
    val onAction: (ActionType) -> Unit
)

@Composable
private fun MappingCard(item: MappingGesture, fixedAction: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    var actionMenuOpen by remember { mutableStateOf(false) }
    val action = item.setting?.action ?: ActionType.NONE

    SurfaceCard(corner = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (item.gesture == GestureType.LOOK_AWAY_PAUSE) {
                            scheme.secondaryContainer
                        } else {
                            scheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.gesture == GestureType.LOOK_AWAY_PAUSE) {
                        scheme.onSecondaryContainer
                    } else {
                        scheme.onPrimaryContainer
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = item.title, style = TitleMedium, color = scheme.onSurface)
                Box {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant)
                            .border(BorderStroke(1.dp, scheme.outline), CircleShape)
                            .clickable(enabled = !fixedAction) { actionMenuOpen = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = actionLabel(action), style = LabelMedium, color = scheme.primary)
                        if (!fixedAction) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = actionMenuOpen && !fixedAction,
                        onDismissRequest = { actionMenuOpen = false }
                    ) {
                        for (option in ActionType.entries) {
                            DropdownMenuItem(
                                text = { Text(actionLabel(option)) },
                                onClick = {
                                    item.onAction(option)
                                    actionMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
            SpringSwitch(checked = item.enabled, onCheckedChange = item.onToggle)
        }
    }
}

@Composable
private fun DesignSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = LabelMedium, color = scheme.onSurface)
            Text(text = display, style = MonoSmall, color = scheme.primary)
        }
        Slider(
            value = value.coerceIn(range),
            valueRange = range,
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WizardDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 700.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surface)
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                content()
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceVariant)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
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
