package net.grandou.rappels.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.grandou.rappels.ocr.BoxGuess
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.recognize.Area
import net.grandou.rappels.recognize.IconGuess
import net.grandou.rappels.recognize.Recognition
import net.grandou.rappels.recognize.ScannedCode

/** What one engine has just seen on a picture of ratio [aspect] (width / height), and where. */
sealed class Marks(val aspect: Float) {
    class Code(val code: ScannedCode, val area: Area, aspect: Float) : Marks(aspect)

    /** Image recognition says what the picture shows, not where: [area] is what it looked at. */
    class Thing(val icons: List<IconGuess>, val area: Area, aspect: Float) : Marks(aspect)

    /** [words] in the pixels of a picture of [width] x [height]. */
    class Text(val words: List<OcrWord>, val width: Int, val height: Int) : Marks(width / height.toFloat()) {
        fun area(of: List<OcrWord>) = Area.of(
            of.minOf { it.left }.toFloat(), of.minOf { it.top }.toFloat(),
            of.maxOf { it.right }.toFloat(), of.maxOf { it.bottom }.toFloat(), width, height,
        )
    }
}

/** The latest marks of each engine. */
@Stable
class DetectionMarks {
    var code by mutableStateOf<Marks.Code?>(null)
    var thing by mutableStateOf<Marks.Thing?>(null)
    var text by mutableStateOf<Marks.Text?>(null)

    fun show(marks: Marks) = when (marks) {
        is Marks.Code -> code = marks
        is Marks.Thing -> thing = marks
        is Marks.Text -> text = marks
    }
}

// Codes are read on every picture, the others far less often: a frame goes once its engine stops confirming it
private const val CODE_LIFETIME = 700L
private const val SLOW_LIFETIME = 4000L

@Composable
fun rememberDetectionMarks(): DetectionMarks {
    val marks = remember { DetectionMarks() }
    LaunchedEffect(marks.code) { delay(CODE_LIFETIME); marks.code = null }
    LaunchedEffect(marks.thing) { delay(SLOW_LIFETIME); marks.thing = null }
    LaunchedEffect(marks.text) { delay(SLOW_LIFETIME); marks.text = null }
    return marks
}

/**
 * Frames over the live picture, shown whole and centered in this area. Every frame but those of single words is
 * labelled, so that none is told apart by its color alone. Once a database has identified the item ([seen]), only
 * the code stays framed.
 */
@Composable
fun DetectionOverlay(marks: DetectionMarks, seen: () -> Recognition, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.clipToBounds()) {
        val found = seen()
        if (found.product == null) {
            marks.thing?.let { thing ->
                val best = thing.icons.maxByOrNull { it.score }?.let { findItemIcon(it.key) }
                if (best != null) {
                    val rect = place(thing.area, thing.aspect)
                    corners(rect)
                    label(measurer, best.label, rect, inside = true)
                }
            }
            marks.text?.let { text ->
                text.words.filter { it.confidence >= 60f }.forEach { word ->
                    frame(place(text.area(listOf(word)), text.aspect), Color.White, 1.dp.toPx())
                }
                // Framed as the name only when it is what the field below holds
                val name = BoxGuess.nameWords(text.words)
                if (name.isNotEmpty() && name.joinToString(" ") { it.text }.equals(found.name, ignoreCase = true)) {
                    val rect = place(text.area(name), text.aspect).inflate(3.dp.toPx())
                    frame(rect, IconColors.Amber, 2.5.dp.toPx())
                    label(measurer, "Nom", rect)
                }
            }
        }
        marks.code?.let { mark ->
            val rect = place(mark.area, mark.aspect)
            frame(rect, IconColors.Amber, 3.dp.toPx())
            label(measurer, found.product?.name?.takeIf { mark.code == found.code } ?: "Code", rect)
        }
    }
}

/** [area] of a picture of ratio [aspect], once that picture is fitted and centered here. */
private fun DrawScope.place(area: Area, aspect: Float): Rect {
    val width = minOf(size.width, size.height * aspect)
    val height = width / aspect
    val x = (size.width - width) / 2
    val y = (size.height - height) / 2
    return Rect(x + area.left * width, y + area.top * height, x + area.right * width, y + area.bottom * height)
}

/** A line over a dark one, to stand out on any picture. */
private fun DrawScope.frame(rect: Rect, color: Color, line: Float) {
    drawRect(Color.Black.copy(alpha = 0.6f), rect.topLeft, rect.size, style = Stroke(line + 2.dp.toPx()))
    drawRect(color, rect.topLeft, rect.size, style = Stroke(line))
}

private fun DrawScope.corners(rect: Rect) {
    val length = minOf(rect.width, rect.height) * 0.12f
    val line = 2.5.dp.toPx()
    listOf(rect.topLeft to Offset(1f, 1f), rect.topRight to Offset(-1f, 1f), rect.bottomLeft to Offset(1f, -1f),
        rect.bottomRight to Offset(-1f, -1f)).forEach { (corner, toward) ->
        listOf(Offset(corner.x + toward.x * length, corner.y), Offset(corner.x, corner.y + toward.y * length)).forEach { end ->
            drawLine(Color.Black.copy(alpha = 0.6f), corner, end, line + 2.dp.toPx())
            drawLine(Color.White, corner, end, line)
        }
    }
}

/** White on dark, above the frame, or inside its top when asked or when there is no room above. */
private fun DrawScope.label(measurer: TextMeasurer, text: String, rect: Rect, inside: Boolean = false) {
    val padding = 4.dp.toPx()
    val layout = measurer.measure(
        text, TextStyle(color = Color.White, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = (size.width - 2 * padding).toInt().coerceAtLeast(0)),
    )
    val box = Size(layout.size.width + 2 * padding, layout.size.height + 2 * padding)
    val x = rect.left.coerceIn(0f, (size.width - box.width).coerceAtLeast(0f))
    val above = rect.top - box.height
    val y = (if (inside || above < 0) rect.top + padding else above).coerceIn(0f, (size.height - box.height).coerceAtLeast(0f))
    drawRect(Color.Black.copy(alpha = 0.7f), Offset(x, y), box)
    drawText(layout, topLeft = Offset(x + padding, y + padding))
}
