package com.example.faceflow.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.faceflow.security.FaceLandmark
import com.example.faceflow.security.FaceSignatureExtractor
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Wraps MediaPipe FaceLandmarker in LIVE_STREAM mode and emits [FaceSignals]
 * for each processed camera frame.
 */
class FaceAnalyzer(
    private val context: Context,
    private val onSignals: (FaceSignals) -> Unit
) {
    private data class FrameOrientation(
        val rotationDegrees: Int,
        val isFrontCamera: Boolean,
        val yToXScale: Float = 1f
    )

    private val lock = Any()
    @Volatile
    private var faceLandmarker: FaceLandmarker? = null
    private var lastInputTimestampMs: Long = 0L
    private var lastDebugLogMs: Long = 0L
    private val pendingOrientations = ConcurrentHashMap<Long, FrameOrientation>()
    @Volatile
    private var lastFrameOrientation = FrameOrientation(rotationDegrees = 0, isFrontCamera = true)
    private val gazeSmoother = GazeSmoother()
    // Per-frame deltas let GestureEngine reject sudden camera/head jolts. NaN means
    // "no previous frame yet", so the very first frame can never look like a jolt.
    private var previousYaw: Float = Float.NaN
    private var previousPitch: Float = Float.NaN

    fun start() {
        synchronized(lock) {
            if (faceLandmarker != null) return
            faceLandmarker = createLandmarker(Delegate.GPU) ?: createLandmarker(Delegate.CPU)
            if (faceLandmarker == null) {
                Log.e(TAG, "Failed to initialize FaceLandmarker with both GPU and CPU delegates")
            }
        }
    }

    private fun createLandmarker(delegate: Delegate): FaceLandmarker? {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET_PATH)
                .setDelegate(delegate)
                .build()

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(1)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .setResultListener { result, _ -> handleResult(result) }
                .setErrorListener { error ->
                    Log.e(TAG, "MediaPipe FaceLandmarker runtime error", error)
                }
                .build()

            FaceLandmarker.createFromOptions(context, options).also {
                Log.d(TAG, "FaceLandmarker initialized using $delegate delegate")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not initialize FaceLandmarker with $delegate delegate: ${t.message}")
            null
        }
    }

    fun analyze(bitmap: Bitmap, rotationDegrees: Int, isFrontCamera: Boolean = true) {
        val landmarker = faceLandmarker ?: return

        // MediaPipe LIVE_STREAM requires strictly increasing timestamps in milliseconds.
        val now = SystemClock.uptimeMillis()
        val timestampMs = if (now <= lastInputTimestampMs) {
            lastInputTimestampMs + 1L
        } else {
            now
        }
        lastInputTimestampMs = timestampMs

        val rotatedSwap = ((rotationDegrees % 180) + 180) % 180 != 0
        val rotatedW = if (rotatedSwap) bitmap.height else bitmap.width
        val rotatedH = if (rotatedSwap) bitmap.width else bitmap.height
        val yToXScale = if (rotatedW > 0) rotatedH.toFloat() / rotatedW.toFloat() else 1f
        val orientation = FrameOrientation(
            rotationDegrees = rotationDegrees,
            isFrontCamera = isFrontCamera,
            yToXScale = yToXScale
        )
        lastFrameOrientation = orientation
        pendingOrientations[timestampMs] = orientation

        val mpImage = BitmapImageBuilder(bitmap).build()
        val imageOptions = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()

        try {
            landmarker.detectAsync(mpImage, imageOptions, timestampMs)
        } catch (t: Throwable) {
            pendingOrientations.remove(timestampMs)
            Log.e(TAG, "FaceLandmarker.detectAsync failed", t)
        }
    }

    private fun handleResult(result: FaceLandmarkerResult) {
        val timestampMs = result.timestampMs()
        val frameOrientation = pendingOrientations.remove(timestampMs) ?: lastFrameOrientation
        if (pendingOrientations.size > MAX_PENDING_ORIENTATIONS) {
            pendingOrientations.keys.removeIf { it <= timestampMs }
        }
        val landmarks = result.faceLandmarks().firstOrNull()
            ?.map { landmark -> FaceLandmark(landmark.x(), landmark.y(), landmark.z()) }
        val faceFound = landmarks?.isNotEmpty() == true
        val signature = landmarks?.let { FaceSignatureExtractor.extract(it) }

        val blendshapesMap: Map<String, Float> = if (faceFound && result.faceBlendshapes().isPresent) {
            val categories = result.faceBlendshapes().get().firstOrNull().orEmpty()
            buildMap(categories.size) {
                for (category in categories) {
                    put(category.categoryName(), category.score())
                }
            }
        } else {
            emptyMap()
        }

        val headPose = if (faceFound && result.facialTransformationMatrixes().isPresent) {
            result.facialTransformationMatrixes().get().firstOrNull()
                ?.let { matrix ->
                    HeadPoseExtractor.fromTransformationMatrix(
                        matrix = matrix,
                        rotationDegrees = frameOrientation.rotationDegrees,
                        isFrontCamera = frameOrientation.isFrontCamera
                    )
                }
        } else {
            null
        }
        val yaw = headPose?.yaw ?: 0f
        val pitch = headPose?.pitch ?: 0f
        val roll = headPose?.roll ?: 0f

        val gaze = extractGaze(
            landmarks = landmarks,
            blendshapes = blendshapesMap,
            faceFound = faceFound,
            yToXScale = frameOrientation.yToXScale
        )
        val smoothedGaze = gazeSmoother.update(gaze)
        // A two-frame OR filter: looking back registers on the very next frame,
        // while a single blink/lost frame cannot flip attention.
        val isLookingAtScreen = smoothedGaze.isLookingRaw

        val now = SystemClock.uptimeMillis()
        if (now - lastDebugLogMs >= DEBUG_LOG_INTERVAL_MS) {
            lastDebugLogMs = now
            val browInnerUp = blendshapesMap["browInnerUp"] ?: 0f
            val browOuterAvg = (
                (blendshapesMap["browOuterUpLeft"] ?: 0f) +
                    (blendshapesMap["browOuterUpRight"] ?: 0f)
                ) / 2f
            Log.d(
                TAG,
                String.format(
                    Locale.US,
                    "faceFound=%b rot=%d browInnerUp=%.3f browOuterAvg=%.3f " +
                        "yaw=%.1f pitch=%.1f roll=%.1f blinkAvg=%.3f gazeDx=%.2f gazeDy=%.2f " +
                            "maxEyeLook=%.3f looking=%b (raw=%b)",
                    faceFound,
                    frameOrientation.rotationDegrees,
                    browInnerUp,
                    browOuterAvg,
                    yaw,
                    pitch,
                    roll,
                    smoothedGaze.blinkAvg,
                    smoothedGaze.horizontalOffset,
                    smoothedGaze.verticalOffset,
                    smoothedGaze.maxEyeLook,
                    isLookingAtScreen,
                    gaze.isLookingRaw
                )
            )
        }

        onSignals(
            FaceSignals(
                blendshapes = blendshapesMap,
                yaw = yaw,
                pitch = pitch,
                roll = roll,
                faceFound = faceFound,
                timestampMs = timestampMs,
                signature = signature,
                gazeOffsetX = smoothedGaze.horizontalOffset,
                gazeOffsetY = smoothedGaze.verticalOffset,
                maxEyeLook = smoothedGaze.maxEyeLook,
                isLookingAtScreen = isLookingAtScreen,
                blinkAvg = smoothedGaze.blinkAvg,
                frameDeltaYaw = if (previousYaw.isNaN()) 0f else abs(yaw - previousYaw),
                frameDeltaPitch = if (previousPitch.isNaN()) 0f else abs(pitch - previousPitch)
            )
        )
        previousYaw = yaw
        previousPitch = pitch
    }

    internal data class GazeMetrics(
        val blinkAvg: Float,
        val horizontalOffset: Float,
        val verticalOffset: Float,
        val maxEyeLook: Float,
        val eyesOpen: Boolean,
        val isLookingRaw: Boolean
    )

    /**
     * Two-frame filter. Numeric readouts use the median of the last two frames;
     * attention uses OR so looking back resumes immediately.
     */
    internal class GazeSmoother {
        private val lock = Any()
        private val window = ArrayDeque<GazeMetrics>()

        fun update(gaze: GazeMetrics): GazeMetrics = synchronized(lock) {
            window.addLast(gaze)
            while (window.size > GAZE_WINDOW_SIZE) {
                window.removeFirst()
            }
            val values = window.toList()
            GazeMetrics(
                blinkAvg = median(values) { it.blinkAvg },
                horizontalOffset = median(values) { it.horizontalOffset },
                verticalOffset = median(values) { it.verticalOffset },
                maxEyeLook = median(values) { it.maxEyeLook },
                eyesOpen = values.any { it.eyesOpen },
                isLookingRaw = values.any { it.isLookingRaw }
            )
        }

        fun clear() = synchronized(lock) {
            window.clear()
        }

        private fun <T> median(values: List<T>, selector: (T) -> Float): Float {
            val sorted = values.map(selector).sorted()
            return sorted[sorted.size / 2]
        }
    }

    fun close() {
        synchronized(lock) {
            try {
                faceLandmarker?.close()
            } catch (t: Throwable) {
                Log.w(TAG, "Error closing FaceLandmarker", t)
            } finally {
                faceLandmarker = null
                pendingOrientations.clear()
                gazeSmoother.clear()
                previousYaw = Float.NaN
                previousPitch = Float.NaN
            }
        }
    }

    companion object {
        private const val TAG = "FaceFlow"
        private const val MODEL_ASSET_PATH = "face_landmarker.task"
        private const val DEBUG_LOG_INTERVAL_MS = 500L
        private const val MAX_PENDING_ORIENTATIONS = 8
        private const val GAZE_WINDOW_SIZE = 2
        internal const val BLINK_OPEN_THRESHOLD = 0.60f
        internal const val MAX_EYE_LOOK = 0.50f
        internal const val MAX_GAZE_DX = 0.14f
        internal const val MAX_GAZE_DY = 0.16f

        /**
         * Screen-attention gate: iris offset, eye-gaze blendshapes and blink state
         * must all agree that the eyeballs are on the screen.
         */
        internal fun evaluateRawLooking(
            faceFound: Boolean,
            blinkAvg: Float,
            gazeDx: Float,
            gazeDy: Float,
            maxEyeLook: Float = 0f
        ): Boolean =
            faceFound &&
                (blinkAvg < BLINK_OPEN_THRESHOLD) &&
                (gazeDx <= MAX_GAZE_DX) &&
                (gazeDy <= MAX_GAZE_DY) &&
                (maxEyeLook <= MAX_EYE_LOOK)

        /** Uses iris centres 468/473 against eye corners and eyelids from the 478-point mesh. */
        internal fun extractGaze(
            landmarks: List<FaceLandmark>?,
            blendshapes: Map<String, Float>,
            faceFound: Boolean,
            yToXScale: Float
        ): GazeMetrics {
            val snapshot = IrisGazeTracker.track(landmarks.orEmpty(), blendshapes, faceFound, yToXScale)
            val isLookingRaw = evaluateRawLooking(
                faceFound = faceFound,
                blinkAvg = snapshot.blinkAvg,
                gazeDx = snapshot.gazeOffsetX,
                gazeDy = snapshot.gazeOffsetY,
                maxEyeLook = snapshot.maxEyeLook
            )
            return GazeMetrics(
                blinkAvg = snapshot.blinkAvg,
                horizontalOffset = snapshot.gazeOffsetX,
                verticalOffset = snapshot.gazeOffsetY,
                maxEyeLook = snapshot.maxEyeLook,
                eyesOpen = faceFound && (snapshot.blinkAvg < BLINK_OPEN_THRESHOLD),
                isLookingRaw = isLookingRaw
            )
        }
    }
}
