package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.kit.requests.Candidate
import io.github.duwenji.yorisoi.kit.requests.Candidates
import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.requests.Place
import io.github.duwenji.yorisoi.kit.requests.Request
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import io.github.duwenji.yorisoi.kit.requests.RequestLines
import io.github.duwenji.yorisoi.kit.requests.RequestReading
import io.github.duwenji.yorisoi.kit.requests.RequestReply
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException

/** Where a request stands (REQ-REQUESTS F-10): the screen shows it, and the map the candidates. */
sealed interface RequestState {
    data object Idle : RequestState

    /** The user's [words] are being turned into a request by the AI (段 2, F-13). */
    data class Reading(val words: String) : RequestState

    /** The words asked for nothing a map can answer: what can be asked for is said (F-14). */
    data class NotAKind(val kinds: List<RequestKind>) : RequestState

    /**
     * The words couldn't be turned into a request (F-13): the AI's answer wasn't readable twice, or [usedUp] the AI
     * couldn't be called (today's calls used up, none set up, no network). The screen shows the kinds' buttons.
     */
    data class Misread(val usedUp: Boolean = false) : RequestState

    data class Searching(val kind: RequestKind) : RequestState

    /** [widenedFrom] is the range first searched when the candidates come from the wider search (F-3). */
    data class Found(val request: Request, val candidates: List<Candidate>, val widenedFrom: Int? = null) : RequestState

    /** Nothing even over the wider [request] (F-18). */
    data class None(val request: Request) : RequestState

    /** The places couldn't be searched, or where the user is isn't known. */
    data class Failed(val request: Request) : RequestState
}

/**
 * Takes the user's requests (REQ-REQUESTS): searches the places ([search], kit-geo `SpotRepository.placesFor`) around
 * where the user is ([here]), chooses the candidates (kit-requests `Candidates`), searches once more over twice the
 * range when there are none (F-3), and gives the fixed line to [say] (F-17, F-18), which the app speaks in its turn
 * (D-10). Each request is [record]ed for the developer's record (F-23). A new request replaces the one in progress.
 *
 * The user's own words (段 2) go to [read], the AI (kit-llm `AiGateway.readRequest`), null where there is none; what
 * can be asked for in words is [inWords] (F-14).
 */
