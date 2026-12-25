package net.grandou.rappels.ui

import androidx.compose.material3.AlertDialog
import android.app.Activity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import net.grandou.rappels.lists.ReminderList
import net.grandou.rappels.lists.ReminderMatch
import net.grandou.rappels.lists.reminderLists
import net.grandou.rappels.Settings as AppSettings
import net.grandou.rappels.recognize.Engine
import net.grandou.rappels.ocr.OcrWord
import net.grandou.rappels.ocr.PackQuantity
import net.grandou.rappels.recognize.LiveFindings
import net.grandou.rappels.recognize.Product
import net.grandou.rappels.recognize.ScannedCode


/** What the user kept of a photo, to fill the new item's form. Null fields leave the form as it is. */
class PhotoFill(
    val name: String?, val icon: String?, val quantity: PackQuantity?, val code: ScannedCode?,
    /** The drug database identified the item: everything is a priori known. */
    val fromDatabase: Boolean = false,
)

/**
 * Whether adding from a photo can work: an engine reads pictures and there is a rear camera, the only one used
 * (FEATURE_CAMERA is that one). Otherwise only manual entry is shown.
 */
fun photoOffered(context: Context, engines: Set<Engine>): Boolean =
    Engine.readingPictures(engines).isNotEmpty() && context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)

/**
 * "Ajouter automatiquement avec la caméra": opens [PhotoScreen] once the camera is allowed. Everything stays on the phone and
 * the picture only lives in memory.
 */
