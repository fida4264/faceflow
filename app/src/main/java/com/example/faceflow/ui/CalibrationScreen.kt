package com.example.faceflow.ui

import android.os.SystemClock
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.faceflow.gestures.CalibrationInput
import com.example.faceflow.gestures.CalibrationMath
import com.example.faceflow.gestures.CalibrationSample
import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.service.FaceServiceStatus
import com.example.faceflow.settings.SettingsRepository

private enum class CalibrationStep(
    val title: String,
    val instruction: String
) {
    NEUTRAL(
        "1. Neutral pose",
        "Sit naturally, look at the camera, and keep your face relaxed."
    ),
    EYEBROWS(
        "2. Raise eyebrows",
        "Raise your eyebrows as high as you comfortably can and hold them there."
    ),
    NOD(
        "3. Nod down",
        "Tilt your head down into the nod position and hold it there."
    ),
    LEFT(
        "4. Turn left",
        "Turn your head to the left and hold it there."
    ),
    RIGHT(
        "5. Turn right",
        "Turn your head to the right and hold it there."
    )
}

private val STEPS = CalibrationStep.entries
private const val SAMPLE_DURATION_MS = 1500L

@Composable
fun CalibrationScreen(repository: SettingsRepository, serviceStatus: FaceServiceStatus) {
    var stepIndex by remember { mutableStateOf(0) }
    var samplesByStep by remember { mutableStateOf<Map<Int, List<CalibrationSample>>>(emptyMap()) }
    var isSampling by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val step = STEPS[stepIndex]
    val stepSamples = samplesByStep[stepIndex].orEmpty()
    val canStartSampling = serviceStatus.isOverlayEnabled && !serviceStatus.isPausedByApp

    LaunchedEffect(isSampling, stepIndex) {
        if (!isSampling) return@LaunchedEffect
        val collected = mutableListOf<CalibrationSample>()
        val startedAtMs = SystemClock.elapsedRealtime()
        var lastTimestampMs = Long.MIN_VALUE
        FaceControlService.liveSignals.collect { signals ->
            val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
            progress = (elapsedMs.toFloat() / SAMPLE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
            if (elapsedMs >= SAMPLE_DURATION_MS) {
                samplesByStep = samplesByStep + (stepIndex to collected.toList())
                isSampling = false
                return@collect
            }
            if (signals.faceFound && signals.timestampMs != lastTimestampMs) {
                lastTimestampMs = signals.timestampMs
                collected += CalibrationSample(
                    eyebrow = signals.blendshapes[EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP] ?: 0f,
                    yaw = signals.yaw,
                    pitch = signals.pitch
                )
            }
        }
    }

    val result = if (STEPS.indices.all { samplesByStep[it].orEmpty().isNotEmpty() }) {
        CalibrationMath.calculate(
            CalibrationInput(
                neutral = samplesByStep[0].orEmpty(),
                eyebrows = samplesByStep[1].orEmpty(),
                nod = samplesByStep[2].orEmpty(),
                left = samplesByStep[3].orEmpty(),
                right = samplesByStep[4].orEmpty()
            )
        )
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Guided calibration",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Each step samples live face tracking for 1.5 seconds. Thresholds are set to 65% of your peak movement.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!canStartSampling) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when {
                            !serviceStatus.isOverlayEnabled -> "Turn FaceFlow ON to start sampling."
                            serviceStatus.isPausedByApp ->
                                "Gestures are paused in the current app. Switch to an enabled app first."
                            else -> "Face tracking is not active."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!serviceStatus.isOverlayEnabled) {
                        Button(
                            onClick = { FaceControlService.turnOn() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Turn FaceFlow ON")
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = step.instruction, style = MaterialTheme.typography.bodyMedium)

                if (isSampling) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Sampling ${(progress * SAMPLE_DURATION_MS).toLong()} / $SAMPLE_DURATION_MS ms",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = { isSampling = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel sample")
                    }
                } else if (stepSamples.isEmpty()) {
                    Button(
                        onClick = {
                            progress = 0f
                            isSampling = true
                        },
                        enabled = canStartSampling,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Start 1.5s sample")
                    }
                } else {
                    Text(
                        text = "${stepSamples.size} frames captured",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (stepIndex > 0) {
                            OutlinedButton(
                                onClick = { stepIndex -= 1 },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Back")
                            }
                        }
                        if (stepIndex < STEPS.lastIndex) {
                            Button(
                                onClick = { stepIndex += 1 },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Next step")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { isSampling = true },
                        enabled = canStartSampling,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Re-sample this step")
                    }
                }
            }
        }

        result?.let { calibration ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Calibration preview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("Neutral yaw: %.1f°".format(calibration.neutralYaw))
                    Text("Neutral pitch: %.1f°".format(calibration.neutralPitch))
                    Text("Eyebrow threshold: %.2f".format(calibration.eyebrowThreshold))
                    Text("Yaw threshold: %.1f°".format(calibration.headYawThreshold))
                    Text("Pitch threshold: %.1f°".format(calibration.headPitchThreshold))
                    Button(
                        onClick = { repository.applyCalibration(calibration) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Calibration")
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                samplesByStep = emptyMap()
                stepIndex = 0
                isSampling = false
                progress = 0f
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reset wizard")
        }
    }
}
