package com.bubble.intelligence

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

internal enum class VoiceProfile(val tint: Long, val pitch: Float, val pace: Float) {
    Luna(0xffbd93ff, 1.04f, .84f),
    Astra(0xff56eeff, .94f, .95f),
    Nova(0xfffd83ce, 1.13f, 1.12f),
    Echo(0xff66fab1, .83f, .93f),
    Sol(0xffffcf64, 1.07f, 1.02f),
    Nexus(0xff719bff, .93f, .88f),
    Aura(0xffed96ff, 1.20f, 1.03f)
}

internal class OfflineVoice(context: Context, private val onReady: (Boolean) -> Unit,
    private val onSpeaking: (Boolean) -> Unit = {}) {
    private var ready = false
    private var closed = false
    private val engine = TextToSpeech(context.applicationContext) { status ->
        if (!closed) {
            ready = status == TextToSpeech.SUCCESS
            onReady(ready)
        }
    }

    init {
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            private val main = android.os.Handler(android.os.Looper.getMainLooper())
            override fun onStart(utteranceId: String?) { main.post { if (!closed) onSpeaking(true) } }
            override fun onDone(utteranceId: String?) { main.post { if (!closed) onSpeaking(false) } }
            @Deprecated("Android compatibility")
            override fun onError(utteranceId: String?) = onDone(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = onDone(utteranceId)
        })
    }

    fun speak(text: String, czech: Boolean, profile: VoiceProfile, speed: Float): Boolean {
        if (!ready || closed) return false
        val language = if (czech) Locale.forLanguageTag("cs-CZ") else Locale.US
        val voices = engine.voices.orEmpty().filter {
            !it.isNetworkConnectionRequired && it.locale.language == language.language &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
        }.sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == language.country }
            .thenByDescending { it.quality }.thenBy { it.name })
        if (voices.isEmpty()) return false
        val voice = voices[profile.ordinal % voices.size]
        if (engine.setVoice(voice) != TextToSpeech.SUCCESS) return false
        engine.setPitch(profile.pitch)
        engine.setSpeechRate((speed * profile.pace).coerceIn(.5f, 1.5f))
        return engine.speak(text.take(3000), TextToSpeech.QUEUE_FLUSH, null, "bubble-local") == TextToSpeech.SUCCESS
    }

    fun stop() { if (ready) engine.stop() }

    fun close() {
        closed = true
        engine.stop()
        engine.shutdown()
    }
}
