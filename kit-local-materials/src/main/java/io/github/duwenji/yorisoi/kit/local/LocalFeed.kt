package io.github.duwenji.yorisoi.kit.local

import io.github.duwenji.yorisoi.core.text.LanguageCheck
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.Geohash
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** What to give next: a note, or a studio with its audio when it has some. */
sealed interface Reading {
    /** What the companion says, the source first (REQ-STUDIO D-10). */
    val spoken: String

    /**
     * Written in another language than the app's (REQ-LANGUAGES D-9): shown on a card as it is, never read out
     * (nor its audio played), and not counted as heard.
     */
    val silent: Boolean

    data class OfNote(val note: Note, override val silent: Boolean = false) : Reading {
        override val spoken: String
            get() = localized(
                (note.spotName?.let { "${it}のそばで、" }.orEmpty()) + "この辺りを通った人の一言です。",
                "A word from someone who passed by here" + (note.spotName?.let { ", near $it" }.orEmpty()) + ". ",
                (note.spotName?.let { "在${it}附近，" }.orEmpty()) + "这是路过这里的人留下的一句话。",
                (note.spotName?.let { "$it 근처에서, " }.orEmpty()) + "이 근처를 지나간 사람의 한마디입니다. ",
            ) + note.text
    }

    data class OfStudio(val studio: Studio, val audio: File?, override val silent: Boolean = false) : Reading {
        override val spoken: String get() = localized(
            "${studio.providerName}からのお知らせです。", "A notice from ${studio.providerName}. ",
            "这是来自${studio.providerName}的通知。", "${studio.providerName}의 알림입니다. ",
        ).let { from ->
            // A paid one says so before anything else (REQ-STUDIO D-29).
            if (studio.ad) localized("広告です。", "This is an advertisement. ", "以下是广告。", "광고입니다. ") + from else from
        } + studio.text
    }
}

/** Where a studio's audio is kept on the device once fetched (API-LOCAL-MATERIALS D-22). */
fun interface ClipFetcher {
    /** The local file of [audio], fetched and checked against its SHA-256; null when it can't be. */
    suspend fun fetch(audio: StudioAudio): File?
}

/**
 * The studio for one walk or ride (kit-studio README「散歩・走行の間の流れ」): fetches the cells
 * around the user, keeps what is near, and hands out one thing at a time within the hourly limits.
 * Reactions wait in [memory] until [finish]. Paid studios are asked for only with [ads] (REQ-STUDIO D-35・D-36).
 */
