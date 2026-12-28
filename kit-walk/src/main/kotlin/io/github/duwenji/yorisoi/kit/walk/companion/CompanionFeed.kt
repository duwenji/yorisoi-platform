package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.walk.history.RouteSpan
import io.github.duwenji.yorisoi.kit.walk.history.WalkTrack
import io.github.duwenji.yorisoi.kit.walk.material.CueDetail
import io.github.duwenji.yorisoi.kit.channel.material.Material
import io.github.duwenji.yorisoi.kit.channel.report.ReportTarget
import io.github.duwenji.yorisoi.kit.local.Reading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A line the companion said, as shown in the app. A channel's cue may add an [image] (a card's),
 * the [credit] of its material, and a [detail] the user opens by tapping.
 */
data class Utterance(
    val at: Long,
    val text: String,
    val spotName: String? = null,
    val image: Material? = null,
    val credit: String? = null,
    val detail: CueDetail? = null,
    /** The channel in use when it was said, for a report (platform AI-ROLES H-11). */
    val channel: ReportTarget? = null,
    /** A studio or a note read out, people's own words and not the companion's (platform MATERIALS D-38). */
    val local: Reading? = null,
    /** Where a researched line's facts came from (platform AGENT A-31): shown under it, each opening its page. */
    val sources: List<LineSource> = emptyList(),
)

/**
 * One source of a line: who put it out, the page's title and link, and its date when known. A 参考の文章's carries its
 * [license], and [adapted] when the line is the AI's rewording of a Wikipedia article (platform REQ-SPOT-REFERENCES F-21・D-9).
 */
data class LineSource(val name: String, val title: String?, val url: String?, val date: String?, val license: String? = null, val adapted: Boolean = false) {
    val label: String get() = if (license == null) {
        listOfNotNull(name, title, date).joinToString("・")
    } else {
        "$name『$title』" + (if (adapted) io.github.duwenji.yorisoi.core.text.localized("をもとに AI が言い換え", ", reworded by the AI", "（由 AI 改写）", "(AI가 바꾸어 씀)") else "") + "（$license）"
    }

    companion object {
        /** The credit of a 参考の文章 (F-21): its publisher, the article's or the list's name, its page and its license. */
        fun of(ref: io.github.duwenji.yorisoi.kit.geo.SpotRef) = LineSource(ref.publisher, ref.title, ref.url, null, ref.licenseLabel, adapted = ref.isWikipedia)
    }
}

/** Live walk figures for the UI; null while not walking. */
data class LiveWalk(val startedAt: Long, val distanceM: Double, val spotCount: Int)

/** What the walk service publishes for the UI: live stats and the companion's recent lines. */
class CompanionFeed {
    private val _live = MutableStateFlow<LiveWalk?>(null)
    val live: StateFlow<LiveWalk?> = _live.asStateFlow()

    private val _lines = MutableStateFlow<List<Utterance>>(emptyList())
    /** Newest first. */
    val lines: StateFlow<List<Utterance>> = _lines.asStateFlow()

    private val _weather = MutableStateFlow<Weather?>(null)
    /** The latest weather while walking (fetched every 15 minutes); null outside walk mode. */
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private val _talkedAbout = MutableStateFlow<Set<String>>(emptySet())
    /** Spot ids talked about during the current walk. */
    val talkedAbout: StateFlow<Set<String>> = _talkedAbout.asStateFlow()

    private val _previewed = MutableStateFlow<Set<String>>(emptySet())

    /** The spots told of ahead on this walk (platform REQ-NEARBY-TALK F-11). */
    val previewed: StateFlow<Set<String>> = _previewed.asStateFlow()

    /** The spots this walk's lines have named (platform REQ-NEARBY-TALK F-6): a chat doesn't pick them again. */
    @Volatile
    var named: Set<String> = emptySet()
        private set

    /** A line named [ids]. */
    fun name(ids: Set<String>) {
        named = named + ids
    }

    private val _guiding = MutableStateFlow<Poi?>(null)
    /** The spot the current walk last introduced; the map shows the way to it. Null outside walk mode. */
    val guiding: StateFlow<Poi?> = _guiding.asStateFlow()

    private val _track = MutableStateFlow(WalkTrack.NONE)
    /** The way gone so far on the current walk, for the map, the parts by vehicle apart (platform RIDING R-9); none outside walk mode. */
    val track: StateFlow<WalkTrack> = _track.asStateFlow()
    private var trackRides: List<RouteSpan> = emptyList()

    private val _riding = MutableStateFlow(false)
    /** Whether the user is riding a vehicle now (platform RIDING): the spot's narration says so. */
    val riding: StateFlow<Boolean> = _riding.asStateFlow()

    private val _bicycle = MutableStateFlow(false)
    /** Whether this walk is by bicycle (the plan's transport, platform RIDING R-14): the spot's narration says so. */
    val bicycle: StateFlow<Boolean> = _bicycle.asStateFlow()

    fun startWalk(session: WalkSession) {
        _lines.value = emptyList()
        _track.value = WalkTrack.NONE
        trackRides = emptyList()
        _talkedAbout.value = emptySet()
        _previewed.value = emptySet()
        named = emptySet()
        _guiding.value = null
        _bicycle.value = session.plan.transport == Transport.BICYCLE
        update(session)
    }

    fun update(session: WalkSession) {
        _live.value = LiveWalk(session.startedAt, session.distanceM, session.visits.size)
        _talkedAbout.value = session.talkedAbout.toSet()
        _previewed.value = session.previewed.toSet()
        _riding.value = session.riding
        // Points are added only every few meters; copy the route only when it has grown, or a ride began or ended.
        val rides = session.ridingSpans()
        if (session.routeSize != _track.value.route.size || rides != trackRides) {
            _track.value = WalkTrack.of(session.walkedRoute(), rides)
            trackRides = rides
        }
    }

    fun endWalk() {
        _live.value = null
        _riding.value = false
        _bicycle.value = false
        _weather.value = null
        _guiding.value = null
        _track.value = WalkTrack.NONE
        trackRides = emptyList()
    }

    fun updateWeather(weather: Weather?) {
        _weather.value = weather
    }

    fun guide(spot: Poi) {
        _guiding.value = spot
    }

    /** The channel in use now, stamped on each line as it is added. */
    var channel: () -> ReportTarget? = { null }

    /** Forgets the last walk's lines, once the user has looked back on them. */
    fun clearLines() {
        _lines.value = emptyList()
    }

    fun add(line: Utterance) = _lines.update { (listOf(line.copy(channel = line.channel ?: channel())) + it).take(MAX_LINES) }

    private val _opened = MutableStateFlow<CueDetail?>(null)
    /** The cue detail the user opened from a card or a notification; null when none is open. */
    val opened: StateFlow<CueDetail?> = _opened.asStateFlow()

    fun open(detail: CueDetail) {
        _opened.value = detail
    }

    /** Opens the detail of a line still in the feed (a notification's); a detail gone from it is not opened. */
    fun open(id: String) {
        _lines.value.firstNotNullOfOrNull { it.detail?.takeIf { d -> d.id == id } }?.let(::open)
    }

    fun close() {
        _opened.value = null
    }

    private companion object {
        const val MAX_LINES = 30
    }
}
