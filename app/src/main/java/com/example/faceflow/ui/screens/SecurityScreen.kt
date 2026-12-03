package com.example.faceflow.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.security.FaceAuthRepository
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.security.FaceProfile
import com.example.faceflow.settings.AppFilterMode
import com.example.faceflow.settings.AppSettings
import com.example.faceflow.settings.SettingsRepository
import com.example.faceflow.ui.AppFilterScreen
import com.example.faceflow.ui.components.BiometricFaceScanner
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.LabelLarge
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.MonoSmall
import com.example.faceflow.ui.theme.TitleLarge
import com.example.faceflow.ui.theme.TitleMedium

@Composable
fun SecurityScreen(
    repository: FaceAuthRepository,
    settingsRepository: SettingsRepository,
    settings: AppSettings,
    serviceStatus: FaceServiceStatus,
    onOpenControl: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val config by repository.config.collectAsState()
    var nameInput by remember { mutableStateOf("") }
    var pendingEnrollName by remember { mutableStateOf("") }
    var showNamePrompt by remember { mutableStateOf(false) }
    var showBiometricScanner by remember { mutableStateOf(false) }
    var enrollmentStatus by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    // The scanner and the service must never analyse the front camera at the
    // same time. Pause gesture analysis on open and resume on every close path.
    fun openEnrollmentScanner(personName: String) {
        if (!FaceControlService.startScannerSession()) {
            Toast.makeText(
                context,
                "Grant Camera permission and enable FaceFlow service first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        pendingEnrollName = personName
        showBiometricScanner = true
    }

    fun closeEnrollmentScanner() {
        FaceControlService.endScannerSession()
        showBiometricScanner = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SurfaceCard(corner = 28.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(text = "Face Security", style = TitleLarge, color = scheme.onSurface)
                    Text(
                        text = "Stored only on this device",
                        style = BodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Restrict to Enrolled Faces",
                            style = TitleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Ignore gestures from unrecognized faces",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    SpringSwitch(
                        checked = config.enabled,
                        enabled = config.profiles.isNotEmpty(),
                        onCheckedChange = { repository.setEnabled(it) }
                    )
                }

                Text(
                    text = when {
                        config.profiles.isEmpty() -> "Enroll at least one face before enabling this."
                        serviceStatus.authState == FaceAuthState.AUTHORIZED -> "Current camera view: authorized"
                        serviceStatus.authState == FaceAuthState.UNAUTHORIZED ->
                            "Current camera view: unknown face (gestures blocked)"
                        else -> "Restriction is off"
                    },
                    style = BodySmall,
                    color = if (serviceStatus.authState == FaceAuthState.UNAUTHORIZED) {
                        scheme.error
                    } else {
                        scheme.onSurfaceVariant
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "Match threshold", style = LabelMedium, color = scheme.onSurface)
                        Text(
                            text = "%.2f".format(config.threshold),
                            style = MonoSmall,
                            color = scheme.primary
                        )
                    }
                    Slider(
                        value = config.threshold,
                        valueRange = FaceAuthRepository.MIN_THRESHOLD..FaceAuthRepository.MAX_THRESHOLD,
                        onValueChange = { repository.setThreshold(it) },
                        colors = SliderDefaults.colors(
                            thumbColor = scheme.primary,
                            activeTrackColor = scheme.primary,
                            inactiveTrackColor = scheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enrolled Faces (${config.profiles.size})",
                        style = LabelMedium,
                        color = scheme.onSurfaceVariant
                    )
                    if (config.profiles.isEmpty()) {
                        Text(text = "No faces enrolled yet.", style = BodySmall, color = scheme.onSurfaceVariant)
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (profile in config.profiles.sortedBy { it.createdAt }) {
                                FaceChip(
                                    profile = profile,
                                    renaming = renamingId == profile.id,
                                    renameText = renameText,
                                    onRenameTextChange = { renameText = it },
                                    onStartRename = {
                                        renamingId = profile.id
                                        renameText = profile.name
                                    },
                                    onSaveRename = {
                                        if (repository.renameFace(profile.id, renameText)) renamingId = null
                                    },
                                    onCancelRename = { renamingId = null },
                                    onDelete = { repository.deleteFace(profile.id) }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(scheme.primaryContainer.copy(alpha = 0.6f))
                            .border(BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)), CircleShape)
                            .clickable(enabled = serviceStatus.isServiceConnected) {
                                nameInput = ""
                                enrollmentStatus = ""
                                showNamePrompt = true
                            }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "+ Enroll New Face",
                                style = LabelLarge,
                                color = scheme.onPrimaryContainer
                            )
                        }
                    }

                    if (enrollmentStatus.isNotBlank()) {
                        Text(
                            text = enrollmentStatus,
                            style = BodySmall,
                            color = scheme.primary
                        )
                    }
                }
            }
        }

        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "App Filter", style = TitleLarge, color = scheme.onSurface)
                        Text(
                            text = "Choose where FaceFlow stays active",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                for ((packageName, label) in AppSettings.SUGGESTED_APPS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(scheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label.take(2).uppercase(),
                                    style = LabelMedium,
                                    color = scheme.onPrimaryContainer
                                )
                            }
                            Text(text = label, style = TitleMedium, color = scheme.onSurface)
                        }
                        SpringSwitch(
                            checked = settings.isAppEnabled(packageName),
                            onCheckedChange = { settingsRepository.setAppEnabled(packageName, it) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Enable Across All Other Apps",
                            style = TitleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Applies default gesture profile",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    SpringSwitch(
                        checked = settings.appFilterMode == AppFilterMode.ALL_EXCEPT_EXCLUDED,
                        onCheckedChange = {
                            settingsRepository.setAppFilterMode(
                                if (it) AppFilterMode.ALL_EXCEPT_EXCLUDED else AppFilterMode.ONLY_INCLUDED
                            )
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable { showAdvanced = true }
                        .padding(8.dp)
                ) {
                    Text(text = "Advanced app rules", style = LabelMedium, color = scheme.primary)
                }
            }
        }

        PrivacyPolicyCard(onOpenPrivacy = { showPrivacyPolicy = true })

        if (!serviceStatus.isServiceConnected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenControl)
                    .padding(8.dp)
            ) {
                Text(
                    text = "Enable the FaceFlow accessibility service on the Control tab to use security features.",
                    style = BodySmall,
                    color = scheme.error
                )
            }
        }
    }

    if (showNamePrompt) {
        Dialog(onDismissRequest = { showNamePrompt = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(scheme.surface)
                    .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(text = "New Authorized Profile", style = TitleLarge, color = scheme.onSurface)
                Text(
                    text = "Enter this person's name before starting the 6-step biometric face & gesture scan.",
                    style = BodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Person name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant)
                            .clickable { showNamePrompt = false }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(text = "Cancel", style = LabelMedium, color = scheme.onSurfaceVariant)
                    }
                    val canProceed = nameInput.isNotBlank()
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (canProceed) scheme.primary else scheme.surfaceVariant)
                            .clickable(enabled = canProceed) {
                                showNamePrompt = false
                                openEnrollmentScanner(nameInput.trim())
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Start Face Scan",
                            style = LabelMedium,
                            color = if (canProceed) scheme.onPrimary else scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showBiometricScanner) {
        Dialog(
            onDismissRequest = { closeEnrollmentScanner() },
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
                    BiometricFaceScanner(
                        title = "Enroll $pendingEnrollName",
                        subtitle = "Captures face ID & personalized gesture thresholds",
                        onComplete = { result ->
                            val profile = repository.enroll(
                                name = pendingEnrollName,
                                embedding = result.embedding,
                                calibration = result.calibration
                            )
                            if (profile != null) {
                                repository.setEnabled(true)
                                settingsRepository.applyCalibration(result.calibration)
                                FaceControlService.applyCalibration()
                                enrollmentStatus =
                                    "Enrolled ${profile.name} with personalized gesture thresholds."
                                Toast.makeText(
                                    context,
                                    "${profile.name} enrolled — face security is on",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                enrollmentStatus = "Could not save profile. Please try again."
                                Toast.makeText(
                                    context,
                                    "Enrollment failed — please scan again",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            closeEnrollmentScanner()
                        },
                        onCancel = { closeEnrollmentScanner() }
                    )
                }
            }
        }
    }

    if (showAdvanced) {
        Dialog(onDismissRequest = { showAdvanced = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 680.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(scheme.surface)
                    .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
            ) {
                AppFilterScreen(
                    repository = settingsRepository,
                    settings = settings,
                    serviceStatus = serviceStatus
                )
                IconButton(
                    onClick = { showAdvanced = false },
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

    if (showPrivacyPolicy) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })
    }
}

@Composable
private fun FaceChip(
    profile: FaceProfile,
    renaming: Boolean,
    renameText: String,
    onRenameTextChange: (String) -> Unit,
    onStartRename: () -> Unit,
    onSaveRename: () -> Unit,
    onCancelRename: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val initials = profile.name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceVariant)
            .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(text = initials, style = LabelMedium, color = scheme.onPrimary)
            }
            Text(
                text = profile.name,
                style = LabelMedium,
                color = scheme.onSurface,
                modifier = Modifier
                    .clickable(onClick = onStartRename)
                    .padding(horizontal = 8.dp)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Remove ${profile.name}",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (renaming) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = onRenameTextChange,
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSaveRename) {
                    Icon(Icons.Filled.Add, contentDescription = "Save name", tint = scheme.primary)
                }
                IconButton(onClick = onCancelRename) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = scheme.onSurfaceVariant)
                }
            }
        }
    }
}
