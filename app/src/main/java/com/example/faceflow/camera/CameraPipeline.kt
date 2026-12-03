package com.example.faceflow.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.faceflow.vision.FaceAnalyzer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Manages the CameraX front-camera [ImageAnalysis] pipeline inside [FaceControlService].
 * Throttles frames to ~15 fps and drops backlogged frames with STRATEGY_KEEP_ONLY_LATEST.
 */
class CameraPipeline(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val faceAnalyzer: FaceAnalyzer,
    private val onCameraError: (String) -> Unit = {}
) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var isRunning = false
    // A stop/start pair can happen quickly when an enrollment scanner opens.
    // The generation makes an older start callback harmless after a stop.
    private var generation = 0
    private val frameThrottle = FrameThrottle()

    @Volatile
    var onPreviewFrame: ((Bitmap) -> Unit)? = null

    fun start() {
        if (isRunning) return
        isRunning = true
        val startGeneration = ++generation

        // Initialize MediaPipe on the background executor so we don't block the main thread.
        analysisExecutor.execute {
            faceAnalyzer.start()
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (!isRunning || startGeneration != generation) return@addListener
                try {
                    val provider = providerFuture.get()
                    if (startGeneration != generation) return@addListener
                    cameraProvider = provider
                    bindAnalysis(provider, startGeneration)
                } catch (t: Throwable) {
                    if (startGeneration != generation) return@addListener
                    isRunning = false
                    Log.e(TAG, "Failed to get ProcessCameraProvider", t)
                    onCameraError(t.message ?: "Failed to initialize camera")
                }
            },
            mainExecutor
        )
    }

    private fun bindAnalysis(provider: ProcessCameraProvider, startGeneration: Int) {
        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(TARGET_WIDTH, TARGET_HEIGHT),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                )
            )
            .build()

        val imageAnalysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()

        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
            try {
                if (!isRunning || startGeneration != generation) return@setAnalyzer

                // Reject excess frames before the expensive bitmap conversion. The
                // finally block below still closes every skipped ImageProxy.
                if (!frameThrottle.shouldAccept(SystemClock.uptimeMillis())) {
                    return@setAnalyzer
                }

                val bitmap = imageProxy.toBitmap()
                val rotationDegrees = imageProxy.imageInfo.rotationDegrees
                onPreviewFrame?.let { previewCallback ->
                    previewCallback(createMirroredPreviewBitmap(bitmap, rotationDegrees))
                }
                faceAnalyzer.analyze(bitmap, rotationDegrees, isFrontCamera = true)
            } catch (t: Throwable) {
                Log.e(TAG, "Error analyzing camera frame", t)
            } finally {
                // Always close ImageProxy so CameraX can deliver subsequent frames.
                imageProxy.close()
            }
        }

        try {
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_FRONT_CAMERA,
                imageAnalysis
            )
            Log.d(TAG, "CameraPipeline started with front camera (640x480, ~15fps cap)")
        } catch (t: Throwable) {
            isRunning = false
            Log.e(TAG, "Failed to bind front camera use case", t)
            onCameraError(t.message ?: "Failed to bind front camera")
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        generation++
        frameThrottle.reset()
        mainExecutor.execute {
            try {
                cameraProvider?.unbindAll()
                Log.d(TAG, "CameraPipeline stopped")
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping CameraPipeline", t)
            }
        }
    }

    fun release() {
        stop()
        analysisExecutor.execute {
            faceAnalyzer.close()
        }
        analysisExecutor.shutdown()
    }

    private fun createMirroredPreviewBitmap(source: Bitmap, rotationDegrees: Int): Bitmap {
        val maxSourceDim = maxOf(source.width, source.height).coerceAtLeast(1)
        val scale = (PREVIEW_MAX_SIZE_PX.toFloat() / maxSourceDim).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
            // Front camera selfie preview is mirrored horizontally on screen.
            postScale(-scale, scale)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    companion object {
        private const val TAG = "FaceFlow"
        private const val TARGET_WIDTH = 640
        private const val TARGET_HEIGHT = 480
        private const val PREVIEW_MAX_SIZE_PX = 360
    }
}
