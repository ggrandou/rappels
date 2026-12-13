package net.grandou.rappels.recognize

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import net.grandou.rappels.BuildConfig
import org.json.JSONObject

/** The image recognition engine of this build (TinyCLIP with ONNX Runtime). Loading the model takes a while. */
fun newVisionEngine(context: Context): VisionEngine? = VisionModel(context)

/** The committed model (see assets/vision/version.json) and what runs it. */
fun visionEngineVersion(context: Context): String? = runCatching {
    val model = JSONObject(context.assets.open("vision/version.json").bufferedReader().use { it.readText() })
    "Modèle ${model.getString("name")}, version ${model.getString("revision").take(7)}\nONNX Runtime ${BuildConfig.ONNXRUNTIME_VERSION}"
}.getOrNull()

/**
 * Recognizes what a picture shows, among the icons of the library, with the image half of TinyCLIP running on
 * the phone (assets/vision, built by scripts/build_vision_model.py). Not thread-safe.
 */
private class VisionModel(context: Context) : VisionEngine {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val labels: List<String>
    private val prompts: FloatArray
    private val scale: Float

    init {
        val assets = context.assets
        val meta = JSONObject(assets.open("vision/labels.json").bufferedReader().use { it.readText() })
        val array = meta.getJSONArray("labels")
        labels = List(array.length()) { array.getString(it) }
        scale = meta.getDouble("scale").toFloat()
        val bytes = assets.open("vision/labels.bin").use { it.readBytes() }
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        prompts = FloatArray(floats.remaining()).also { floats.get(it) }
        session = env.createSession(assets.open("vision/image_encoder.onnx").use { it.readBytes() })
    }

    override fun recognize(picture: Bitmap): List<IconGuess> {
        val input = pixels(picture)
        OnnxTensor.createTensor(env, input, longArrayOf(1, 3, SIDE.toLong(), SIDE.toLong())).use { tensor ->
            session.run(mapOf("pixels" to tensor)).use { result ->
                val out = (result.get(0) as OnnxTensor).floatBuffer
                val embedding = FloatArray(out.remaining()).also { out.get(it) }
                return IconScores.rank(embedding, prompts, labels, scale)
            }
        }
    }

    /** The center square of the picture at the model's size, normalized, one color plane after the other. */
    private fun pixels(picture: Bitmap): FloatBuffer {
        val side = minOf(picture.width, picture.height)
        var square = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
        // Halve while far from the target: a single large reduction would alias
        while (square.width >= SIDE * 2) square = Bitmap.createScaledBitmap(square, square.width / 2, square.width / 2, true)
        val scaled = Bitmap.createScaledBitmap(square, SIDE, SIDE, true)
        val argb = IntArray(SIDE * SIDE)
        scaled.getPixels(argb, 0, SIDE, 0, 0, SIDE, SIDE)
        val buffer = ByteBuffer.allocateDirect(3 * SIDE * SIDE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (channel in 0..2) {
            val shift = 16 - 8 * channel
            for (p in argb) buffer.put((((p shr shift) and 0xFF) / 255f - MEAN[channel]) / STD[channel])
        }
        buffer.rewind()
        return buffer
    }

    override fun close() = session.close()

    private companion object {
        const val SIDE = 224
        val MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
        val STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)
    }
}
