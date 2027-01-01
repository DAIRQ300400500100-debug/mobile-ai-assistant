package com.mobileai.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Push-to-talk speech input using the platform SpeechRecognizer.
 * Locale is ar-EG for Arabic, en-US otherwise. Offline recognition is used when available.
 */
class SpeechRecognizerManager(private val ctx: Context) {

    interface Callback {
        fun onReady()
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(message: String)
        fun onEnd()
    }

    private var recognizer: SpeechRecognizer? = null
    private var callback: Callback? = null
    private var listening = false
    private val main = Handler(Looper.getMainLooper())

    var locale: Locale = Locale("ar", "EG")

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun start(lang: String, cb: Callback) {
        stop()
        callback = cb
        locale = if (lang == "ar") Locale("ar", "EG") else Locale.US
        main.post {
            if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
                cb.onError("خدمة التعرف على الصوت غير متاحة على الجهاز. اكتب الأمر بدل ما تتكلم.")
                cb.onEnd()
                return@post
            }
            val r = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { cb.onReady() }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { cb.onEnd() }

                override fun onError(error: Int) {
                    listening = false
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "مسمعتش كلام واضح، جرّب تاني."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "مفيش كلام، جرّب تاني."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "محتاج صلاحية الميكروفون من الإعدادات."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "مشكلة في الشبكة أثناء التعرف على الصوت."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "التعرّف مشغول، استنى لحظة."
                        else -> "مشكلة في التعرف على الصوت ($error)."
                    }
                    cb.onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) cb.onFinal(text) else cb.onError("مسمعتش كلام.")
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) cb.onPartial(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            }
            try {
                r.startListening(intent)
                listening = true
            } catch (e: Exception) {
                cb.onError("مقدرتش أشغل الميكروفون: ${e.message}")
                cb.onEnd()
            }
        }
    }

    fun stop() {
        main.post {
            runCatching {
                if (listening) recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            listening = false
        }
    }

    fun release() {
        stop()
        callback = null
    }
}

/** Arabic TTS output with graceful fallback to English if no Arabic voice is installed. */
class Speaker(ctx: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var arabicAvailable = false
    private var doneContinuation: kotlinx.coroutines.CancellableContinuation<Unit>? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                val ar = tts?.isLanguageAvailable(Locale("ar", "EG")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                arabicAvailable = ar == TextToSpeech.LANG_AVAILABLE ||
                    ar == TextToSpeech.LANG_COUNTRY_AVAILABLE || ar == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
                tts?.language = if (arabicAvailable) Locale("ar", "EG") else Locale("ar")
                tts?.setSpeechRate(0.98f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { resumeDone() }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { resumeDone() }
                    override fun onError(utteranceId: String?, errorCode: Int) { resumeDone() }
                })
                pending?.let { speak(it, true); pending = null }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun resumeDone() {
        doneContinuation?.let { if (it.isActive) it.resume(Unit) { } }
        doneContinuation = null
    }

    /** Suspends until TTS finishes the current utterance (or the timeout elapses). */
    suspend fun awaitDone(timeoutMs: Long = 15_000) {
        if (!ready) return
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { c ->
                doneContinuation = c
                c.invokeOnCancellation { doneContinuation = null }
                Unit
            }
        }
    }

    fun speak(text: String, forceArabic: Boolean = true) {
        val clean = stripForSpeech(text)
        if (clean.isBlank()) return
        if (!ready) { pending = clean; return }
        val loc = if (arabicAvailable) Locale("ar", "EG") else Locale.US
        tts?.language = loc
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "utt-${System.currentTimeMillis()}")
    }

    fun stop() = runCatching { tts?.stop() }.let { }

    fun shutdown() {
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        ready = false
    }

    /** Removes markdown-ish characters that TTS reads aloud awkwardly. */
    private fun stripForSpeech(s: String): String = s
        .replace(Regex("[*_#`>]"), "")
        .replace(Regex("\\[(.+?)]\\(.+?\\)"), "$1")
        .replace("•", ",")
        .replace(Regex("\\s+"), " ")
        .trim()
}
