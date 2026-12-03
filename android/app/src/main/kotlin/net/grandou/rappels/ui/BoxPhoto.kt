package net.grandou.rappels.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlin.math.min
import kotlin.math.roundToInt
import net.grandou.rappels.R
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.ocr.PackQuantity
import net.grandou.rappels.recognize.ScannedCode

/** What the user kept of a photo, to fill the new item's form. Null fields leave the form as it is. */
class PhotoFill(val name: String?, val icon: String?, val quantity: PackQuantity?, val code: ScannedCode?)

/**
 * "Ajouter avec une photo": the camera takes the picture by itself when it recognizes something ([CaptureScreen]),
 * then the user confirms what was found, takes another photo or gives up. Everything stays on the phone and the
 * picture only lives in memory.
 */
@Composable
fun PhotoFillButton(onFill: (PhotoFill) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var shot by remember { mutableStateOf<Shot?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        open = granted
        refused = !granted
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                message = null
                refused = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open = true
                else permission.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.ic_camera), contentDescription = null, Modifier.size(18.dp))
            Text("  Ajouter avec une photo")
        }
        Text(
            "De l'objet, de sa boîte ou de son code-barres. La photo reste sur le téléphone et n'est pas conservée.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (refused) {
            Text("Sans accès à la caméra, saisissez le nom ci-dessous.", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }) { Text("Ouvrir les réglages de l'application") }
        }
    }

    if (open) {
        val close = { open = false; shot = null }
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                val current = shot
                if (current == null) {
                    CaptureScreen(onShot = { shot = it }, onFailure = { message = it; close() }, onClose = close)
                } else {
                    // Not recycled by hand: the picture may still be drawn while the screen goes away
                    ReviewScreen(current, onUse = { onFill(it); close() }, onRetake = { shot = null }, onCancel = close)
                }
            }
        }
    }
}

/** What the photo gave, each part editable or removable, then "Utiliser", "Reprendre" or "Annuler". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewScreen(shot: Shot, onUse: (PhotoFill) -> Unit, onRetake: () -> Unit, onCancel: () -> Unit) {
    val found = shot.recognition
    var name by remember(shot) { mutableStateOf(found.name ?: "") }
    var icon by remember(shot) { mutableStateOf(found.chosenIcon) }
    var keepQuantity by remember(shot) { mutableStateOf(found.quantity != null) }
    var picking by remember(shot) { mutableStateOf(false) }
    val image = remember(shot) { shot.picture.asImageBitmap() }

    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Annuler") }
            Text(if (found.isEmpty) "Rien de reconnu" else "Voici ce qui a été reconnu", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(image, contentDescription = "Photo prise", Modifier.fillMaxWidth().height(220.dp))
            if (found.isEmpty) Text("Reprenez la photo de plus près et bien éclairée, ou annulez pour saisir à la main.")
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nom") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (shot.words.isNotEmpty()) {
                OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Text("Choisir les mots sur la photo") }
            }
            if (found.offeredIcons.isNotEmpty()) {
                Column {
                    Text("Icône proposée", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        found.offeredIcons.mapNotNull(::findItemIcon).forEach { i ->
                            FilterChip(
                                selected = icon == i.key, onClick = { icon = if (icon == i.key) null else i.key },
                                label = { Text(i.label) },
                                leadingIcon = { Icon(painterResource(i.res), contentDescription = null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            }
            found.quantity?.let { q ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(keepQuantity, role = Role.Checkbox) { keepQuantity = it },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(keepQuantity, null)
                    Text("Quantité par lot : ${q.amount} (unité : ${q.unit})")
                }
            }
            found.code?.let { c ->
                Text(
                    "${if (c.twoDimensional) "Code 2D" else "Code-barres"} lu : ${c.value.take(80)}\n" +
                        "Il sera gardé avec ce rappel. Aucune base ne permet encore de retrouver le produit.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onUse(PhotoFill(name.trim().ifEmpty { null }, icon, found.quantity.takeIf { keepQuantity }, found.code))
                },
                enabled = name.isNotBlank() || icon != null || (keepQuantity && found.quantity != null) || found.code != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Utiliser") }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onRetake, Modifier.weight(1f)) { Text("Reprendre") }
                OutlinedButton(onClick = onCancel, Modifier.weight(1f)) { Text("Annuler") }
            }
        }
    }

    if (picking) WordPicker(shot, onDone = { name = it; picking = false }, onCancel = { picking = false })
}

/** Full-screen photo with a frame on each word; touching words builds the name in the order touched. */
@Composable
private fun WordPicker(shot: Shot, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var selection by remember { mutableStateOf(emptyList<Int>()) }
    val name = selection.joinToString(" ") { shot.words[it].text }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCancel) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Fermer") }
                    Text("Touchez les mots du nom", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    name.ifEmpty { "Pincez pour zoomer sur un petit texte." },
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (name.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                PhotoWords(
                    shot, selection, Modifier.weight(1f).fillMaxWidth(),
                    onToggle = { i -> selection = if (i in selection) selection - i else selection + i },
                )
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { selection = emptyList() }, enabled = selection.isNotEmpty()) { Text("Effacer") }
                    Button(onClick = { onDone(name) }, enabled = selection.isNotEmpty(), modifier = Modifier.weight(1f)) {
                        Text("Utiliser ce nom")
                    }
                }
            }
        }
    }
}

