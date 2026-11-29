package com.bubble.intelligence

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

@Composable internal fun LiveVision(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    val scan = remember { AtomicBoolean(false) }
    var reading by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enabled = granted
        status = if (granted) "" else state.tr("Kamera nebyla povolena.", "Camera access was declined.")
    }
    BackHandler(onBack = back)
    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline("Live Vision", state.tr("Čtení textu z živé kamery přímo v telefonu.", "Read text from the live camera on your phone."))
        if (!enabled) Button(onClick = {
            status = ""
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) enabled = true
            else permission.launch(Manifest.permission.CAMERA)
        }) { Text(state.tr("Zapnout kameru", "Start camera")) }
        if (enabled) {
            val previewView = remember { PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            } }
            val accent = MaterialTheme.colorScheme.primary
            OutlinedButton(onClick = { enabled = false; status = "" }) { Text(state.tr("Vypnout kameru", "Stop camera")) }
            Text(if (cameraReady) state.tr("● Kamera aktivní", "● Camera active") else state.tr("Otevírám kameru…", "Opening camera…"))
            Box(Modifier.fillMaxWidth().height(330.dp)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val left = size.width * .10f
                    val top = size.height * .24f
                    drawRoundRect(accent, Offset(left, top), Size(size.width * .80f, size.height * .52f),
                        CornerRadius(16.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                }
            }
            Button(onClick = {
                scan.set(true)
                reading = true
                state.visualMode = VisualMode.Vision
                status = state.tr("Čtu text…", "Reading text…")
            }, enabled = cameraReady && !reading) { Text(state.tr("Přečíst snímek", "Read frame")) }
            DisposableEffect(previewView, owner) {
                val executor = ContextCompat.getMainExecutor(context)
                val future = ProcessCameraProvider.getInstance(context)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val preview = Preview.Builder().build().apply { surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                var provider: ProcessCameraProvider? = null
                var alive = true
                analysis.setAnalyzer(executor) { proxy ->
                    if (!alive || !scan.compareAndSet(true, false)) {
                        proxy.close()
                    } else {
                        val input = inputFrom(proxy)
                        if (input == null) {
                            proxy.close()
                            reading = false
                            state.visualMode = VisualMode.Idle
                            status = state.tr("Snímek není dostupný.", "Frame is unavailable.")
                        } else {
                            recognizer.process(input).addOnCompleteListener(executor) { result ->
                                proxy.close()
                                if (alive) {
                                    reading = false
                                    state.visualMode = VisualMode.Idle
                                    if (result.isSuccessful) {
                                        text = result.result.text
                                        status = if (text.isBlank()) state.tr("Text se nenašel.", "No text found.") else ""
                                    } else status = state.tr("Čtení selhalo.", "Text recognition failed.")
                                }
                            }
                        }
                    }
                }
                future.addListener({
                    if (alive) runCatching {
                        val cameraProvider = future.get().also { provider = it }
                        val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
                            CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                        cameraProvider.bindToLifecycle(owner, selector, preview, analysis)
                        cameraReady = true
                    }.onFailure {
                        status = state.tr("Kamera není dostupná.", "The camera is unavailable.")
                        enabled = false
                    }
                }, executor)
                onDispose {
                    alive = false
                    scan.set(false)
                    reading = false
                    state.visualMode = VisualMode.Idle
                    cameraReady = false
                    analysis.clearAnalyzer()
                    provider?.unbind(preview, analysis)
                    recognizer.close()
                }
            }
        }
        if (status.isNotBlank()) Text(status)
        if (text.isNotBlank()) CardPanel { SelectionContainer { Text(text) } }
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun inputFrom(proxy: ImageProxy): InputImage? =
    proxy.image?.let { InputImage.fromMediaImage(it, proxy.imageInfo.rotationDegrees) }
