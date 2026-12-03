package com.example.faceflow.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.faceflow.gestures.CalibrationInput
import com.example.faceflow.gestures.CalibrationMath
import com.example.faceflow.gestures.CalibrationSample
import com.example.faceflow.gestures.GestureCalibrationResult
import com.example.faceflow.gestures.ScanQuality
import com.example.faceflow.gestures.ScanQualityResult
import com.example.faceflow.gestures.ScanStepKind
import com.example.faceflow.gestures.detectors.EyebrowRaiseDetector
import com.example.faceflow.security.FaceSignatureExtractor
import com.example.faceflow.service.FaceControlService
import com.example.faceflow.ui.theme.BodyMedium
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.CyanElectric
import com.example.faceflow.ui.theme.CyanOcean
import com.example.faceflow.ui.theme.EmeraldActive
import com.example.faceflow.ui.theme.EmeraldDeep
import com.example.faceflow.ui.theme.HeadlineMedium
import com.example.faceflow.ui.theme.LabelLarge
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.TitleLarge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class BiometricScanResult(
    /** 16D normalized facial geometry vector, saved as the profile embedding. */
    val embedding: FloatArray,
    val calibration: GestureCalibrationResult
)

private enum class ScanPhase {
    GET_READY,
    RECORDING,
    COMPLETE
}

private enum class ScanStep(
    val shortLabel: String,
    val title: String,
    val instruction: String,
    val durationMs: Long,
    val icon: ImageVector,
    val kind: ScanStepKind
) {
    CENTER_FACE(
        shortLabel = "Center",
        title = "Full Face & Center Eye Gaze",
        instruction = "Hold still, face the camera and look straight at the screen",
        durationMs = 2_500L,
        icon = Icons.Filled.Face,
        kind = ScanStepKind.FACE_CENTER
    ),
    EYE_ROTATION(
        shortLabel = "Gaze",
        title = "Eyeball Rotation Scan",
        instruction = "Keep your head still, rotate your eyes away from the screen",
        durationMs = 2_500L,
        icon = Icons.Filled.Search,
        kind = ScanStepKind.EYE_ROTATION
    ),
    RAISE_EYEBROWS(
        shortLabel = "Brows",
        title = "Gentle Eyebrow Raise",
        instruction = "Gently lift your eyebrows and hold them raised",
        durationMs = 2_000L,
        icon = Icons.Filled.Face,
        kind = ScanStepKind.EYEBROW_RAISE
    ),
    HEAD_LEFT(
        shortLabel = "Left",
        title = "Gentle Head Turn Left",
        instruction = "Turn your head gently to the left and hold briefly",
        durationMs = 2_000L,
        icon = Icons.Filled.ArrowBack,
        kind = ScanStepKind.HEAD_LEFT
    ),
    HEAD_RIGHT(
        shortLabel = "Right",
        title = "Gentle Head Turn Right",
        instruction = "Turn your head gently to the right and hold briefly",
        durationMs = 2_000L,
        icon = Icons.Filled.ArrowForward,
        kind = ScanStepKind.HEAD_RIGHT
    )
}

private const val PREPARE_DURATION_MS = 1_500L
private const val STEP_COMPLETE_HOLD_MS = 450L
private const val RETRY_NOTICE_MS = 1_000L
private const val CENTER_YAW_LIMIT_DEG = 18f
private const val CENTER_PITCH_LIMIT_DEG = 18f
private const val CENTER_ROLL_LIMIT_DEG = 22f
private const val RADIAL_TICK_COUNT = 60

private fun averageSample(samples: List<CalibrationSample>): CalibrationSample =
    CalibrationSample(
        eyebrow = CalibrationMath.average(samples.map { it.eyebrow }),
        yaw = CalibrationMath.average(samples.map { it.yaw }),
        pitch = CalibrationMath.average(samples.map { it.pitch }),
        gazeX = CalibrationMath.average(samples.map { it.gazeX }),
        gazeY = CalibrationMath.average(samples.map { it.gazeY })
    )

/**
 * Apple Face-ID-style reusable 5-step biometric face & gesture scanner.
 * Captures the 16D facial geometry signature, resting pose and gentle
 * personalized gesture thresholds, retrying any step without clear movement.
 */
