package com.holodroned.app.tracking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import com.holodroned.app.core.CameraModel
import com.holodroned.app.core.FaceBox
import com.holodroned.app.core.Vec3
import java.util.concurrent.Executors

/**
 * Low-power, low-allocation front-camera face tracker.
 * Caps analysis resolution to 320x240, throttles inference to ~20 Hz,
 * recycles intermediate bitmaps immediately, and falls back to CPU delegate if GPU fails.
 */
class EyeTracker(
    private val context: Context,
    private val onDetections: (List<Pair<Vec3, Float?>>, Double) -> Unit
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var landmarker: FaceLandmarker? = null
    private val rotMatrix = Matrix()
    private var lastAnalyzeMs: Long = 0L

    companion object {
        private const val MIN_INTERVAL_MS = 50L // ~20 Hz cap for battery & thermal efficiency
    }

    fun start(lifecycleOwner: LifecycleOwner) {
        initLandmarker()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(320, 240),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(executor, ::analyzeFrame) }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        landmarker?.close(); landmarker = null
        executor.shutdown()
    }

    private fun initLandmarker() {
        if (landmarker != null) return
        landmarker = createLandmarker(Delegate.GPU) ?: createLandmarker(Delegate.CPU)
    }

    private fun createLandmarker(delegate: Delegate): FaceLandmarker? = runCatching {
        val base = BaseOptions.builder()
            .setDelegate(delegate)
            .setModelAssetPath("face_landmarker.task")
            .build()
        val opts = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(2)
            .setOutputFaceBlendshapes(false)
            .setResultListener(::handleResult)
            .build()
        FaceLandmarker.createFromOptions(context, opts)
    }.getOrNull()

    private fun analyzeFrame(proxy: ImageProxy) {
        try {
            val lm = landmarker ?: return
            val nowMs = SystemClock.uptimeMillis()
            if (nowMs - lastAnalyzeMs < MIN_INTERVAL_MS) return
            lastAnalyzeMs = nowMs

            val bmp = proxy.toBitmap()
            val rotated = rotateAndMirror(bmp, proxy.imageInfo.rotationDegrees.toFloat())
            if (rotated !== bmp) bmp.recycle()
            lm.detectAsync(BitmapImageBuilder(rotated).build(), nowMs)
        } finally {
            proxy.close()
        }
    }

    private fun handleResult(result: FaceLandmarkerResult, input: MPImage) {
        val w = input.width.toFloat().coerceAtLeast(1f)
        val h = input.height.toFloat().coerceAtLeast(1f)
        val tSec = SystemClock.uptimeMillis() / 1000.0
        val out = ArrayList<Pair<Vec3, Float?>>(result.faceLandmarks().size)
        for (face in result.faceLandmarks()) {
            if (face.size < 468) continue
            var minX = 1f; var maxX = 0f; var minY = 1f; var maxY = 0f
            for (pt in face) {
                if (pt.x() < minX) minX = pt.x(); if (pt.x() > maxX) maxX = pt.x()
                if (pt.y() < minY) minY = pt.y(); if (pt.y() > maxY) maxY = pt.y()
            }
            val box = FaceBox(minX, 1f - maxY, (maxX - minX).coerceAtLeast(0.01f), (maxY - minY).coerceAtLeast(0.01f))
            out += (CameraModel.faceToEyeLocal(box, w, h, 100f) to null)
        }
        onDetections(out, tSec)
    }

    private fun rotateAndMirror(src: Bitmap, deg: Float): Bitmap {
        rotMatrix.reset()
        rotMatrix.postRotate(deg)
        rotMatrix.postScale(-1f, 1f)
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, rotMatrix, false)
    }
}
