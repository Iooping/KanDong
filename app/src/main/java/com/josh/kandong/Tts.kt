package com.josh.kandong

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Device zh-TW TTS (offline voice data), speed 0.5x-1.5x, shadowing loop. */
class Speaker(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile var ready = false; private set
    @Volatile var status = "Starting voice…"; private set
    private var repeatsLeft = 0
    private var repeatText = ""
    var rate = 0.85f

    init {
        tts = TextToSpeech(context.applicationContext) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val t = tts
                val r = t?.setLanguage(Locale.forLanguageTag("zh-TW"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val r2 = t?.setLanguage(Locale.CHINESE)
                    status = if (r2 == TextToSpeech.LANG_MISSING_DATA ||
                        r2 == TextToSpeech.LANG_NOT_SUPPORTED)
                        "No Mandarin voice installed — install zh-TW voice data in phone TTS settings (one-time)."
                    else "Mandarin voice ready (zh fallback)"
                    ready = status.startsWith("Mandarin")
                } else { status = "Taiwan Mandarin voice ready (zh-TW)"; ready = true }
                t?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (repeatsLeft > 0) { repeatsLeft--; speakNow(repeatText) }
                    }
                    @Deprecated("deprecated") override fun onError(id: String?) { repeatsLeft = 0 }
                })
            } else status = "Voice engine unavailable on this phone."
        }
    }
    private fun speakNow(text: String) {
        tts?.setSpeechRate(rate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mandarin-${System.nanoTime()}")
    }
    fun speak(text: String) { repeatsLeft = 0; if (text.isNotBlank()) speakNow(text) }
    /** Sentence shadowing: repeat [times] times total. */
    fun shadow(text: String, times: Int) {
        if (text.isBlank()) return
        repeatText = text; repeatsLeft = (times - 1).coerceAtLeast(0); speakNow(text)
    }
    fun stop() { repeatsLeft = 0; tts?.stop() }
    fun shutdown() { repeatsLeft = 0; tts?.stop(); tts?.shutdown(); tts = null }
}
