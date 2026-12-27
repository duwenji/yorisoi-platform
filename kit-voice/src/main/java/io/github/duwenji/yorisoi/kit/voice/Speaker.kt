package io.github.duwenji.yorisoi.kit.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Text-to-speech in the app's language (REQ-LANGUAGES F-7). Utterances queue up rather than cutting each other off.
 *
 * While it talks it holds transient, "may duck" audio focus, so music the user is listening to
 * gets quieter instead of playing over the voice, and comes back when the queue is done.
 *
 * When the phone's engine has no voice for the language, it would read in its own; [voiceMissing]
 * says so, and [installVoiceDataIntent] opens the engine's screen for adding one.
 *
 * With a Japanese voice, the names in [readings] are read as given there (PLACE-READINGS P-1・P-2),
 * and so are the words of one kanji in [Readings.ALONE] when they stand alone (P-7) and those in
 * [Readings.AFTER_KANA] right after kana (P-8) and [Readings.IN_PHRASE] in the phrases given there (P-9);
 * [onReplaced] hears what was put in, for the developer mode's record (P-12).
 *
 * @param locale the voice's language at first; [use] changes it (for Simplified Chinese, [Locale.CHINA])
 */
class Speaker(context: Context, locale: Locale = Locale.JAPAN) : TextToSpeech.OnInitListener {
    @Volatile private var locale: Locale = locale
    private val tts = TextToSpeech(context.applicationContext, this)
    private val audio = context.getSystemService(AudioManager::class.java)
    private var ready = false
    private val pending = mutableListOf<String>()

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    /** Utterances handed to the engine and not finished yet; a late callback for a stopped one finds nothing. */
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val nextId = AtomicInteger(0)

    private val _speaking = MutableStateFlow(false)
    /** True from the start of the first queued line until the last one ends (for ducking our own background sound). */
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _voiceMissing = MutableStateFlow(false)
    /** True when there is no engine, or the engine has no voice for the language (its data is not installed). */
    val voiceMissing: StateFlow<Boolean> = _voiceMissing.asStateFlow()

    /** The names around the user and their readings; the app sets them after each spot search (P-6). */
    @Volatile var readings: Readings = Readings.NONE

    /** Told of the names read otherwise in a line, as it is queued. */
    @Volatile var onReplaced: ((List<Readings.Replaced>) -> Unit)? = null

    @Deprecated("The voice follows the app's language now.", ReplaceWith("voiceMissing"))
    val japaneseMissing: StateFlow<Boolean> get() = voiceMissing

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            _voiceMissing.value = true
            return
        }
        useLocale()
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
        })
        ready = true
        pending.forEach { enqueue(it) }
        pending.clear()
    }

    /** Checks the voice again, e.g. back from installing it. */
    fun recheck() {
        if (ready) useLocale()
    }

    /** Speaks in [locale] from the next line on (F-2: changed mid-walk, the next line is in the new language). */
    fun use(locale: Locale) {
        if (locale == this.locale) return
        this.locale = locale
        if (ready) useLocale()
    }

    private fun useLocale() {
        _voiceMissing.value = tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE
    }

    fun speak(text: String) {
        if (ready) enqueue(text) else pending += text
    }

    val isSpeaking: Boolean get() = pending.isNotEmpty() || tts.isSpeaking

    fun stop() {
        pending.clear()
        tts.stop()
        release()
    }

    private fun enqueue(line: String) {
        val text = if (locale.language == Locale.JAPANESE.language) spoken(line) else line
        val id = nextId.incrementAndGet().toString()
        if (inFlight.isEmpty()) {
            audio.requestAudioFocus(focus)
            _speaking.value = true
        }
        inFlight += id
        if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) finished(id)
    }

    private fun spoken(line: String): String {
        val applied = readings.apply(line)
        if (applied.replaced.isNotEmpty()) onReplaced?.invoke(applied.replaced)
        return applied.text
    }

    private fun finished(id: String?) {
        if (inFlight.remove(id) && inFlight.isEmpty()) release()
    }

    private fun release() {
        inFlight.clear()
        audio.abandonAudioFocusRequest(focus)
        _speaking.value = false
    }

    companion object {
        /** The engine's screen for downloading voice data; not every engine has one. */
        fun installVoiceDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