@Composable
fun BiometricFaceScanner(
    title: String,
    subtitle: String = "1.5 seconds to get ready, then a short guided scan for each step",
    onComplete: (BiometricScanResult) -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val view = LocalView.current
    val previewBitmap by FaceControlService.previewBitmap.collectAsState()
    val serviceStatus by FaceControlService.status.collectAsState()

    var resetToken by remember { mutableIntStateOf(0) }
    var attemptToken by remember { mutableIntStateOf(0) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var stepProgress by remember { mutableFloatStateOf(0f) }
    var stepPhase by remember { mutableStateOf(ScanPhase.GET_READY) }
    var getReadyRemainingMs by remember { mutableIntStateOf(PREPARE_DURATION_MS.toInt()) }
    var stepCompletedFlash by remember { mutableStateOf(false) }
    var completedSteps by remember { mutableStateOf(setOf<Int>()) }
    var statusHint by remember { mutableStateOf("Starting camera…") }
    var warningMessage by remember { mutableStateOf<String?>(null) }

    val signatures = remember(resetToken) { mutableListOf<FloatArray>() }
    val samplesByStep = remember(resetToken) { mutableMapOf<ScanStep, List<CalibrationSample>>() }
    var hasFinished by remember(resetToken) { mutableStateOf(false) }

    // Start scanner camera session without showing the floating overlay bubble.
    DisposableEffect(Unit) {
        FaceControlService.startScannerSession()
        onDispose {
            FaceControlService.endScannerSession()
        }
    }

    val steps = ScanStep.entries
    val currentStep = steps[stepIndex]

    // Get-ready banner, then one bounded sampling window per step with validation.
    LaunchedEffect(stepIndex, attemptToken, resetToken, serviceStatus.isServiceConnected) {
        if (hasFinished) return@LaunchedEffect
        if (!serviceStatus.isServiceConnected) {
            statusHint = "Enable FaceFlow Accessibility Service first"
            return@LaunchedEffect
        }

        val step = steps[stepIndex]
        if (step == ScanStep.CENTER_FACE) {
            signatures.clear()
        }
        stepCompletedFlash = false
        stepPhase = ScanPhase.GET_READY
        stepProgress = 0f
        getReadyRemainingMs = PREPARE_DURATION_MS.toInt()

        var remainingMs = PREPARE_DURATION_MS.toInt()
        while (remainingMs > 0) {
            getReadyRemainingMs = remainingMs
            delay(250L)
            remainingMs -= 250
        }
        stepPhase = ScanPhase.RECORDING
        getReadyRemainingMs = 0
        warningMessage = null

        val collected = mutableListOf<CalibrationSample>()
        val sampleStartMs = android.os.SystemClock.elapsedRealtime()
        var lastSignalTimestampMs = Long.MIN_VALUE
        var finishedStep = false
        var stepSucceeded = false
        var failureHint: String? = null

        FaceControlService.liveSignals
            .takeWhile { !finishedStep }
            .collect { signals ->
                if (signals.timestampMs == 0L || signals.timestampMs == lastSignalTimestampMs) {
                    return@collect
                }
                lastSignalTimestampMs = signals.timestampMs

                stepProgress = (
                    (android.os.SystemClock.elapsedRealtime() - sampleStartMs).toFloat() /
                        step.durationMs
                    ).coerceIn(0f, 1f)

                if (!signals.faceFound) {
                    failureHint = "Face lost during scan"
                    finishedStep = true
                    return@collect
                }

                if (step == ScanStep.CENTER_FACE) {
                    val isCentered = abs(signals.yaw) <= CENTER_YAW_LIMIT_DEG &&
                        abs(signals.pitch) <= CENTER_PITCH_LIMIT_DEG &&
                        abs(signals.roll) <= CENTER_ROLL_LIMIT_DEG
                    val sig = signals.signature
                    if (!isCentered || sig == null || !FaceSignatureExtractor.isValid(sig)) {
                        failureHint = "Look straight at the screen inside the circle"
                        finishedStep = true
                        return@collect
                    }
                    signatures += sig.copyOf()
                }

                collected += CalibrationSample(
                    eyebrow = signals.blendshapes[EyebrowRaiseDetector.BLENDSHAPE_BROW_INNER_UP] ?: 0f,
                    yaw = signals.yaw,
                    pitch = signals.pitch,
                    gazeX = signals.gazeOffsetX,
                    gazeY = signals.gazeOffsetY
                )

                statusHint = when (step) {
                    ScanStep.CENTER_FACE -> "Scanning face geometry and neutral pose…"
                    ScanStep.EYE_ROTATION -> "Sampling eyeball rotation…"
                    ScanStep.RAISE_EYEBROWS -> "Sampling gentle eyebrow raise…"
                    ScanStep.HEAD_LEFT -> "Sampling gentle left head turn…"
                    ScanStep.HEAD_RIGHT -> "Sampling gentle right head turn…"
                }

                if (android.os.SystemClock.elapsedRealtime() - sampleStartMs >= step.durationMs) {
                    finishedStep = true
                    stepSucceeded = collected.size >= ScanQuality.MIN_VALID_FRAMES
                }
            }

        val neutral = if (step == ScanStep.CENTER_FACE) {
            averageSample(collected)
        } else {
            val neutralSamples = samplesByStep[ScanStep.CENTER_FACE].orEmpty()
            if (neutralSamples.size >= ScanQuality.MIN_VALID_FRAMES) {
                averageSample(neutralSamples)
            } else {
                CalibrationSample()
            }
        }
        val quality = if (stepSucceeded) {
            ScanQuality.validate(
                step = step.kind,
                samples = collected,
                neutral = neutral,
                validSignatureCount = signatures.size
            )
        } else {
            ScanQualityResult(false, failureHint ?: "Not enough clean frames")
        }

        if (!quality.isValid) {
            warningMessage = "Movement too small or face lost — scanning step again"
            statusHint = quality.reason ?: failureHint ?: "Movement too small"
            stepPhase = ScanPhase.COMPLETE
            stepProgress = 0f
            completedSteps = completedSteps.filter { it < stepIndex }.toSet()
            delay(RETRY_NOTICE_MS)
            attemptToken += 1
            return@LaunchedEffect
        }

        samplesByStep[step] = collected.toList()
        stepProgress = 1f
        stepCompletedFlash = true
        stepPhase = ScanPhase.COMPLETE
        statusHint = "Captured"
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        completedSteps = completedSteps + stepIndex
        delay(STEP_COMPLETE_HOLD_MS)

        if (stepIndex < steps.lastIndex) {
            stepProgress = 0f
            stepIndex += 1
        } else {
            val averagedSignature = FaceSignatureExtractor.average(signatures)
            if (averagedSignature == null) {
                warningMessage = "Movement too small or face lost — scanning step again"
                statusHint = "Could not capture clear face geometry"
                stepProgress = 0f
                completedSteps = completedSteps.filter { it < stepIndex }.toSet()
                delay(RETRY_NOTICE_MS)
                attemptToken += 1
                return@LaunchedEffect
            }
            val calibration = CalibrationMath.calculate(
                CalibrationInput(
                    neutral = samplesByStep[ScanStep.CENTER_FACE].orEmpty(),
                    eyebrows = samplesByStep[ScanStep.RAISE_EYEBROWS].orEmpty(),
                    // Pitch is not a gesture, so no nod samples are needed.
                    nod = emptyList(),
                    left = samplesByStep[ScanStep.HEAD_LEFT].orEmpty(),
                    right = samplesByStep[ScanStep.HEAD_RIGHT].orEmpty(),
                    lookAway = samplesByStep[ScanStep.EYE_ROTATION].orEmpty()
                )
            )
            hasFinished = true
            onComplete(BiometricScanResult(embedding = averagedSignature, calibration = calibration))
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = stepProgress,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "scannerProgress"
    )
    val sweepTransition = rememberInfiniteTransition(label = "scannerSweep")
    val sweepAngle by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepAngle"
    )
    val checkTrim = remember { Animatable(0f) }
    LaunchedEffect(stepCompletedFlash) {
        if (stepCompletedFlash) {
            checkTrim.snapTo(0f)
            checkTrim.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            checkTrim.snapTo(0f)
        }
    }

    val ringColor by animateColorAsState(
        targetValue = if (stepCompletedFlash) EmeraldActive else CyanElectric,
        animationSpec = spring(),
        label = "ringColor"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = HeadlineMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = BodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Box(
            modifier = Modifier.size(276.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 6.dp.toPx()
                val ringRadius = outerRadius - 14.dp.toPx()

                val activeTicks = (animatedProgress * RADIAL_TICK_COUNT).toInt()
                for (i in 0 until RADIAL_TICK_COUNT) {
                    val angleRad = ((-90f + i * (360f / RADIAL_TICK_COUNT)) * PI / 180.0).toFloat()
                    val isLit = stepCompletedFlash || i < activeTicks
                    val innerR = outerRadius - if (isLit) 10.dp.toPx() else 7.dp.toPx()
                    val start = Offset(
                        x = center.x + innerR * cos(angleRad),
                        y = center.y + innerR * sin(angleRad)
                    )
                    val end = Offset(
                        x = center.x + outerRadius * cos(angleRad),
                        y = center.y + outerRadius * sin(angleRad)
                    )
                    drawLine(
                        color = if (isLit) {
                            if (stepCompletedFlash) EmeraldActive else CyanElectric
                        } else {
                            scheme.outline.copy(alpha = 0.55f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = if (isLit) 2.5.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

                drawArc(
                    color = scheme.outline.copy(alpha = 0.35f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                if (!stepCompletedFlash) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.65f to CyanElectric.copy(alpha = 0.25f),
                            1.0f to CyanElectric,
                            center = center
                        ),
                        startAngle = sweepAngle,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                if (animatedProgress > 0f) {
                    drawArc(
                        brush = Brush.linearGradient(
                            listOf(CyanOcean, ringColor, EmeraldActive)
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(224.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceVariant)
                    .border(
                        BorderStroke(
                            1.5.dp,
                            if (stepCompletedFlash) EmeraldActive else scheme.outline
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                val frame = previewBitmap
                if (frame != null && !frame.isRecycled) {
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = "Live face scanner camera preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Face,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Initializing camera…",
                            style = BodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = stepCompletedFlash,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.7f),
                    exit = fadeOut(tween(150))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(EmeraldDeep.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(72.dp)) {
                            val w = size.width
                            val h = size.height
                            val checkPath = Path().apply {
                                moveTo(w * 0.22f, h * 0.52f)
                                lineTo(w * 0.43f, h * 0.72f)
                                lineTo(w * 0.78f, h * 0.30f)
                            }
                            val partial = Path()
                            val measure = PathMeasure()
                            measure.setPath(checkPath, false)
                            measure.getSegment(0f, measure.length * checkTrim.value, partial, true)
                            drawPath(
                                path = partial,
                                color = Color.White,
                                style = Stroke(
                                    width = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Step ${stepIndex + 1} of ${steps.size} · ${currentStep.title}",
                style = TitleLarge,
                color = scheme.onSurface,
                textAlign = TextAlign.Center
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (stepPhase == ScanPhase.GET_READY) {
                            scheme.primaryContainer.copy(alpha = 0.72f)
                        } else {
                            scheme.surfaceVariant.copy(alpha = 0.65f)
                        }
                    )
                    .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = currentStep.icon,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (stepPhase == ScanPhase.GET_READY) {
                                "Get ready · ${(getReadyRemainingMs + 999) / 1000}s"
                            } else {
                                "Now performing"
                            },
                            style = LabelLarge,
                            color = scheme.primary
                        )
                        Text(
                            text = currentStep.instruction,
                            style = BodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (stepCompletedFlash) {
                            EmeraldActive.copy(alpha = 0.16f)
                        } else {
                            scheme.primaryContainer.copy(alpha = 0.65f)
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = statusHint,
                    style = LabelMedium,
                    color = if (stepCompletedFlash) EmeraldDeep else scheme.primary
                )
            }

            warningMessage?.let { message ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.error.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = message,
                        style = LabelMedium,
                        color = scheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceVariant.copy(alpha = 0.65f))
                .border(BorderStroke(1.dp, scheme.outline), RoundedCornerShape(20.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEachIndexed { idx, step ->
                val isDone = idx in completedSteps
                val isCurrent = idx == stepIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isDone -> EmeraldActive
                                    isCurrent -> scheme.primary
                                    else -> scheme.surface
                                }
                            )
                            .border(
                                BorderStroke(
                                    1.dp,
                                    when {
                                        isDone -> EmeraldActive
                                        isCurrent -> CyanElectric
                                        else -> scheme.outline
                                    }
                                ),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "${step.shortLabel} done",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = "${idx + 1}",
                                style = LabelMedium,
                                color = if (isCurrent) scheme.onPrimary else scheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = step.shortLabel,
                        style = LabelMedium,
                        color = when {
                            isDone -> EmeraldActive
                            isCurrent -> scheme.primary
                            else -> scheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.surfaceVariant)
                    .clickable {
                        stepIndex = 0
                        stepProgress = 0f
                        stepPhase = ScanPhase.GET_READY
                        stepCompletedFlash = false
                        completedSteps = emptySet()
                        warningMessage = null
                        statusHint = "Starting over…"
                        hasFinished = false
                        resetToken += 1
                        attemptToken += 1
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = "Restart", style = LabelLarge, color = scheme.onSurfaceVariant)
            }

            if (onCancel != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.surfaceVariant)
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(text = "Cancel", style = LabelLarge, color = scheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
