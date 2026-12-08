package io.github.duwenji.yorisoi.kit.local.ui

import io.github.duwenji.yorisoi.kit.local.R
import io.github.duwenji.yorisoi.kit.local.LocalHub
import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.duwenji.yorisoi.kit.local.Block
import io.github.duwenji.yorisoi.kit.local.MyNote
import io.github.duwenji.yorisoi.kit.local.NoteRecognizer
import io.github.duwenji.yorisoi.kit.local.NoteTtl
import io.github.duwenji.yorisoi.kit.local.Reading
import io.github.duwenji.yorisoi.kit.local.ReportReason
import io.github.duwenji.yorisoi.kit.local.LocalException
import io.github.duwenji.yorisoi.kit.local.LocalSettings
import io.github.duwenji.yorisoi.kit.local.Terms
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where placing a note is (platform REQ-NOTES F-1, D-24). */
sealed interface NoteStep {
    data object Idle : NoteStep
    /** The note terms to agree to first. */
    data class Terms(val terms: io.github.duwenji.yorisoi.kit.local.Terms) : NoteStep
    data object Listening : NoteStep
    /** What was heard, to check before it is sent. */
    data class Confirm(val text: String, val spotName: String?) : NoteStep
    data object Sending : NoteStep
}

/** What the app gives the studio's screens ([LocalViewModel]); the app's `Application` is it. */
interface LocalHost {
    val local: LocalHub

    /** The app's texts in the app's language. */
    val texts: Context

    /** Where the user is, for a note placed there (latitude, longitude); null before it is known. */
    fun hereForNote(): Pair<Double, Double>?

    /** The spot a note placed now would be at, if any (SanpoGuide: the one being told of; CycleGuide: the nearest). */
    fun noteSpotName(): String?
}

/**
 * The studio on the screens (platform kit-studio README「画面」): placing a note, what the user does
 * with a note or studio read out, and the studio's settings, own notes and blocks.
 */
class LocalViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LocalHost
    private val context: Context = application
    private val hub = app.local

    val settings: StateFlow<LocalSettings> = hub.settings.settings
    val available: Boolean get() = hub.available
    val canPlace: Boolean get() = hub.canPlace

    private val _step = MutableStateFlow<NoteStep>(NoteStep.Idle)
    val step: StateFlow<NoteStep> = _step.asStateFlow()

    private val _mine = MutableStateFlow<Pair<List<MyNote>, Int>?>(null)
    val mine: StateFlow<Pair<List<MyNote>, Int>?> = _mine.asStateFlow()

    private val _blocks = MutableStateFlow<List<Pair<Block, String?>>?>(null)
    val blocks: StateFlow<List<Pair<Block, String?>>?> = _blocks.asStateFlow()

    private fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun failure(e: Exception): String = (e as? LocalException)?.message ?: app.texts.getString(R.string.studio_cant_connect)

    // ---- placing a note ----

    /** Agreeing and listening, until a note is heard; cancelled with the note. */
    private var noteJob: Job? = null

    /** Starts placing a note: the terms first when they are new, then listening. */
    fun startNote() {
        noteJob?.cancel()
        noteJob = viewModelScope.launch { termsOrListen() }
    }

    private suspend fun termsOrListen() {
        try {
            val terms = hub.termsToAccept()
            if (terms != null) _step.value = NoteStep.Terms(terms) else listen()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _step.value = NoteStep.Idle
            tell(failure(e))
        }
    }

    fun acceptTerms(terms: Terms) {
        hub.acceptTerms(terms.version)
        noteJob?.cancel()
        noteJob = viewModelScope.launch { listen() }
    }

    private suspend fun listen() {
        _step.value = NoteStep.Listening
        val text = hub.recognizer.listen()
        if (text == null) {
            _step.value = NoteStep.Idle
            tell(app.texts.getString(R.string.notes_not_heard))
            return
        }
        _step.value = NoteStep.Confirm(NoteRecognizer.fit(text), app.noteSpotName())
    }

    /** Stops placing a note; while listening, the recognizer stops too and nothing is sent. */
    fun cancelNote() {
        noteJob?.cancel()
        _step.value = NoteStep.Idle
    }

    fun send(text: String, spotName: String?, ttl: NoteTtl) = viewModelScope.launch {
        val location = app.hereForNote()
        if (location == null) {
            _step.value = NoteStep.Idle
            tell(app.texts.getString(R.string.notes_no_place))
            return@launch
        }
        _step.value = NoteStep.Sending
        try {
            val placed = hub.place(text.trim(), location.first, location.second, spotName, ttl)
            tell(app.texts.getString(R.string.notes_placed, placed.remainingToday.toString()))
        } catch (e: Exception) {
            tell(failure(e))
        }
        _step.value = NoteStep.Idle
    }

    // ---- what is read out ----

    fun liked(reading: Reading.OfNote): Boolean = hub.liked(reading.note)

    fun like(reading: Reading.OfNote) {
        hub.like(reading.note)
        tell(app.texts.getString(R.string.notes_like_later))
    }

    /** Opens a studio: its audio again, counted as opened (API-LOCAL-MATERIALS `opened`). */
    fun open(reading: Reading) {
        hub.opened(reading)
        val audio = (reading as? Reading.OfStudio)?.audio ?: return
        viewModelScope.launch { hub.player.play(audio) }
    }

    fun report(reading: Reading, reason: ReportReason) = viewModelScope.launch {
        try {
            hub.report(reading, reason)
            tell(app.texts.getString(R.string.notes_reported))
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    fun block(reading: Reading.OfNote) = viewModelScope.launch {
        try {
            hub.block(reading.note)
            tell(app.texts.getString(R.string.notes_blocked))
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    // ---- settings ----

    fun setListenNotes(on: Boolean) = hub.settings.update { it.copy(listenNotes = on, explained = it.explained || on) }

    fun setListenStudios(on: Boolean) = hub.settings.update { it.copy(listenStudios = on, explained = it.explained || on) }

    fun loadMine() = viewModelScope.launch {
        try {
            _mine.value = hub.myNotes()
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    fun deleteNote(id: String) = viewModelScope.launch {
        try {
            hub.deleteNote(id)
            _mine.value = hub.myNotes()
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    fun loadBlocks() = viewModelScope.launch {
        try {
            _blocks.value = hub.blocks()
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    fun unblock(id: String) = viewModelScope.launch {
        try {
            hub.unblock(id)
            _blocks.value = hub.blocks()
        } catch (e: Exception) {
            tell(failure(e))
        }
    }

    companion object {
        const val TERMS_URL = "https://github.com/duwenji/yorisoi-platform/blob/main/docs/policies/notes-terms.md"
    }
}