@Composable
fun PhotoFillButton(onList: (ReminderList) -> Unit, onFill: (PhotoFill) -> Unit) {
    val context = LocalContext.current
    val session: PhotoSession = viewModel()
    var message by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf(false) }
    // Refused for good: Android no longer asks, so the button would seem to do nothing
    var blocked by rememberSaveable { mutableStateOf(false) }
    val openSettings = {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
    // Read when the form opens: "Plus" > "Avancé" cannot be reached from it
    val engines = remember { Engine.active(AppSettings(context).disabledEngines) }
    if (!photoOffered(context, engines)) return

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) session.start()
        refused = !granted
        blocked = !granted && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                message = null
                refused = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) session.start()
                else permission.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            Icon(painterResource(R.drawable.ic_camera), contentDescription = null, Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text("Ajouter automatiquement avec la caméra", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        Text(
            "De l'objet, de sa boîte ou de son code-barres. La photo reste sur le téléphone et n'est pas conservée.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (refused) {
            Text("Sans accès à la caméra, saisissez le nom ci-dessous.", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = openSettings) { Text("Ouvrir les réglages de l'application") }
        }
    }

    if (blocked) {
        AlertDialog(
            onDismissRequest = { blocked = false },
            title = { Text("Accès à la caméra refusé") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pour ajouter avec la caméra, autorisez-la dans les réglages de l'application.")
                    Button(onClick = { blocked = false; openSettings() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(painterResource(R.drawable.ic_more_permissions), contentDescription = null, Modifier.size(20.dp))
                        Text("Ouvrir les réglages", Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = { CancelButton { blocked = false } },
        )
    }

    if (session.open) {
        val close = session::close
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                PhotoScreen(session, engines, onList = { close(); onList(it) }, onUse = { onFill(it); close() }, onFailure = { message = it; close() }, onCancel = close)
            }
        }
    }
}

/**
 * One screen for the camera and what it gives. The camera on top reads continuously and fills the name and the
 * proposed icons below; only the user stops it (camera button, icon, name, quantity, words), and the camera button
 * brings it back for a new try, which keeps nothing of the previous one but the name the user gave.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoScreen(
    state: PhotoSession, engines: Set<Engine>, onList: (ReminderList) -> Unit, onUse: (PhotoFill) -> Unit, onFailure: (String) -> Unit, onCancel: () -> Unit,
) {
    var live by state::live
    var findings by state::findings
    var frame by state::frame
    var torch by state::torch
    var typedName by state::typedName
    var pickedName by state::pickedName
    var iconTouched by state::iconTouched
    var touchedIcon by state::touchedIcon
    var keepQuantity by state::keepQuantity
    var picking by state::picking
    val focus = LocalFocusManager.current
    val lists = remember { if (Engine.LISTS in engines) reminderLists() else emptyList() }

    val found = findings.found
    val name = typedName ?: found.bestName ?: ""
    val icon = if (iconTouched) touchedIcon else found.chosenIcon
    // The user's icon stays offered even when the recognition no longer proposes it
    val icons = (found.offeredIcons + listOfNotNull(touchedIcon)).distinct()

    // By what is typed, or else by the words read on the picture
    val searched = searchProducts(typedName?.takeIf { Engine.DRUGS in engines && it != pickedName })
    val suggestions = when {
        typedName != null -> searched
        found.product == null -> findings.suggestions
        else -> emptyList()
    }

    fun pick(product: Product) {
        focus.clearFocus()
        findings = findings.picked(product)
        typedName = product.name
        pickedName = product.name
        iconTouched = false
        touchedIcon = null
        keepQuantity = true
        live = false
    }

    fun relaunch() {
        focus.clearFocus()
        // A new try: nothing of the previous one stays, but the name the user gave
        findings = LiveFindings()
        frame = null
        if (typedName?.isBlank() == true) typedName = null
        iconTouched = false
        touchedIcon = null
        keepQuantity = true
        live = true
    }

    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Fermer") }
            Text("Ajouter avec la caméra", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val window = LocalConfiguration.current.screenHeightDp
            val area = Modifier.fillMaxWidth().height(minOf(340, window / 2).dp).background(Color.Black)
            if (live) {
                LiveCamera(
                    engines, torch, { torch = !torch }, seen = { findings.found }, refused = { findings.refused },
                    onSight = { sight ->
                        if (live) when (sight) {
                            is Sight.Code -> findings = findings.withCode(sight.code, sight.product)
                            is Sight.Icons -> findings = findings.withIcons(sight.icons)
                            // Only the first one: afterwards the frame is the last one whose words were read
                            is Sight.Picture -> if (frame == null) frame = sight.frame
                            is Sight.Words -> {
                                findings = findings.withWords(sight.frame.words, sight.frame.suggestions)
                                frame = sight.frame
                            }
                        }
                    },
                    onShot = { taken ->
                        findings = LiveFindings(
                            taken.recognition.copy(name = taken.recognition.name ?: findings.found.name).settled(),
                            suggestions = taken.suggestions.ifEmpty { findings.suggestions },
                            refused = findings.refused,
                        )
                        frame = taken
                        live = false
                    },
                    onFailure = onFailure, modifier = area,
                )
            } else {
                Box(area) {
                    // Not recycled by hand: the picture may still be drawn while the screen goes away
                    frame?.let { f ->
                        val image = remember(f) { f.picture.asImageBitmap() }
                        Image(image, contentDescription = "Photo prise", Modifier.fillMaxSize())
                    }
                    CameraButton("Relancer la caméra", enabled = true, Modifier.align(Alignment.BottomCenter).padding(12.dp)) { relaunch() }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        live -> "Visez l'objet, sa boîte ou son code : les champs se remplissent au fil de la lecture."
                        found.isEmpty -> "Caméra arrêtée, rien de reconnu. Relancez-la, de plus près et bien éclairé, ou saisissez le nom."
                        else -> "Caméra arrêtée. Vérifiez ce qui a été reconnu."
                    },
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    name, { typedName = it; live = false },
                    Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) live = false }, label = { Text("Nom") },
                    singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                ProductChoices(suggestions, ::pick)
                // Icons come from the image, or from the written contents
                if (Engine.VISION in engines || Engine.OCR in engines) Column {
                    Text("Icônes proposées", style = MaterialTheme.typography.titleSmall)
                    if (icons.isEmpty()) {
                        Text(
                            if (live) "Aucune pour le moment." else "Aucune pour cette photo.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        icons.mapNotNull(::findItemIcon).forEach { i ->
                            // Captioned like in the icon library
                            Column(
                                Modifier.width(88.dp).choice(icon == i.key) {
                                    // While live, touching the icon already preselected confirms it
                                    touchedIcon = if (!live && icon == i.key) null else i.key
                                    iconTouched = true
                                    live = false
                                }.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Avatar(name, i.key)
                                Text(i.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 2)
                            }
                        }
                    }
                }
                // For the object seen (any icon offered) or named
                ReminderListButtons(ReminderMatch.find(lists, name, icons), onList)
                // Always there, so that nothing below the finger moves while the camera reads
                if (Engine.OCR in engines) {
                    TextButton(onClick = { live = false; picking = true }, enabled = frame?.words?.isNotEmpty() == true) {
                        Text("Choisir les mots sur la photo")
                    }
                }
                found.bestQuantity?.let { q ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(keepQuantity, role = Role.Checkbox) { keepQuantity = it; live = false },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(keepQuantity, null)
                        Text(
                            if (q.container) "Se compte par ${q.unit} : 1 par boîte."
                            else "Quantité par lot : ${q.amount} (unité : ${q.unit})" +
                                if (q.approximate) "\nÀ vérifier sur la boîte." else "",
                        )
                    }
                }
                found.code?.let { c ->
                    Text(
                        "${if (c.twoDimensional) "Code 2D" else "Code-barres"} lu : ${c.value.take(80)}\n" +
                            when {
                                found.product?.byCode == true -> "Trouvé dans la base des médicaments (BDPM)."
                                Engine.DRUGS in engines -> "Absent de la base des médicaments."
                                else -> ""
                            } + " Il sera gardé avec ce rappel.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { findings = findings.withoutCode() }) { Text("Retirer ce code") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, Modifier.weight(1f)) { Text("Annuler") }
            val quantity = found.bestQuantity.takeIf { keepQuantity }
            Button(
                onClick = { onUse(PhotoFill(name.trim().ifEmpty { null }, icon, quantity, found.code, found.product != null)) },
                enabled = name.isNotBlank() || icon != null || quantity != null || found.code != null,
                modifier = Modifier.weight(1f),
            ) { Text("Utiliser") }
        }
    }

    frame?.let { f -> if (picking) WordPicker(f, onDone = { typedName = it; picking = false }, onCancel = { picking = false }) }
}

/** Full-screen photo with a frame on each word; touching words builds the name in the order touched. */
@Composable
private fun WordPicker(shot: Shot, onDone: (String) -> Unit, onCancel: () -> Unit) {
    var selection by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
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
                    onToggle = { i -> selection = ArrayList(if (i in selection) selection - i else selection + i) },
                )
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { selection = arrayListOf() }, enabled = selection.isNotEmpty()) { Text("Effacer") }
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
