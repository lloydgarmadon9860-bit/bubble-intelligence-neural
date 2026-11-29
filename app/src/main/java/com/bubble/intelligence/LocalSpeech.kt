package com.bubble.intelligence

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable internal fun LocalSpeechButton(state: BubbleState) {
    if (Build.VERSION.SDK_INT >= 31) OnDeviceSpeechButton(state)
}

@RequiresApi(31)
@Composable private fun OnDeviceSpeechButton(state: BubbleState) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var engine by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var listening by remember { mutableStateOf(false) }
    var readBack by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf<OfflineVoice?>(null) }
    var message by remember { mutableStateOf("") }
    val available = remember { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
    fun start() {
        message = ""
        if (listening || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        try {
            val recognizer = engine ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { created ->
                engine = created
                created.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        if (listening) state.speechLevel = ((rmsdB + 2f) / 13f).coerceIn(0f, 1f)
                    }
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() {
                        state.speechLevel = 0f
                        if (listening) state.visualMode = VisualMode.Thinking
                        message = state.tr("Zpracovávám řeč…", "Processing speech…")
                    }
                    override fun onError(error: Int) {
                        listening = false
                        state.speechLevel = 0f
                        state.visualMode = VisualMode.Idle
                        if (error != SpeechRecognizer.ERROR_CLIENT) message = state.tr(
                            "Rozpoznání se nepovedlo. Zkontroluj místní hlasový balíček.",
                            "Recognition failed. Check the on-device speech pack."
                        )
                    }
                    override fun onResults(results: Bundle?) {
                        listening = false
                        message = ""
                        state.speechLevel = 0f
                        state.visualMode = VisualMode.Idle
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            ?: return
                        val command = spokenCommand(text)
                        if (readBack && command.startsWith("/")) {
                            state.send(command)?.let { voice?.speak(it, state.czech, state.voiceProfile, state.voiceSpeed / 100f) }
                        } else state.draft = command
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
            voice?.stop()
            listening = true
            state.visualMode = VisualMode.Listening
            recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (state.czech) "cs-CZ" else "en-US")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
        } catch (_: RuntimeException) {
            listening = false
            state.visualMode = VisualMode.Idle
            state.speechLevel = 0f
            message = state.tr("Místní rozpoznávání se nepodařilo spustit.", "Could not start on-device recognition.")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = state.tr("Mikrofon nebyl povolen.", "Microphone access was declined.")
    }
    DisposableEffect(lifecycle) {
        val offline = OfflineVoice(context, onReady = { ttsReady = it }, onSpeaking = { speaking ->
            if (!listening) state.visualMode = if (speaking) VisualMode.Speaking else VisualMode.Idle
        })
        voice = offline
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                offline.stop()
                engine?.cancel()
                listening = false
                state.visualMode = VisualMode.Idle
                state.speechLevel = 0f
                message = ""
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            offline.close()
            state.visualMode = VisualMode.Idle
            state.speechLevel = 0f
            engine?.destroy()
            engine = null
        }
    }
    OutlinedButton(onClick = {
        if (!available) message = state.tr("Telefon nemá dostupné místní rozpoznávání řeči.", "On-device recognition is unavailable.")
        else if (listening) {
            engine?.cancel()
            listening = false
            state.visualMode = VisualMode.Idle
            state.speechLevel = 0f
            message = ""
        }
        else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }) {
        Text(if (listening) state.tr("Zastavit mikrofon", "Stop microphone") else state.tr("Nadiktovat příkaz", "Dictate command"))
    }
    if (ttsReady) androidx.compose.material3.FilterChip(readBack, { readBack = !readBack }, {
        Text(state.tr("Číst odpovědi místních příkazů", "Read local command replies"))
    })
    if (state.visualMode == VisualMode.Speaking) OutlinedButton(onClick = { voice?.stop() }) {
        Text(state.tr("Zastavit hlas", "Stop voice"))
    }
    if (listening || message.isNotEmpty()) Text(message.ifEmpty { state.tr("Mikrofon poslouchá", "Microphone listening") })
}

internal fun spokenCommand(input: String): String {
    val commandInput = input.trim().replaceFirst(Regex("^(?:hey|hej) bubble[,! ]+",
        RegexOption.IGNORE_CASE), "")
    val text = commandInput.lowercase(java.util.Locale.ROOT).trimEnd('?', '.', '!')
    return when (text) {
        "kolik je hodin", "čas", "what time is it", "time" -> "/time"
        "jaké je datum", "datum", "what is the date", "date" -> "/date"
        "pomoc", "příkazy", "help", "commands" -> "/help"
        else -> Regex("""^(?:casovac|časovač|timer)\s+(\d{1,3})(?:\s+(?:minut\w*|minutes?))?$""")
            .matchEntire(text)?.let { "/timer ${it.groupValues[1]}" } ?: commandInput
    }
}
