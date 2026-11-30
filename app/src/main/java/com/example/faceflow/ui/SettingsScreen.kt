package com.example.faceflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.faceflow.actions.ActionType
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.settings.AppFilterMode
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.settings.SettingsRepository

@Composable
fun GestureSettingsScreen(repository: SettingsRepository, settings: AppSettings) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Gesture mapping",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Turn a gesture off or choose what it does. Changes apply immediately, no restart needed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        for (gesture in AppSettings.CONFIGURABLE_GESTURES) {
            settings.gestureSettings[gesture]?.let { setting ->
                GestureMappingRow(
                    gesture = gesture,
                    setting = setting,
                    onEnabledChange = { repository.setGestureEnabled(gesture, it) },
                    onActionChange = { repository.setGestureAction(gesture, it) }
                )
            }
        }

        Text(
            text = "Sensitivity",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FloatSettingSlider(
                    label = "Eyebrow threshold",
                    value = settings.eyebrowThreshold,
                    range = AppSettings.MIN_EYEBROW_THRESHOLD..AppSettings.MAX_EYEBROW_THRESHOLD,
                    displayValue = "%.2f".format(settings.eyebrowThreshold),
                    onChange = { repository.setEyebrowThreshold(it) }
                )
                FloatSettingSlider(
                    label = "Head left / right threshold",
                    value = settings.headYawThreshold,
                    range = AppSettings.MIN_ANGLE_THRESHOLD..AppSettings.MAX_ANGLE_THRESHOLD,
                    displayValue = "%.0f°".format(settings.headYawThreshold),
                    onChange = { repository.setHeadYawThreshold(it) }
                )
                FloatSettingSlider(
                    label = "Nod down threshold",
                    value = settings.headPitchThreshold,
                    range = AppSettings.MIN_ANGLE_THRESHOLD..AppSettings.MAX_ANGLE_THRESHOLD,
                    displayValue = "%.0f°".format(settings.headPitchThreshold),
                    onChange = { repository.setHeadPitchThreshold(it) }
                )
                LongSettingSlider(
                    label = "Hold duration",
                    value = settings.holdDurationMs,
                    range = AppSettings.MIN_HOLD_DURATION_MS..AppSettings.MAX_HOLD_DURATION_MS,
                    displayValue = "${settings.holdDurationMs} ms",
                    onChange = { repository.setHoldDurationMs(it) }
                )
                LongSettingSlider(
                    label = "Cooldown between actions",
                    value = settings.cooldownMs,
                    range = AppSettings.MIN_COOLDOWN_MS..AppSettings.MAX_COOLDOWN_MS,
                    displayValue = "${settings.cooldownMs} ms",
                    onChange = { repository.setCooldownMs(it) }
                )
                LongSettingSlider(
                    label = "Look-away delay",
                    value = settings.lookAwayDelayMs,
                    range = AppSettings.MIN_LOOK_AWAY_DELAY_MS..AppSettings.MAX_LOOK_AWAY_DELAY_MS,
                    displayValue = "${settings.lookAwayDelayMs} ms",
                    onChange = { repository.setLookAwayDelayMs(it) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Look-away auto-pause")
                    Switch(
                        checked = settings.lookAwayPauseEnabled,
                        onCheckedChange = { repository.setLookAwayPauseEnabled(it) }
                    )
                }
                OutlinedButton(
                    onClick = { repository.resetToDefaults() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset to Defaults")
                }
            }
        }
    }
}