/** The photo, fitted in its area, that can be zoomed and moved, with a touchable frame on each word. */
@Composable
private fun PhotoWords(shot: Shot, selection: List<Int>, modifier: Modifier, onToggle: (Int) -> Unit) {
    val image = remember(shot) { shot.picture.asImageBitmap() }
    val words = shot.words
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    // Photo fitted and centered in the area, before the user's zoom and pan
    val fit = if (area == IntSize.Zero) 1f else min(area.width / image.width.toFloat(), area.height / image.height.toFloat())
    val base = Offset((area.width - image.width * fit) / 2f, (area.height - image.height * fit) / 2f)
    val center = Offset(area.width / 2f, area.height / 2f)

    Canvas(
        modifier.clipToBounds().onSizeChanged { area = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panDelta, zoomDelta, _ ->
                    val z = (zoom * zoomDelta).coerceIn(1f, 6f)
                    // Zoom around the fingers: keep the photo point under them where it is
                    pan = if (z == 1f) Offset.Zero else centroid - center - (centroid - center - pan) * (z / zoom) + panDelta
                    zoom = z
                }
            }
            .pointerInput(words) {
                detectTapGestures { tap ->
                    val photoPoint = ((tap - center - pan) / zoom + center - base) / fit
                    val slop = 8.dp.toPx() / (zoom * fit)
                    val hit = words.withIndex()
                        .filter { (_, w) ->
                            photoPoint.x in (w.left - slop)..(w.right + slop) && photoPoint.y in (w.top - slop)..(w.bottom + slop)
                        }
                        .minByOrNull { (_, w) -> w.width.toLong() * w.height }
                    if (hit != null) onToggle(hit.index)
                }
            },
    ) {
        withTransform({
            translate(pan.x, pan.y)
            scale(zoom, zoom, pivot = center)
        }) {
            drawImage(
                image, dstOffset = IntOffset(base.x.roundToInt(), base.y.roundToInt()),
                dstSize = IntSize((image.width * fit).roundToInt(), (image.height * fit).roundToInt()),
            )
            val line = 1.5.dp.toPx() / zoom
            words.forEachIndexed { i, w -> w.frame(base, fit).let { (topLeft, size) ->
                val order = selection.indexOf(i)
                if (order >= 0) {
                    drawRect(primary.copy(alpha = 0.45f), topLeft, size, style = Fill)
                    drawRect(primary, topLeft, size, style = Stroke(line * 2))
                    // Number of the word in the name, so the order is readable without color
                    val badge = 11.dp.toPx() / zoom
                    drawCircle(primary, badge, topLeft)
                    val label = measurer.measure("${order + 1}", TextStyle(color = onPrimary, fontSize = (13f / zoom).sp))
                    drawText(label, topLeft = topLeft - Offset(label.size.width / 2f, label.size.height / 2f))
                } else {
                    drawRect(primary.copy(alpha = 0.18f), topLeft, size, style = Fill)
                    drawRect(primary.copy(alpha = if (w.confidence >= 60f) 0.9f else 0.45f), topLeft, size, style = Stroke(line))
                }
            } }
        }
    }
}

private fun OcrWord.frame(base: Offset, fit: Float): Pair<Offset, Size> =
    Offset(base.x + left * fit, base.y + top * fit) to Size(width * fit, height * fit)
