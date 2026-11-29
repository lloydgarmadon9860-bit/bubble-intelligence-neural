package com.bubble.intelligence

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.BackHandler
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable internal fun CircleTools(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = back)
    val capture by ScreenCaptureService.state.collectAsState()
    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.let { consent ->
            try {
                context.startForegroundService(Intent(context, ScreenCaptureService::class.java)
                    .putExtra(ScreenCaptureService.CONSENT, consent))
            } catch (_: RuntimeException) {
                ScreenCaptureService.state.value = CaptureState.Failed
            }
        }
    }
    var recognized by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    DisposableEffect(recognizer) { onDispose { recognizer.close() } }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var selected by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var stroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var crop by remember { mutableStateOf<Bitmap?>(null) }
    var color by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    LaunchedEffect(capture) {
        val frame = capture as? CaptureState.Frame ?: return@LaunchedEffect
        image = frame.bitmap
        selected = emptyList()
        crop = null
        recognized = null
        color = null
        ScreenCaptureService.state.compareAndSet(frame, CaptureState.Idle)
    }
    LaunchedEffect(crop) { recognized = null }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= 28) {
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                                val sample = ((maxOf(info.size.width, info.size.height) + 1599) / 1600).coerceAtLeast(1)
                                decoder.setTargetSampleSize(sample)
                                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            }
                        } else {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                            val options = BitmapFactory.Options().apply {
                                inSampleSize = Integer.highestOneBit(((maxOf(bounds.outWidth, bounds.outHeight) + 799) / 800).coerceAtLeast(1))
                            }
                            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        }
                    }.getOrNull()
                }
                if (bitmap != null) {
                    image = bitmap
                    selected = emptyList()
                    crop = null
                    color = null
                }
                error = bitmap == null
                busy = false
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = crop
        if (uri != null && snapshot != null) {
            scope.launch {
                error = !withContext(Dispatchers.IO) {
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use {
                            snapshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }.getOrDefault(false)
                }
            }
        }
    }
    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline("Bubble Circle", state.tr("Zakroužkuj oblast snímku a přečti text.", "Circle an area of a screenshot and read its text."))
        if (capture is CaptureState.Active) {
            Text(state.tr("● Zachytávání aktivní. Přepni do cílové aplikace a vrať se za 6 sekund.",
                "● Screen capture is active. Switch to the target app and return in 6 seconds."))
            OutlinedButton(onClick = { context.stopService(Intent(context, ScreenCaptureService::class.java)) }) {
                Text(state.tr("Zastavit zachytávání", "Stop capture"))
            }
        } else {
            OutlinedButton(onClick = {
                try {
                    val manager = context.getSystemService(MediaProjectionManager::class.java)
                    projection.launch(manager.createScreenCaptureIntent())
                } catch (_: RuntimeException) {
                    ScreenCaptureService.state.value = CaptureState.Failed
                }
            }) { Text(state.tr("Zachytit obrazovku", "Capture screen")) }
            if (capture is CaptureState.Failed) Text(state.tr("Snímek se nepodařilo získat.", "Screen capture failed."))
        }
        OutlinedButton(onClick = { import.launch("image/*") }, enabled = !busy) { Text(state.tr("Vybrat obrázek", "Choose image")) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        image?.let { bitmap ->
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val visualWidth = minOf(maxWidth, 330.dp * bitmap.width / bitmap.height)
                val visualHeight = visualWidth * bitmap.height / bitmap.width
                Box(Modifier.width(visualWidth).height(visualHeight)) {
                    Image(bitmap.asImageBitmap(), state.tr("Vybraný obrázek", "Selected image"),
                        Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Canvas(Modifier.fillMaxSize().pointerInput(bitmap, busy) {
                        if (busy) return@pointerInput
                        fun normalized(p: Offset) = Offset(
                            (p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f)
                        )
                        detectDragGestures(onDragStart = { stroke = listOf(normalized(it)) }, onDragEnd = {
                            if (stroke.size >= 3) {
                                selected = stroke
                                crop = null
                                color = null
                            }
                            stroke = emptyList()
                        }, onDragCancel = { stroke = emptyList() }) { change, _ ->
                            change.consume()
                            if (stroke.size < 1200) stroke = stroke + normalized(change.position)
                        }
                    }) {
                        val points = stroke.ifEmpty { selected }
                        if (points.size > 1) {
                            val path = Path()
                            points.forEachIndexed { i, p ->
                                if (i == 0) path.moveTo(p.x * size.width, p.y * size.height)
                                else path.lineTo(p.x * size.width, p.y * size.height)
                            }
                            if (stroke.isEmpty()) path.close()
                            val spectral = Brush.linearGradient(listOf(Color(0xff53e2f5), Color(0xff9982ff), Color(0xffff91c2)))
                            drawPath(path, spectral, alpha = .25f, style = Stroke(8.dp.toPx()))
                            drawPath(path, spectral, style = Stroke(2.5.dp.toPx()))
                        }
                    }
                }
            }
            Button(onClick = {
                val snapshot = selected
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.Default) { runCatching { extractCircle(bitmap, snapshot) }.getOrNull() }
                    crop = result?.first
                    color = result?.second
                    error = result == null
                    busy = false
                }
            }, enabled = selected.isNotEmpty() && !busy) { Text(state.tr("Vyříznout a zjistit barvu", "Crop and find color")) }
        }
        crop?.let { bitmap ->
            CardPanel {
                Image(bitmap.asImageBitmap(), state.tr("Výřez", "Crop"), Modifier.fillMaxWidth().heightIn(max = 180.dp))
                SelectionContainer { Text(state.tr("Průměrná barva", "Average color") + " · " + color.orEmpty()) }
                Button(enabled = !reading, onClick = {
                    reading = true
                    recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { result ->
                        reading = false
                        if (crop === bitmap) recognized = if (result.isSuccessful) result.result.text.ifBlank {
                            state.tr("Text se nenašel.", "No text found.")
                        } else state.tr("Čtení selhalo.", "Text recognition failed.")
                    }
                }) { Text(state.tr("Přečíst text offline", "Read text offline")) }
                recognized?.let { value ->
                    SelectionContainer { Text(value) }
                    OutlinedButton(onClick = {
                        val query = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, value.take(350))
                        val search = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                            "https://www.google.com/search?q=" + android.net.Uri.encode(value.take(350))))
                        if (runCatching { context.startActivity(query) }.isFailure) {
                            error = runCatching { context.startActivity(search) }.isFailure
                        }
                    }) { Text(state.tr("Vyhledat text na webu", "Search the web for this text")) }
                }
                OutlinedButton(onClick = { export.launch("Bubble-Circle.png") }) { Text(state.tr("Uložit PNG", "Save PNG")) }
            }
        }
        if (error) Text(state.tr("Obrázek nebo výřez se nepodařilo zpracovat.", "Could not process the image or crop."))
    }
}