@Composable
private fun GestureMappingRow(
    gesture: GestureType,
    setting: com.example.faceflow.settings.GestureSetting,
    onEnabledChange: (Boolean) -> Unit,
    onActionChange: (ActionType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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
                Text(
                    text = gestureLabel(gesture),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Switch(checked = setting.enabled, onCheckedChange = onEnabledChange)
            }
            Text(
                text = if (setting.enabled) "Enabled" else "Disabled",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { expanded = true },
                enabled = setting.enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Action: ${actionLabel(setting.action)}")
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                for (action in ActionType.entries) {
                    DropdownMenuItem(
                        text = { Text(actionLabel(action)) },
                        onClick = {
                            onActionChange(action)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatSettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(text = displayValue, style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            value = value,
            valueRange = range,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LongSettingSlider(
    label: String,
    value: Long,
    range: LongRange,
    displayValue: String,
    onChange: (Long) -> Unit
) {
    FloatSettingSlider(
        label = label,
        value = value.toFloat(),
        range = range.first.toFloat()..range.last.toFloat(),
        displayValue = displayValue,
        onChange = { onChange(it.toLong().coerceIn(range)) }
    )
}

@Composable
fun LivePreviewScreen() {
    val signals by FaceControlService.liveSignals.collectAsState()
    val lastGesture by FaceControlService.lastGesture.collectAsState()
    val eyebrow = signals.blendshapes[EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP] ?: 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Live preview",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Turn FaceFlow ON to stream live face values. This screen is useful for tuning thresholds.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Face found: ${signals.faceFound}")
                Text("browInnerUp: %.3f".format(eyebrow))
                Text("Yaw: %.1f°".format(signals.yaw))
                Text("Pitch: %.1f°".format(signals.pitch))
                Text("Roll: %.1f°".format(signals.roll))
                Text("Frame time: ${signals.timestampMs} ms")
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Last gesture",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = lastGesture?.gesture?.name ?: "None yet")
                Text(
                    text = lastGesture?.let { "${it.timestampMs} ms" } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AppFilterScreen(
    repository: SettingsRepository,
    settings: AppSettings,
    serviceStatus: FaceServiceStatus
) {
    var customPackage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Per-app profiles",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Current foreground app",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = serviceStatus.foregroundPackage ?: "Unknown")
                Text(
                    text = if (serviceStatus.isPausedByApp) {
                        "Gestures are paused in this app."
                    } else {
                        "Gestures are allowed in this app."
                    },
                    color = if (serviceStatus.isPausedByApp) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Text("Filter mode", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { repository.setAppFilterMode(AppFilterMode.ALL_EXCEPT_EXCLUDED) },
                enabled = settings.appFilterMode != AppFilterMode.ALL_EXCEPT_EXCLUDED,
                modifier = Modifier.weight(1f)
            ) {
                Text("All except excluded")
            }
            Button(
                onClick = { repository.setAppFilterMode(AppFilterMode.ONLY_INCLUDED) },
                enabled = settings.appFilterMode != AppFilterMode.ONLY_INCLUDED,
                modifier = Modifier.weight(1f)
            ) {
                Text("Only included")
            }
        }
        Text(
            text = when (settings.appFilterMode) {
                AppFilterMode.ALL_EXCEPT_EXCLUDED ->
                    "Switched OFF below = gestures paused in that app."
                AppFilterMode.ONLY_INCLUDED ->
                    "Switched ON below = gestures allowed in that app."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (packageName in settings.appRules.keys.sorted()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appLabel(packageName))
                            Text(
                                text = packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.appRules[packageName] == true,
                            onCheckedChange = { repository.setAppEnabled(packageName, it) }
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = customPackage,
            onValueChange = { customPackage = it },
            label = { Text("Other package name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val packageName = customPackage.trim()
                if (packageName.isNotBlank()) {
                    repository.setAppEnabled(packageName, true)
                    customPackage = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Add package")
        }
    }
}

private fun gestureLabel(gesture: GestureType): String = when (gesture) {
    GestureType.EYEBROW_RAISE -> "Raise eyebrows"
    GestureType.NOD_DOWN -> "Nod down"
    GestureType.HEAD_LEFT -> "Turn head left"
    GestureType.HEAD_RIGHT -> "Turn head right"
    GestureType.LOOK_AWAY_PAUSE,
    GestureType.LOOK_AWAY_RESUME -> "Look away"
}

private fun actionLabel(action: ActionType): String = when (action) {
    ActionType.SCROLL_DOWN -> "Scroll down"
    ActionType.SCROLL_UP -> "Scroll up"
    ActionType.SWIPE_LEFT -> "Swipe left"
    ActionType.SWIPE_RIGHT -> "Swipe right"
    ActionType.TOGGLE_PLAY_PAUSE -> "Play / pause"
    ActionType.BACK -> "Back"
    ActionType.HOME -> "Home"
    ActionType.RECENTS -> "Recents"
    ActionType.NONE -> "None"
}

private fun appLabel(packageName: String): String =
    AppSettings.SUGGESTED_APPS[packageName] ?: packageName.substringAfterLast('.')
