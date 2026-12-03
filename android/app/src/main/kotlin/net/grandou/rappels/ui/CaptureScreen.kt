package net.grandou.rappels.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import net.grandou.rappels.R
import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.recognize.AutoCapture
import net.grandou.rappels.recognize.BarcodeReader
import net.grandou.rappels.recognize.GrayImage
import net.grandou.rappels.recognize.PhotoRecognizer
import net.grandou.rappels.recognize.Recognition
import net.grandou.rappels.recognize.ScannedCode

private const val MAX_SIDE = 1600

/** A photo taken and read: the (upright) picture, its words and what was recognized. Kept in memory only. */
class Shot(val picture: Bitmap, val words: List<OcrWord>, val recognition: Recognition)

/**
 * Live camera that takes the photo by itself as soon as a code, the image recognition or the OCR finds something
 * (see [AutoCapture]); a shutter button remains for the rest. Nothing is written to disk.
 */
@Composable
fun CaptureScreen(onShot: (Shot) -> Unit, onFailure: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val shot by rememberUpdatedState(onShot)
    val failure by rememberUpdatedState(onFailure)
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    val session = remember { CaptureSession(context.applicationContext) }
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }

    session.onTaking = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); taking = true }
    session.onShot = { shot(it) }
    session.onFailure = { failure(it) }

    LaunchedEffect(owner) {
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            session.analysis.setAnalyzer(session.frames, session::analyze)
            provider.unbindAll()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, session.analysis, session.capture)
            session.provider = provider
        } catch (e: Exception) {
            Log.e(PhotoRecognizer.TAG, "camera failed", e)
            failure("La caméra n'a pas pu démarrer.")
        }
    }
    DisposableEffect(Unit) { onDispose { camera = null; session.close() } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Annuler") }
            Text("Photographier", style = MaterialTheme.typography.titleMedium)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { view },
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "Aperçu de la caméra" },
            )
            if (taking) CircularProgressIndicator(Modifier.size(48.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (taking) "Analyse de la photo…"
                else "Visez l'objet, sa boîte ou son code. La photo se prend seule dès que quelque chose est reconnu.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    OutlinedButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                        Text(if (torch) "Éteindre" else "Lampe")
                    }
                }
                Button(onClick = { session.take(Recognition()) }, enabled = camera != null && !taking, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_camera), contentDescription = null, Modifier.size(18.dp))
                    Text("  Prendre la photo")
                }
            }
        }
    }
}

/**
 * The work behind one opening of the camera. Frames are read for codes on [frames]; image recognition and OCR,
 * much slower, run on [slow] on the latest frame only. Results and decisions come back to the main thread.
 */
private class CaptureSession(private val context: android.content.Context) {
    val frames = Executors.newSingleThreadExecutor()
    private val slow = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val barcodes = BarcodeReader()
    private val recognizer = PhotoRecognizer(context)
    private val auto = AutoCapture()
    private val busy = AtomicBoolean(false)
    private val taken = AtomicBoolean(false)
    @Volatile private var closed = false
    private var firstFrame = 0L

    var provider: ProcessCameraProvider? = null
    var onTaking: () -> kotlin.Unit = {}
    var onShot: (Shot) -> kotlin.Unit = {}
    var onFailure: (String) -> kotlin.Unit = {}

    val analysis: ImageAnalysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build(),
        )
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
    val capture: ImageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()

    /** On [frames]. */
    fun analyze(image: ImageProxy) {
        image.use {
            if (closed || taken.get()) return
            if (firstFrame == 0L) firstFrame = SystemClock.elapsedRealtime()
            val since = SystemClock.elapsedRealtime() - firstFrame
            val plane = image.planes[0]
            val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
            val code = try {
                barcodes.read(GrayImage.of(bytes, plane.rowStride, image.width, image.height))
            } catch (e: RuntimeException) { null }
            if (code != null) {
                main.post { if (auto.onCode()) take(Recognition(code = code)) }
                return
            }
            if (!busy.compareAndSet(false, true)) return
            val picture = try { upright(image) } catch (e: Exception) { busy.set(false); return }
            slow.execute { look(picture, since) }
        }
    }

    /** On [slow]: image recognition first (fast), then the OCR. */
    private fun look(picture: Bitmap, since: Long) {
        try {
            if (closed || taken.get()) return
            val icons = recognizer.icons(picture)
            main.post { if (auto.onIcons(icons, since)) take(Recognition(icons = icons)) }
            if (closed || taken.get()) return
            val words = recognizer.words(picture)
            val sure = BoxGuess.name(words, BoxGuess.SURE_NAME_CONFIDENCE)?.takeIf { it.length >= 4 }
            main.post { if (auto.onText(sure, since)) take(PhotoRecognizer.recognition(null, icons, words)) }
        } finally {
            picture.recycle()
            busy.set(false)
        }
    }

    /** Takes the photo, once; [seen] is what the preview had found. Main thread. */
    fun take(seen: Recognition) {
        if (closed || !taken.compareAndSet(false, true)) return
        onTaking()
        // Called back on the main thread: it is never shut down, and sees [closed] without a race
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                if (closed) return image.close()
                slow.execute {
                    val picture = try { image.use { upright(it) } } catch (e: Throwable) { return@execute failed(e) }
                    read(picture, seen)
                }
            }

            override fun onError(exception: ImageCaptureException) = failed(exception)
        })
    }

    /** On [slow]: everything is read again on the photo, which is sharper than the preview. */
    private fun read(picture: Bitmap, seen: Recognition) {
        val code = seen.code ?: readCode(picture)
        val icons = recognizer.icons(picture)
        val words = recognizer.words(picture)
        val found = PhotoRecognizer.recognition(code, icons, words).completedBy(seen)
        main.post { if (closed) picture.recycle() else onShot(Shot(picture, words, found)) }
    }

    private fun readCode(picture: Bitmap): ScannedCode? {
        val argb = IntArray(picture.width * picture.height)
        picture.getPixels(argb, 0, picture.width, 0, 0, picture.width, picture.height)
        // Green is a good enough luminance
        val gray = ByteArray(argb.size) { (argb[it] shr 8).toByte() }
        return try { BarcodeReader().read(GrayImage(gray, picture.width, picture.height)) } catch (e: RuntimeException) { null }
    }

    private fun failed(e: Throwable) {
        Log.e(PhotoRecognizer.TAG, "capture failed", e)
        main.post { if (!closed) onFailure("La photo n'a pas pu être prise.") }
    }

    /** The frame as a bitmap, reduced and turned the way the user sees it. */
    private fun upright(image: ImageProxy): Bitmap {
        val raw = image.toBitmap()
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(raw.width, raw.height))
        val matrix = Matrix().apply { postScale(scale, scale); postRotate(image.imageInfo.rotationDegrees.toFloat()) }
        val result = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (result !== raw) raw.recycle()
        return result
    }

    fun close() {
        closed = true
        analysis.clearAnalyzer()
        provider?.unbindAll() // gives the camera back at once (indicator and battery)
        // The engines are freed after the work in progress, on their own thread
        frames.execute { slow.execute { recognizer.close() }; slow.shutdown() }
        frames.shutdown()
    }
}
