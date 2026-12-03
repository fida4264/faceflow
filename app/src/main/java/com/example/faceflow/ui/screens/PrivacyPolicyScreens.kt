package com.example.faceflow.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.TitleLarge
import com.example.faceflow.ui.theme.TitleMedium

/**
 * Compact Security-tab entry point. The full disclosure lives in a dialog so
 * it can be long enough for Play Store review without cluttering the screen.
 */
@Composable
fun PrivacyPolicyCard(
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    SurfaceCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPrivacy),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShieldGlyph,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Privacy Policy & Accessibility Disclosure",
                    style = TitleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = "Camera data stays 100% on this device",
                    style = BodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(text = "View", style = LabelMedium, color = scheme.primary)
        }
    }
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surface)
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShieldGlyph,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Privacy & Accessibility",
                            style = TitleLarge,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Effective December 2, 2026",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(scheme.primaryContainer.copy(alpha = 0.55f))
                        .border(
                            BorderStroke(1.dp, scheme.primary.copy(alpha = 0.3f)),
                            RoundedCornerShape(18.dp)
                        )
                        .padding(14.dp)
                ) {
                    Text(
                        text = "FaceFlow processes everything on-device. No camera frame, " +
                            "facial landmark, or face signature is ever sent to a server.",
                        style = BodySmall,
                        color = scheme.onPrimaryContainer
                    )
                }

                PolicySection(
                    title = "Camera data stays on your phone",
                    body = "FaceFlow uses the front camera only while you turn tracking ON. " +
                        "Camera frames and the 478 facial landmarks detected by MediaPipe are " +
                        "processed 100% locally on your device in volatile memory. They are never " +
                        "recorded, saved, or transmitted to any server."
                )

                PolicySection(
                    title = "No internet, no analytics",
                    body = "FaceFlow does not request the INTERNET permission. The app contains " +
                        "no advertising, analytics, or cloud SDKs, so nothing you do in FaceFlow " +
                        "leaves your device."
                )

                PolicySection(
                    title = "Optional face profiles stay local",
                    body = "If you enroll a face, a compact face signature and your calibration " +
                        "values are stored in the app's private on-device storage. They are used " +
                        "only for optional face-lock and can be deleted at any time from Security " +
                        "or by clearing app data or uninstalling FaceFlow."
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Android AccessibilityService disclosure",
                        style = TitleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "FaceFlow uses Android's AccessibilityService solely to:",
                        style = BodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    PolicyBullet("Show the floating control bubble over other apps.")
                    PolicyBullet(
                        "Perform user-initiated scroll and swipe gestures with dispatchGesture() " +
                            "for hands-free navigation."
                    )
                    PolicyBullet(
                        "Use performGlobalAction only for BACK, HOME, or RECENTS actions that " +
                            "you explicitly map to a face gesture."
                    )
                    Text(
                        text = "FaceFlow does not inspect, collect, or transmit screen content, " +
                            "passwords, messages, or any other app data.",
                        style = BodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }

                PolicySection(
                    title = "Permissions FaceFlow requests",
                    body = "Camera: to see your face gestures in real time. Accessibility: to show " +
                        "the bubble and perform the gestures you choose. No internet permission is " +
                        "requested."
                )

                PolicySection(
                    title = "Contact",
                    body = "For privacy questions, contact the developer through the FaceFlow " +
                        "listing on Google Play."
                )

                Text(
                    text = "Full text: PRIVACY_POLICY.md in the FaceFlow project repository.",
                    style = BodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, style = TitleMedium, color = scheme.onSurface)
        Text(text = body, style = BodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun PolicyBullet(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(scheme.primary)
        )
        Text(
            text = text,
            style = BodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
