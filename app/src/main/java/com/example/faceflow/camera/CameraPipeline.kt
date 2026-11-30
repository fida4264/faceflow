package com.example.faceflow.camera

import android.content.Context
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
    private var lastFrameTimestampMs = 0L

    fun start() {
        if (isRunning) return
        isRunning = true

        // Initialize MediaPipe on the background executor so we don't block the main thread.
        analysisExecutor.execute {
            faceAnalyzer.start()
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (!isRunning) return@addListener
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider
                    bindAnalysis(provider)
                } catch (t: Throwable) {
                    isRunning = false
                    Log.e(TAG, "Failed to get ProcessCameraProvider", t)
                    onCameraError(t.message ?: "Failed to initialize camera")
                }
            },
            mainExecutor
        )
    }

    private fun bindAnalysis(provider: ProcessCameraProvider) {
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
                if (!isRunning) return@setAnalyzer

                val now = SystemClock.uptimeMillis()
                if (now - lastFrameTimestampMs < MIN_FRAME_INTERVAL_MS) {
                    return@setAnalyzer
                }
                lastFrameTimestampMs = now

                val bitmap = imageProxy.toBitmap()
                val rotationDegrees = imageProxy.imageInfo.rotationDegrees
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

    companion object {
        private const val TAG = "FaceFlow"
        private const val TARGET_WIDTH = 640
        private const val TARGET_HEIGHT = 480
        private const val MIN_FRAME_INTERVAL_MS = 66L // ~15 fps cap
    }
}
