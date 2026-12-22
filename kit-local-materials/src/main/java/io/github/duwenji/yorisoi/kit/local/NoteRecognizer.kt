package io.github.duwenji.yorisoi.kit.local

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import io.github.duwenji.yorisoi.kit.geo.map.Heard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

/**
 * A note spoken and written out on the device (REQ-NOTES D-3, F-1, F-2): the voice never leaves
 * it. Needs Android 12's on-device recognition; without it the app doesn't offer to place notes.
 * The user's requests are said the same way, in the app's language (REQ-REQUESTS D-8, F-15).
 */
class NoteRecognizer(private val context: Context) {
    /** Whether this device can write out speech on the device itself. */
    val available: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    /**
     * Listens once in [locale] and returns what was said, in one line, or null when nothing was understood.
     * Needs the RECORD_AUDIO permission. Runs on the main thread, as SpeechRecognizer asks.
     */
    suspend fun listen(locale: Locale = Locale.JAPAN): String? = (hear(locale) as? Heard.Said)?.words

    /**
     * Listens once in [locale] (REQ-REQUESTS F-12, F-15). The device hears only the languages it holds, under its own
     * names ([VoiceTags]): one it holds is listened in; one it can fetch is fetched, and [Heard.Preparing] returned
     * (Android 13 and later); one it can't hear at all gives [Heard.NoLanguage].
     */
    suspend fun hear(locale: Locale): Heard = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !available) return@withContext Heard.NoLanguage
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        try {
            val support = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) support(recognizer, intent(locale.toLanguageTag())) else null
            if (support == null) return@withContext listen(recognizer, locale.toLanguageTag())
            VoiceTags.pick(locale, support.installed)?.let { return@withContext listen(recognizer, it) }
            if (VoiceTags.pick(locale, support.pending) != null) return@withContext Heard.Preparing
            val fetchable = VoiceTags.pick(locale, support.fetchable)
            Log.i(TAG, "hear ${locale.toLanguageTag()}: not held, fetchable=$fetchable")
            if (fetchable == null) Heard.NoLanguage else fetch(recognizer, intent(fetchable))
        } finally {
            recognizer.destroy()
        }
    }

    private suspend fun listen(recognizer: SpeechRecognizer, tag: String): Heard = suspendCancellableCoroutine { cont ->
        val intent = intent(tag)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
                if (cont.isActive) cont.resume(text?.let { Heard.Said(it) } ?: Heard.Unheard)
            }

            override fun onError(error: Int) {
                val heard = when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> fetch(recognizer, intent)
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> Heard.NoLanguage
                    else -> Heard.Unheard
                }
                Log.i(TAG, "listen $tag: error $error -> $heard")
                if (cont.isActive) cont.resume(heard)
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(intent)
        cont.invokeOnCancellation { recognizer.cancel() }
    }

    /** The languages the device's own recognizer holds, is fetching and can fetch; null when it won't say. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun support(recognizer: SpeechRecognizer, intent: Intent): Held? = suspendCancellableCoroutine { cont ->
        recognizer.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (cont.isActive) cont.resume(Held(support.installedOnDeviceLanguages, support.pendingOnDeviceLanguages, support.supportedOnDeviceLanguages))
            }

            override fun onError(error: Int) {
                Log.i(TAG, "support: error $error")
                if (cont.isActive) cont.resume(null)
            }
        })
    }

    private class Held(val installed: List<String>, val pending: List<String>, val fetchable: List<String>)

    /** Starts fetching the language for the device's own recognizer, where Android can ask for it (13 and later). */
    private fun fetch(recognizer: SpeechRecognizer, intent: Intent): Heard {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return Heard.NoLanguage
        return try {
            recognizer.triggerModelDownload(intent)
            Heard.Preparing
        } catch (e: RuntimeException) {
            Log.w(TAG, "model download refused", e)
            Heard.NoLanguage
        }
    }

    private fun intent(tag: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    companion object {
        private const val TAG = "NoteRecognizer"

        /** A note is up to 60 characters (API-LOCAL-MATERIALS); longer speech is cut there. */
        const val MAX_CHARS = 60

        fun fit(text: String): String = text.codePoints().limit(MAX_CHARS.toLong()).toArray().let { String(it, 0, it.size) }
    }
}

/**
 * The device's own name for a language (REQ-REQUESTS F-15). Recognizers name languages their own way: Google's holds
 * Mandarin in simplified characters as `cmn-Hans-CN`, not the `zh-CN` the voice takes.
 */
object VoiceTags {
    /** The tag among [offered] for [want]: the same language and script, the same country first; null when none. */
    fun pick(want: Locale, offered: List<String>): String? {
        val same = offered.filter { tag ->
            val l = Locale.forLanguageTag(tag)
            language(l) == language(want) && script(l) == script(want)
        }
        return same.firstOrNull { Locale.forLanguageTag(it).country == want.country } ?: same.firstOrNull()
    }

    private fun language(l: Locale): String = when (l.language) {
        "cmn", "zho" -> "zh"
        else -> l.language
    }

    /** Chinese without a script is written as its country writes it. */
    private fun script(l: Locale): String = l.script.ifEmpty {
        if (language(l) != "zh") "" else if (l.country in setOf("TW", "HK", "MO")) "Hant" else "Hans"
    }
}