class RequestDesk(
    private val scope: CoroutineScope,
    private val search: suspend (Request, LatLon) -> RequestPlaces,
    private val here: () -> LatLon?,
    private val mover: Mover,
    private val say: (String) -> Unit,
    private val isHoliday: (LocalDate) -> Boolean = { false },
    private val record: (String, List<Pair<String, Any?>>) -> Unit = { _, _ -> },
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now(ZONE) },
    private val read: (suspend (String) -> String)? = null,
    val inWords: List<RequestKind> = emptyList(),
) {
    private val _state = MutableStateFlow<RequestState>(RequestState.Idle)
    val state: StateFlow<RequestState> = _state.asStateFlow()

    private var job: Job? = null

    /** A button's request (段 1). */
    fun ask(kind: RequestKind, entry: String = ENTRY_BUTTON): Job = ask(Request.of(kind, mover), entry)

    /** A request made otherwise (段 2: the words typed or said, turned into a request); [entry] tells how. */
    fun ask(request: Request, entry: String): Job {
        job?.cancel()
        _state.value = RequestState.Searching(request.kind)
        return scope.launch { answer(request, entry) }.also { job = it }
    }

    /** Whether words can be asked at all: an AI to read them is there. Whether it can be called today is the app's (F-16). */
    val takesWords: Boolean get() = read != null

    /**
     * The user's [words], typed or said ([entry] [ENTRY_TEXT] or [ENTRY_VOICE]), turned into a request by the AI and
     * searched (段 2, F-13, F-14). An answer that can't be read is asked for once more.
     */
    fun askWords(words: String, entry: String): Job {
        job?.cancel()
        val text = words.trim()
        _state.value = RequestState.Reading(text)
        return scope.launch { readWords(text, entry) }.also { job = it }
    }

    private suspend fun readWords(words: String, entry: String) {
        val reader = read
        var tries = 0
        var reading: RequestReading = RequestReading.Unreadable
        var usedUp = reader == null
        while (reader != null && tries < READ_TRIES && reading == RequestReading.Unreadable) {
            tries++
            reading = try {
                RequestReply.read(reader(words), mover)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No AI today (the limit, none set up) or no answer (the network): asking again won't help.
                usedUp = true
                break
            }
        }
        fun recordWords(outcome: String) = record(
            "request_words",
            listOf("entry" to entry, "chars" to words.codePointCount(0, words.length), "tries" to tries, "outcome" to outcome),
        )
        when (val r = reading) {
            is RequestReading.Read -> {
                recordWords("read")
                _state.value = RequestState.Searching(r.request.kind)
                answer(r.request, entry)
            }
            is RequestReading.NotAKind -> {
                recordWords("not_a_kind")
                _state.value = RequestState.NotAKind(inWords)
                say(RequestLines.canDo(inWords))
            }
            RequestReading.Unreadable -> {
                recordWords(if (usedUp) "unavailable" else "unreadable")
                _state.value = RequestState.Misread(usedUp)
            }
        }
    }

    /** The user chose a candidate on the map, to be led to it (F-20). */
    fun chose(candidate: Candidate) {
        record("request_chosen", listOf("id" to candidate.place.id, "number" to candidate.number, "distanceM" to candidate.place.distanceM.toInt()))
    }

    /** The candidates are taken off the map. */
    fun clear() {
        job?.cancel()
        _state.value = RequestState.Idle
    }

    private suspend fun answer(request: Request, entry: String) {
        val from = here()
        if (from == null) {
            finish(RequestState.Failed(request), RequestLines.failed(request), entry, null, 0)
            return
        }
        val now = clock()
        val date = now.toLocalDate()
        fun choose(r: Request, places: List<Place>) =
            Candidates.choose(places, r, now.toLocalDateTime(), isHoliday(date), isHoliday(date.minusDays(1)))

        val first = search(request, from)
        if (first.failed) {
            finish(RequestState.Failed(request), RequestLines.failed(request), entry, null, 0)
            return
        }
        val found = choose(request, first.places)
        if (found.isNotEmpty()) {
            finish(RequestState.Found(request, found), RequestLines.found(request, found), entry, first.source, first.places.size)
            return
        }
        val wide = request.widened()
        val second = search(wide, from)
        val again = if (second.failed) emptyList() else choose(wide, second.places)
        if (again.isEmpty()) {
            finish(RequestState.None(wide), RequestLines.none(wide), entry, second.source, second.places.size)
        } else {
            finish(RequestState.Found(wide, again, request.rangeM), RequestLines.found(wide, again, widenedFrom = request.rangeM), entry, second.source, second.places.size)
        }
    }

    private fun finish(state: RequestState, line: String, entry: String, source: SpotSource?, places: Int) {
        _state.value = state
        val request = when (state) {
            is RequestState.Found -> state.request
            is RequestState.None -> state.request
            is RequestState.Failed -> state.request
            else -> null
        }
        val candidates = (state as? RequestState.Found)?.candidates.orEmpty()
        record(
            "request",
            listOf(
                "entry" to entry,
                "kind" to request?.kind?.code,
                "conditions" to request?.conditions?.joinToString(",") { it.code },
                "unsupported" to request?.unsupported?.joinToString(","),
                "rangeM" to request?.rangeM,
                "source" to source?.name,
                "places" to places,
                "candidates" to candidates.size,
                "spoken" to candidates.take(Candidates.SPOKEN).joinToString(",") { it.place.id },
                "widened" to (state is RequestState.None || (state as? RequestState.Found)?.widenedFrom != null),
                "failed" to (state is RequestState.Failed),
            ),
        )
        say(line)
    }

    companion object {
        val ZONE: ZoneId = ZoneId.of("Asia/Tokyo")
        const val ENTRY_BUTTON = "button"
        const val ENTRY_VOICE = "voice"
        const val ENTRY_TEXT = "text"

        /** The AI is asked once, and once more when its answer can't be read (F-13). */
        const val READ_TRIES = 2
    }
}
