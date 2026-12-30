package io.github.duwenji.yorisoi.kit.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Text-to-speech in the app's language (REQ-LANGUAGES F-7). Utterances queue up rather than cutting each other off.
 *
 * Recorded clips ([play]) go in the same queue: a clip starts once the lines before it have ended, and the lines
 * after it wait for its end, so nothing is said over it. To the outside a clip counts as speech ([speaking]).
 *
 * While it talks it holds transient, "may duck" audio focus, so music the user is listening to
 * gets quieter instead of playing over the voice, and comes back when the queue is done.
 *
 * When the phone's engine has no voice for the language, it would read in its own; [voiceMissing]
 * says so, and [installVoiceDataIntent] opens the engine's screen for adding one.
 *
 * An engine that doesn't answer, or stops in the middle of a line, is connected again ([EngineLink]); while it can't
 * be, [voiceStuck] says so and lines end at once unread, so that the talk goes on as text (REQ-LANGUAGES F-35).
 *
 * With a Japanese voice, the names in [readings] are read as given there (PLACE-READINGS P-1・P-2),
 * and so are the words of one kanji in [Readings.ALONE] when they stand alone (P-7) and those in
 * [Readings.AFTER_KANA] right after kana (P-8) and [Readings.IN_PHRASE] in the phrases given there (P-9);
 * [onReplaced] hears what was put in, for the developer mode's record (P-12).
 *
 * @param locale the voice's language at first; [use] changes it (for Simplified Chinese, [Locale.CHINA])
 */
class Speaker(context: Context, locale: Locale = Locale.JAPAN) {
    @Volatile private var locale: Locale = locale
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    /** The engine being connected or in use; on the main thread. */
    private var connecting: TextToSpeech? = null
    /** The engine, once it is ready. */
    @Volatile private var tts: TextToSpeech? = null
    private val audio = context.getSystemService(AudioManager::class.java)
    /** Given up for now: lines are not put in the queue. */
    @Volatile private var down = false

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private val queue: AirQueue = AirQueue(
        say = { id, text -> tts?.speak(spoken(text), TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS },
        play = { id, file -> clips.play(id, file) },
        onBusy = {
            audio.requestAudioFocus(focus)
            _speaking.value = true
        },
        onFree = {
            audio.abandonAudioFocusRequest(focus)
            _speaking.value = false
        },
        onReading = { id, text -> main.postDelayed({ if (stillReading(id)) lost() }, readingLimitMs(text)) },
    )
    private val clips: ClipPlayer = ClipPlayer(attributes, queue::isCurrentClip, queue::ended)

    private val _speaking = MutableStateFlow(false)
    /** True from the start of the first queued line until the last one, or the last clip, ends (for ducking our own background sound). */
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _voiceMissing = MutableStateFlow(false)
    /** True when there is no engine, or the engine has no voice for the language (its data is not installed). */
    val voiceMissing: StateFlow<Boolean> = _voiceMissing.asStateFlow()

    private val _voiceStuck = MutableStateFlow(false)
    /** True while the engine doesn't answer, however often it is connected again; [recheck] tries once more. */
    val voiceStuck: StateFlow<Boolean> = _voiceStuck.asStateFlow()

    /** The names around the user and their readings; the app sets them after each spot search (P-6). */
    @Volatile var readings: Readings = Readings.NONE

    /** Told of the names read otherwise in a line, as it is queued. */
    @Volatile var onReplaced: ((List<Readings.Replaced>) -> Unit)? = null

    /**
     * Told of the engine's troubles, for the developer mode's record: `lost` (stopped in the middle of a line),
     * `down` (given up), `none` (given up: no engine on the device), `again` (connected again) and `up` (back).
     */
    @Volatile var onTrouble: ((String) -> Unit)? = null
    private var troubled = false

    private val link = EngineLink(
        connect = ::connect,
        later = { ms, action -> main.postDelayed(action, ms) },
        now = SystemClock::elapsedRealtime,
        onUp = ::engineUp,
        onDown = ::engineDown,
    )

    init {
        main.post { link.start() }
    }

    @Deprecated("The voice follows the app's language now.", ReplaceWith("voiceMissing"))
    val japaneseMissing: StateFlow<Boolean> get() = voiceMissing

    private fun connect(id: Int) {
        // An engine that hangs may hang here too.
        connecting?.let { old -> thread(name = "tts-shutdown") { runCatching { old.shutdown() } } }
        if (id > 1) trouble("again")
        // The answer may come before the constructor is over, or on another thread.
        connecting = TextToSpeech(app) { status -> main.post { link.answered(id, status == TextToSpeech.SUCCESS) } }
    }

    private fun engineUp() {
        val engine = connecting ?: return
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = queue.ended(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = queue.ended(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = queue.ended(utteranceId)
        })
        tts = engine
        useLocale()
        down = false
        _voiceStuck.value = false
        if (troubled) trouble("up")
        troubled = false
        queue.start()
    }

    /** Given up for now: what waits is let go unread, and the talk goes on as text. */
    private fun engineDown() {
        down = true
        // The engine's "can't be used" doesn't tell: it says so too when one that is there has just died.
        val noEngine = connecting?.engines.isNullOrEmpty()
        if (noEngine) _voiceMissing.value = true else _voiceStuck.value = true
        trouble(if (noEngine) "none" else "down")
        queue.start()
    }

    private fun stillReading(id: String): Boolean = tts != null && queue.isReading(id)

    /** The engine took a line and never told its end. */
    private fun lost() {
        trouble("lost")
        tts = null
        queue.engineLost()
        link.start()
    }

    private fun trouble(what: String) {
        troubled = true
        onTrouble?.invoke(what)
    }

    /** Checks the voice again, e.g. back from installing it, or connects again an engine that was given up. */
    fun recheck() {
        if (tts != null) useLocale() else main.post { link.wanted(soon = true) }
    }

    /** Speaks in [locale] from the next line on (F-2: changed mid-walk, the next line is in the new language). */
    fun use(locale: Locale) {
        if (locale == this.locale) return
        this.locale = locale
        useLocale()
    }

    private fun useLocale() {
        val engine = tts ?: return
        _voiceMissing.value = engine.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE
    }

    fun speak(text: String) {
        if (!down) return queue.line(text)
        main.post { link.wanted() }
    }

    /** Plays a recorded clip in its turn: after the lines before it, and before the lines after it. */
    fun play(file: File) = queue.clip(file)

    /** Whether a line or a clip is on air, or waits for its turn. */
    val isSpeaking: Boolean get() = queue.isBusy || tts?.isSpeaking == true

    /** Stops the line or the clip on air and drops the rest. */
    fun stop() {
        queue.clear()
        tts?.stop()
        clips.stop()
    }

    private fun spoken(line: String): String {
        if (locale.language != Locale.JAPANESE.language) return line
        val applied = readings.apply(line)
        if (applied.replaced.isNotEmpty()) onReplaced?.invoke(applied.replaced)
        return applied.text
    }

    companion object {
        /** Long enough for any line: a slow voice reads 3 letters a second, and an engine may take time to begin. */
        internal fun readingLimitMs(text: String): Long = 20_000L + text.length * 400L

        /** The engine's screen for downloading voice data; not every engine has one. */
        fun installVoiceDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
