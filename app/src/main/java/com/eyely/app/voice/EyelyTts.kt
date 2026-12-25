package com.eyely.app.voice
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class EyelyTts(context: Context, private val onDone: () -> Unit, private val onError: () -> Unit) {
    private var ready = false
    private var pending: Triple<String, Float, String>? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) { tts.language = Locale.US; tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { onDone() }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { onError() }
            override fun onError(id: String?, code: Int) { onError() }
        }); pending?.let { (text, rate, lang) -> pending = null; speak(text, rate, lang) } } else onError()
    }
    fun speak(text: String, rate: Float, languageTag: String) {
        if (!ready) { pending = Triple(text, rate, languageTag); return }
        tts.language = if (languageTag.startsWith("ur")) Locale("ur", "PK") else Locale.US
        tts.setSpeechRate(rate.coerceIn(0.5f, 1.6f))
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "eyely-utterance")
    }
    fun stop() { pending = null; if (ready) tts.stop() }
    fun shutdown() { tts.stop(); tts.shutdown() }
}