class LocalFeed(
    private val api: LocalApi,
    private val memory: LocalMemory,
    private val clips: ClipFetcher? = null,
    private val settings: () -> LocalSettings,
    private val now: () -> Instant = Instant::now,
    ads: Boolean = false,
) {
    private val studioKinds = if (ads) StudioKind.entries.toSet() else setOf(StudioKind.OPEN, StudioKind.DESIGNATED)
    private val lock = Mutex()
    private var cellsKey: String? = null
    private var fetchedAt: Instant? = null
    private var refetchAfter: Duration = Duration.ofSeconds(DEFAULT_REFETCH_SEC)
    private var notes: List<Note> = emptyList()
    private var studios: List<Studio> = emptyList()
    private val audio = mutableMapOf<String, File>()
    private val readNotes = ArrayDeque<Instant>()
    private val readStudios = ArrayDeque<Instant>()
    private var cardAt: Instant? = null
    private var lat = Double.NaN
    private var lon = Double.NaN

    private val _heard = MutableStateFlow<List<Reading>>(emptyList())
    /** What was read out or shown on this walk or ride, newest last, for the screen. */
    val heard: StateFlow<List<Reading>> = _heard.asStateFlow()

    /** Sends what an earlier walk couldn't (API-LOCAL-MATERIALS ST-5). */
    suspend fun start() = flush()

    /** Sends this walk's reactions; what can't be sent waits for the next start. */
    suspend fun finish() = flush()

    private suspend fun flush() {
        while (true) {
            val pending = memory.pending()
            if (pending.isEmpty) return
            try {
                api.reactions(pending.heard, pending.opened, pending.liked)
            } catch (e: LocalException) {
                return
            }
            memory.sent(pending, now())
        }
    }

    /**
     * A new position: refetches when the cells around changed, or the studio's wait has passed.
     * Failures leave the last list; the walk goes on without the studio (API-LOCAL-MATERIALS エラー表).
     */
    suspend fun onLocation(lat: Double, lon: Double) = lock.withLock {
        this.lat = lat
        this.lon = lon
        val s = settings()
        if (!s.listenNotes && !s.listenStudios) {
            notes = emptyList()
            studios = emptyList()
            return@withLock
        }
        val cells = around(lat, lon, 6)
        val key = cells.sorted().joinToString(",") + "|${s.listenNotes}|${s.listenStudios}"
        val t = now()
        val due = fetchedAt?.let { Duration.between(it, t) >= refetchAfter } ?: true
        if (key == cellsKey && !due) return@withLock
        try {
            val list = api.cells(cells, s.listenNotes, if (s.listenStudios) studioKinds else emptySet())
            notes = list.notes
            studios = list.studios
            refetchAfter = Duration.ofSeconds(list.refetchAfterSec.toLong().coerceAtLeast(60))
            // Also those the channel in use can't read: fetching only its own would tell the server whose it is.
            for (p in list.studios) {
                val a = p.audio ?: continue
                if (p.id !in audio) clips?.fetch(a)?.let { audio[p.id] = it }
            }
        } catch (e: LocalException) {
            // too_many_requests and the like: tried again at the next cell or wait.
            if (e.code == "local_paused") {
                notes = emptyList()
                studios = emptyList()
            }
        }
        cellsKey = key
        fetchedAt = t
    }

    /** Where to choose around: a cue's spot or point; null for where the phone is (an idle cue). */
    data class Near(val lat: Double, val lon: Double)

    /**
     * The next studio in the cell of [near] (or of the phone), of [categories] when given, or null
     * (kit-local-materials README「選ぶ」): within its period and hours, once a day, at most
     * [STUDIOS_PER_HOUR] in the last hour. It counts as read once returned. One in another language than the
     * app's comes only when none can be read, as a [Reading.silent] card. [channel] is counted as the one that
     * read it ([Ref.channel]). One that names its publishers comes only when one of [publishers], the ids of the
     * channel in use, is among them (REQ-STUDIO D-27).
     */
    suspend fun nextStudio(
        categories: Set<String>? = null, near: Near? = null, channel: String? = null, publishers: Set<String> = emptySet(),
    ): Reading.OfStudio? = lock.withLock {
        val (lat, lon) = near?.let { it.lat to it.lon } ?: (this.lat to this.lon)
        if (lat.isNaN() || !settings().listenStudios) return@withLock null
        val t = now()
        trim(readStudios, t)
        val here6 = Geohash.encode(lat, lon, 6)
        val day = dayOf(t)
        val waiting = studios
            .filter { here6 in it.cells && !it.startsAt.isAfter(t) && it.endsAt.isAfter(t) && withinHours(it.hours, t) }
            .filter { categories == null || it.category in categories }
            .filter { mayRead(it, publishers) }
            .filter { !memory.studioHeardOn(it.id, day) }
            .sortedWith(compareBy<Studio> { it.cells.size }.thenBy { it.endsAt })
        val studio = if (readStudios.size < STUDIOS_PER_HOUR) waiting.firstOrNull { !foreign(it.text) } else null
        if (studio != null) {
            memory.markStudioHeard(studio.id, day, t, channel)
            readStudios.addLast(t)
            return@withLock Reading.OfStudio(studio, audio[studio.id]).also(::record)
        }
        if (!cardDue(near, t)) return@withLock null
        val card = waiting.firstOrNull { foreign(it.text) } ?: return@withLock null
        memory.markStudioShown(card.id, day, t)
        cardAt = t
        Reading.OfStudio(card, audio = null, silent = true).also(::record)
    }

    /**
     * The next note in the cells around [near] (or the phone), or null: not one of mine, not read
     * before, at most [NOTES_PER_HOUR] in the last hour. It counts as read once returned. One in another
     * language comes as [nextStudio]'s do.
     */
    suspend fun nextNote(near: Near? = null): Reading.OfNote? = lock.withLock {
        val (lat, lon) = near?.let { it.lat to it.lon } ?: (this.lat to this.lon)
        if (lat.isNaN() || !settings().listenNotes) return@withLock null
        val t = now()
        trim(readNotes, t)
        val near7 = around(lat, lon, 7).toSet()
        val waiting = notes.filter { it.cell in near7 && !it.mine && it.expiresAt.isAfter(t) && !memory.noteHeard(it.id) }
        val note = if (readNotes.size < NOTES_PER_HOUR) waiting.firstOrNull { !foreign(it.text) } else null
        if (note != null) {
            memory.markNoteHeard(note.id, t)
            readNotes.addLast(t)
            return@withLock Reading.OfNote(note).also(::record)
        }
        if (!cardDue(near, t)) return@withLock null
        val card = waiting.firstOrNull { foreign(it.text) } ?: return@withLock null
        memory.markNoteShown(card.id, t)
        cardAt = t
        Reading.OfNote(card, silent = true).also(::record)
    }

    /** Whether a channel of [publishers] may read [studio] out: a paid one always names who may (REQ-STUDIO D-28). */
    private fun mayRead(studio: Studio, publishers: Set<String>): Boolean {
        if (studio.ad && StudioKind.AD !in studioKinds) return false
        val named = studio.publishers ?: return !studio.ad
        return named.any { it in publishers }
    }

    private fun foreign(text: String) = LanguageCheck.isForeign(text, Languages.current)

    /**
     * Whether a card without a voice may come: one in [CARD_GAP], as no speech paces them, and never for a
     * spot's or a point's cue, whose next candidate speaks instead.
     */
    private fun cardDue(near: Near?, t: Instant): Boolean =
        near == null && cardAt?.let { Duration.between(it, t) < CARD_GAP } != true

    private fun trim(read: ArrayDeque<Instant>, t: Instant) {
        val hourAgo = t.minus(Duration.ofHours(1))
        while (read.firstOrNull()?.isBefore(hourAgo) == true) read.removeFirst()
    }

    /** A note or studio opened on the screen (API-LOCAL-MATERIALS `opened`). */
    fun opened(reading: Reading) = memory.markOpened(refOf(reading), now())

    fun like(note: Note) = memory.like(note.id, now())

    /** Leaves out the notes of a blocked author until the next fetch brings the list without them. */
    suspend fun dropNote(noteId: String) = lock.withLock { notes = notes.filter { it.id != noteId } }

    private fun record(reading: Reading) {
        _heard.value = _heard.value + reading
    }

    companion object {
        const val NOTES_PER_HOUR = 10
        const val STUDIOS_PER_HOUR = 2
        val CARD_GAP: Duration = Duration.ofMinutes(10)
        private const val DEFAULT_REFETCH_SEC = 300L
        private val JAPAN: ZoneId = ZoneId.of("Asia/Tokyo")

        /** The day in Japan, `yyyy-MM-dd`: a studio is read once a day. */
        fun dayOf(t: Instant): String = ZonedDateTime.ofInstant(t, JAPAN).toLocalDate().toString()

        fun refOf(reading: Reading): Ref = when (reading) {
            is Reading.OfNote -> Ref.note(reading.note.id)
            is Reading.OfStudio -> Ref.studio(reading.studio.id)
        }

        /** Whether [t] is within a studio's reading hours in Japan (none: any time). */
        fun withinHours(hours: Hours?, t: Instant): Boolean {
            if (hours == null) return true
            val time = ZonedDateTime.ofInstant(t, JAPAN).toLocalTime().toString().take(5)
            return time >= hours.from && time < hours.to
        }

        /** The cell of [precision] the point is in, and the eight around it. */
        fun around(lat: Double, lon: Double, precision: Int): List<String> {
            val bits = precision * 5
            val dLon = 360.0 / (1L shl ((bits + 1) / 2))
            val dLat = 180.0 / (1L shl (bits / 2))
            return (-1..1).flatMap { y -> (-1..1).map { x -> Geohash.encode((lat + y * dLat).coerceIn(-89.999999, 89.999999), wrap(lon + x * dLon), precision) } }.distinct()
        }

        private fun wrap(lon: Double): Double = ((lon + 540.0) % 360.0) - 180.0
    }
}
