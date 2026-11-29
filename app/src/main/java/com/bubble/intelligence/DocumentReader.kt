package com.bubble.intelligence

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable internal fun DocumentReader(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    DisposableEffect(recognizer) {
        onDispose { recognizer.close(); state.visualMode = VisualMode.Idle }
    }
    BackHandler(onBack = back)
    var source by remember { mutableStateOf<Uri?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            source = uri
            page = 0
            pageCount = 0
            result = ""
            message = state.tr("Soubor vybrán.", "Document selected.")
        }
    }

    fun read(uri: Uri, index: Int) {
        busy = true
        message = ""
        state.visualMode = VisualMode.Vision
        scope.launch {
            var bitmap: Bitmap? = null
            try {
                val countAndText = withContext(Dispatchers.IO) {
                    if (context.contentResolver.getType(uri) == "application/pdf") {
                        val descriptor = checkNotNull(context.contentResolver.openFileDescriptor(uri, "r"))
                        val renderer = try { PdfRenderer(descriptor) } catch (error: Exception) { descriptor.close(); throw error }
                        renderer.use {
                            val count = it.pageCount
                            it.openPage(index).use { documentPage ->
                                val scale = 1350f / maxOf(documentPage.width, documentPage.height)
                                val frame = Bitmap.createBitmap((documentPage.width * scale).toInt().coerceAtLeast(1),
                                    (documentPage.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                bitmap = frame
                                frame.eraseColor(Color.WHITE)
                                documentPage.render(frame, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                            count to null
                        }
                    } else {
                        val stream = checkNotNull(context.contentResolver.openInputStream(uri))
                        1 to stream.bufferedReader().use {
                            val chars = CharArray(32_768)
                            var length = 0
                            while (length < chars.size) {
                                val count = it.read(chars, length, chars.size - length)
                                if (count <= 0) break
                                length += count
                            }
                            String(chars, 0, length)
                        }
                    }
                }
                pageCount = countAndText.first
                val frame = bitmap
                if (frame != null) {
                    val task = recognizer.process(InputImage.fromBitmap(frame, 0))
                    // The OCR task owns access to the pixels until completion, including cancellation.
                    bitmap = null
                    result = suspendCancellableCoroutine { continuation ->
                        task.addOnCompleteListener {
                            frame.recycle()
                            if (continuation.isActive) {
                                if (it.isSuccessful) continuation.resume(it.result.text)
                                else continuation.resumeWithException(it.exception ?: IllegalStateException("OCR failed"))
                            }
                        }
                    }
                } else result = countAndText.second.orEmpty()
                if (result.isBlank()) message = state.tr("Text se nenašel.", "No text found.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = state.tr("Dokument nelze přečíst.", "Could not read the document.")
            } finally {
                bitmap?.recycle()
                busy = false
                state.visualMode = VisualMode.Idle
            }
        }
    }

    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline(state.tr("Čtečka dokumentů", "Document reader"),
            state.tr("Textové soubory a offline OCR stránky PDF.", "Text files and offline OCR for a PDF page."))
        OutlinedButton(enabled = !busy, onClick = { picker.launch(arrayOf("application/pdf", "text/plain")) }) {
            Text(state.tr("Vybrat PDF nebo TXT", "Choose PDF or TXT"))
        }
        source?.let { uri ->
            Button(enabled = !busy, onClick = { read(uri, page) }) { Text(state.tr("Přečíst", "Read")) }
            if (pageCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = page > 0 && !busy, onClick = { page--; read(uri, page) }) { Text("‹") }
                Text("${page + 1} / $pageCount")
                TextButton(enabled = page + 1 < pageCount && !busy, onClick = { page++; read(uri, page) }) { Text("›") }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotBlank()) Text(message)
        if (result.isNotBlank()) CardPanel {
            SelectionContainer { Text(result) }
            OutlinedButton(onClick = {
                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, result)
                runCatching { context.startActivity(Intent.createChooser(share, null)) }
            }) { Text(state.tr("Sdílet přečtený text", "Share extracted text")) }
        }
    }
}
