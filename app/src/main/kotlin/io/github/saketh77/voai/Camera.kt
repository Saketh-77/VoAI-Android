// The rear camera: a live preview, a few frames when a reading is asked for, and the torch.
package io.github.saketh77.voai

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class Camera(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: androidx.camera.core.Camera? = null
    private val waiting = ConcurrentLinkedQueue<CompletableDeferred<Bitmap>>()
    // 16:9, as on iOS: the core's and the aim's limits were tried against that shape.
    private val wide = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
    private val preview = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(wide).build()).build()
    private val analysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            // Small stamped dates need the pixels.
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(wide)
                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build(),
        )
        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .also { analysis ->
            // A frame is turned into a picture only when one is asked for.
            analysis.setAnalyzer(worker) { image ->
                image.use {
                    if (waiting.isNotEmpty()) {
                        val picture = turned(it.toBitmap(), it.imageInfo.rotationDegrees)
                        while (true) (waiting.poll() ?: break).complete(picture)
                    }
                }
            }
        }

    /** False when the phone has no camera that opens. Permission is asked for before. */
    suspend fun start(owner: LifecycleOwner): Boolean {
        val found = provider ?: suspendCancellableCoroutine { done ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({ done.resume(runCatching { future.get() }.getOrNull()) }, ContextCompat.getMainExecutor(context))
        } ?: return false
        provider = found
        return runCatching {
            val back = found.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            found.unbindAll()
            camera = found.bindToLifecycle(owner, if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
        }.isSuccess
    }

    fun stop() {
        provider?.unbindAll()
        camera = null
    }

    fun show(surface: Preview.SurfaceProvider?) {
        preview.setSurfaceProvider(surface)
    }

    /** Up to `count` frames, a moment apart. Empty when the camera is not running. */
    suspend fun frames(count: Int = 5): List<Bitmap> {
        val frames = mutableListOf<Bitmap>()
        // The first frame can take a moment after the camera starts; a camera that gives none is not waited on for long.
        withTimeoutOrNull(2_500) {
            while (frames.size < count && camera != null) {
                val next = CompletableDeferred<Bitmap>()
                waiting.add(next)
                frames.add(next.await())
                delay(80)
            }
        }
        return frames
    }

    /** 1 is no zoom. Limited to what the camera allows, and to 2: past that the picture is too soft to read. */
    fun setZoom(factor: Double) {
        val camera = camera ?: return
        val range = camera.cameraInfo.zoomState.value
        val most = minOf(2f, range?.maxZoomRatio ?: 1f)
        camera.cameraControl.setZoomRatio(factor.toFloat().coerceIn(range?.minZoomRatio?.coerceAtMost(1f) ?: 1f, maxOf(1f, most)))
    }

    fun setTorch(on: Boolean) {
        camera?.takeIf { it.cameraInfo.hasFlashUnit() }?.cameraControl?.enableTorch(on)
    }
}