internal fun extractCircle(bitmap: Bitmap, points: List<Offset>): Pair<Bitmap, String> {
    val left = (points.minOf { it.x } * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
    val top = (points.minOf { it.y } * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
    val right = (points.maxOf { it.x } * bitmap.width).roundToInt().coerceIn(left + 1, bitmap.width)
    val bottom = (points.maxOf { it.y } * bitmap.height).roundToInt().coerceIn(top + 1, bitmap.height)
    val output = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888)
    val outline = android.graphics.Path()
    for ((i, p) in points.withIndex()) {
        val x = p.x * bitmap.width - left
        val y = p.y * bitmap.height - top
        if (i == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
    }
    outline.close()
    val canvas = android.graphics.Canvas(output)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    canvas.drawPath(outline, paint)
    paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(bitmap, -left.toFloat(), -top.toFloat(), paint)
    val row = IntArray(output.width)
    var count = 0L
    var red = 0L
    var green = 0L
    var blue = 0L
    for (y in 0 until output.height) {
        output.getPixels(row, 0, output.width, 0, y, output.width, 1)
        for (pixel in row) {
            if (pixel ushr 24 < 128) continue
            count++
            red += (pixel ushr 16) and 255
            green += (pixel ushr 8) and 255
            blue += pixel and 255
        }
    }
    check(count > 0)
    return output to String.format(java.util.Locale.ROOT, "#%02X%02X%02X", red / count, green / count, blue / count)
}
