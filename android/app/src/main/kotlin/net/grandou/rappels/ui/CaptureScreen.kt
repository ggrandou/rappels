package net.grandou.rappels.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.R
import net.grandou.rappels.recognize.Area
import net.grandou.rappels.recognize.CodeConfirmation
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.recognize.CodeEngine
import net.grandou.rappels.recognize.Engine
import net.grandou.rappels.recognize.newCodeEngine
import net.grandou.rappels.recognize.IconGuess
import net.grandou.rappels.recognize.GrayImage
import net.grandou.rappels.recognize.PhotoRecognizer
import net.grandou.rappels.recognize.Product
import net.grandou.rappels.recognize.newProductEngine
import net.grandou.rappels.recognize.Recognition
import net.grandou.rappels.recognize.ScannedCode

private const val MAX_SIDE = 1600

/** A photo taken and read: the (upright) picture, its words and what was recognized. Kept in memory only. */
class Shot(
    val picture: Bitmap, val words: List<OcrWord>, val recognition: Recognition, val suggestions: List<Product> = emptyList(),
)

/** What the live camera reports, on the main thread. */
sealed interface Sight {
    data class Code(val code: ScannedCode, val product: Product?) : Sight
    data class Icons(val icons: List<IconGuess>) : Sight
    /** The picture about to be read, before anything is known of it. */
    class Picture(val frame: Shot) : Sight
    /** The words of one picture, with that picture and the products of the database they may name. */
    class Words(val frame: Shot) : Sight
}

/**
 * Live camera reading codes, image and text continuously ([onSight]): recognizing something never stops it.
 * The camera button over it takes a sharper photo, completed with what was [seen] ([onShot]). Nothing is written
 * to disk. The camera is only held while this is shown.
 */
@Composable
fun LiveCamera(
    engines: Set<Engine>, torch: Boolean, onTorch: () -> Unit, seen: () -> Recognition, refused: () -> Set<String>,
    onSight: (Sight) -> Unit, onShot: (Shot) -> Unit,
    onFailure: (String) -> Unit, modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val sight by rememberUpdatedState(onSight)
    val shot by rememberUpdatedState(onShot)
    val failure by rememberUpdatedState(onFailure)
    var camera by remember { mutableStateOf<Camera?>(null) }
    val marks = rememberDetectionMarks()
    var taking by remember { mutableStateOf(false) }
    val session = remember { CaptureSession(context.applicationContext, engines) }
    // A TextureView, which follows the scrolling of the page (the default SurfaceView may not)
    val view = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }

    session.onSight = { sight(it) }
    session.onMarks = { marks.show(it) }
    session.onNewCode = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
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
    LaunchedEffect(camera, torch) { camera?.cameraControl?.enableTorch(torch) }
    DisposableEffect(Unit) { onDispose { camera = null; session.close() } }

    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Aperçu de la caméra" },
        )
        DetectionOverlay(marks, seen, Modifier.fillMaxSize())
        if (taking) CircularProgressIndicator(Modifier.size(48.dp))
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            FilledTonalIconButton(onClick = onTorch, Modifier.align(Alignment.BottomStart).padding(12.dp).size(56.dp)) {
                // The drawing says what touching does, as the label
                Icon(
                    painterResource(if (torch) R.drawable.ic_torch_off else R.drawable.ic_torch),
                    contentDescription = if (torch) "Éteindre la lampe" else "Allumer la lampe",
                )
            }
        }
        CameraButton("Prendre la photo", enabled = camera != null && !taking, Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
            taking = true
            session.take(seen(), refused())
        }
    }
}

/** The round camera button over the picture: takes the photo when live, brings the live camera back afterwards. */
@Composable
fun CameraButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledIconButton(onClick = onClick, modifier.size(56.dp), enabled = enabled) {
        Icon(painterResource(R.drawable.ic_camera), contentDescription = label)
    }
}

/**
 * The work behind one opening of the camera. Frames are read for codes on [frames]; image recognition and OCR,
 * much slower, run on [slow] on the latest frame only. What is found comes back to the main thread.
 */
private class CaptureSession(private val context: android.content.Context, engines: Set<Engine>) {
    val frames = Executors.newSingleThreadExecutor()
    private val slow = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    // One reader per thread: [frames] for the preview, [slow] for the photo
    private val barcodes = if (Engine.BARCODE in engines) newCodeEngine() else null
    private val photoBarcodes = if (Engine.BARCODE in engines) newCodeEngine() else null
    private val products = if (Engine.DRUGS in engines) newProductEngine(context) else null
    private val confirmation = CodeConfirmation()
    private val recognizer = PhotoRecognizer(context, engines)
    private val busy = AtomicBoolean(false)
    private val taken = AtomicBoolean(false)
    @Volatile private var closed = false
    private var lastCode: ScannedCode? = null

    var provider: ProcessCameraProvider? = null
    var onSight: (Sight) -> kotlin.Unit = {}
    var onNewCode: () -> kotlin.Unit = {}
    var onMarks: (Marks) -> kotlin.Unit = {}
    var onShot: (Shot) -> kotlin.Unit = {}
    var onFailure: (String) -> kotlin.Unit = {}

