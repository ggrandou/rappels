package net.grandou.rappels.recognize

import java.io.File
import net.grandou.rappels.BuildConfig
import net.grandou.rappels.ui.findItemIcon
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class VisionAssetsTest {
    @Test fun everyRecognizedKeyIsAnIconOfTheLibrary() {
        assumeTrue(BuildConfig.ENGINE_VISION) // the model is only generated then
        val meta = JSONObject(File("build/generated/vision/assets/vision/labels.json").readText())
        val labels = meta.getJSONArray("labels")
        for (i in 0 until labels.length()) labels.getString(i).takeIf { it.isNotEmpty() }?.let { assertNotNull(it, findItemIcon(it)) }
        assertEquals(labels.length() * meta.getInt("size") * 4L, File("build/generated/vision/assets/vision/labels.bin").length())
    }
}