    private fun report(sight: Sight) = main.post { if (!closed && !taken.get()) onSight(sight) }

    private fun show(marks: Marks) = main.post { if (!closed && !taken.get()) onMarks(marks) }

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
            barcodes?.let { readLive(image, it) }
            if (!busy.compareAndSet(false, true)) return
            val picture = try { upright(image) } catch (e: Exception) { busy.set(false); return }
            slow.execute { look(picture) }
        }
    }

    /** On [frames]. */
    private fun readLive(image: ImageProxy, reader: CodeEngine) {
        val plane = image.planes[0]
        val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
        val read = try {
            reader.read(GrayImage.of(bytes, plane.rowStride, image.width, image.height))
        } catch (e: RuntimeException) { null }
        if (BuildConfig.DEBUG && read != null) Log.d(PhotoRecognizer.TAG, "code ${read.code}")
        val code = confirmation.confirm(read?.code)
        if (code != null && read != null) {
            val turns = image.imageInfo.rotationDegrees / 90
            val sideways = turns % 2 != 0
            val aspect = if (sideways) image.height / image.width.toFloat() else image.width / image.height.toFloat()
            show(Marks.Code(code, read.area.turned(turns), aspect))
        }
        if (code != null && code != lastCode) {
            lastCode = code
            main.post { if (!closed) onNewCode() }
            report(Sight.Code(code, find(code)))
        }
    }

    /** On [slow]: image recognition first (fast), then the OCR. */
    private fun look(picture: Bitmap) {
        try {
            if (closed || taken.get()) return
            // At once: the user may stop the camera before the slow readers are done, and needs a picture then
            report(Sight.Picture(Shot(picture, emptyList(), Recognition())))
            val aspect = picture.width / picture.height.toFloat()
            val icons = recognizer.icons(picture)
            report(Sight.Icons(icons))
            show(Marks.Thing(icons, Area.centerSquare(picture.width, picture.height), aspect))
            if (closed || taken.get()) return
            val words = recognizer.words(picture)
            show(Marks.Text(words, picture.width, picture.height))
            // The picture is handed over with its words: it may become the frozen one
            report(Sight.Words(Shot(picture, words, PhotoRecognizer.recognition(null, emptyList(), words), match(words))))
        } finally {
            busy.set(false)
        }
    }

    /** Takes the photo, once; [seen] is what the preview had found. Main thread. */
    fun take(seen: Recognition, refused: Set<String>) {
        if (closed || !taken.compareAndSet(false, true)) return
        // Called back on the main thread: it is never shut down, and sees [closed] without a race
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                if (closed) return image.close()
                slow.execute {
                    val picture = try { image.use { upright(it) } } catch (e: Throwable) { return@execute failed(e) }
                    read(picture, seen, refused)
                }
            }

            override fun onError(exception: ImageCaptureException) = failed(exception)
        })
    }

    /** On [slow]: everything is read again on the photo, which is sharper than the preview. */
    private fun read(picture: Bitmap, seen: Recognition, refused: Set<String>) {
        val code = seen.code ?: photoBarcodes?.let { reader ->
            confirmation.confirmStill(readCode(picture, reader)) { readReduced(picture, reader) }
        }?.takeIf { it.value !in refused }
        val product = if (seen.code != null) seen.product else code?.let(::find)
        val icons = recognizer.icons(picture)
        val words = recognizer.words(picture)
        val found = PhotoRecognizer.recognition(code, icons, words, product).completedBy(seen)
        val suggestions = if (found.product == null) match(words) else emptyList()
        main.post { if (closed) picture.recycle() else onShot(Shot(picture, words, found, suggestions)) }
    }

    private fun find(code: ScannedCode): Product? = try {
        products?.find(code).also { if (BuildConfig.DEBUG && products != null) Log.d(PhotoRecognizer.TAG, "database: $it") }
    } catch (e: Exception) {
        Log.e(PhotoRecognizer.TAG, "database failed", e)
        null
    }

    private fun match(words: List<OcrWord>): List<Product> = try {
        products?.match(words).orEmpty()
            .also { if (BuildConfig.DEBUG && it.isNotEmpty()) Log.d(PhotoRecognizer.TAG, "database: ${it.size} matches") }
    } catch (e: Exception) {
        Log.e(PhotoRecognizer.TAG, "database failed", e)
        emptyList()
    }

    /** The same picture, sampled differently: a code misread from busy pixels hardly survives it. */
    private fun readReduced(picture: Bitmap, reader: CodeEngine): ScannedCode? {
        val reduced = Bitmap.createScaledBitmap(picture, picture.width * 3 / 4, picture.height * 3 / 4, true)
        return readCode(reduced, reader).also { if (reduced !== picture) reduced.recycle() }
    }

    private fun readCode(picture: Bitmap, reader: CodeEngine): ScannedCode? {
        val argb = IntArray(picture.width * picture.height)
        picture.getPixels(argb, 0, picture.width, 0, 0, picture.width, picture.height)
        // Green is a good enough luminance
        val gray = ByteArray(argb.size) { (argb[it] shr 8).toByte() }
        return try { reader.read(GrayImage(gray, picture.width, picture.height))?.code } catch (e: RuntimeException) { null }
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
