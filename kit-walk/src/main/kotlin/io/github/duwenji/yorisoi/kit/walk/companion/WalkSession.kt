package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.channel.material.CueFire
import android.location.Location
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.LocalEvent
import io.github.duwenji.yorisoi.kit.walk.history.WalkLocalEvent
import io.github.duwenji.yorisoi.kit.walk.history.SpotVisit
import io.github.duwenji.yorisoi.kit.walk.history.StationSegment
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeKind
import io.github.duwenji.yorisoi.kit.companion.RidingChange
import io.github.duwenji.yorisoi.kit.companion.RidingDetector
import io.github.duwenji.yorisoi.kit.companion.RidingFix
import io.github.duwenji.yorisoi.kit.walk.history.RouteSpan
import io.github.duwenji.yorisoi.kit.companion.ChatTopic
import io.github.duwenji.yorisoi.kit.companion.SaidLines

/** Mutable state of the walk in progress. Owned and mutated by the walk service only. */
class WalkSession(
    val startedAt: Long = System.currentTimeMillis(),
    val plan: WalkPlan = WalkPlan(),
) {
    val id: Long = startedAt
    var distanceM = 0.0
        private set
    private var lastCounted: Location? = null
    private val route = mutableListOf<LatLon>()

    /**
     * The speed above which the user is riding a vehicle: a bicycle's is above walking's (platform RIDING R-1・R-12),
     * so a walk by bicycle isn't taken for a ride.
     */
    private val ridingKmh = if (plan.transport == Transport.BICYCLE) BICYCLE_RIDING_KMH else RIDING_KMH

    /** Telling a ride from the speed (platform RIDING R-1・R-2). */
    private val ridingDetector = RidingDetector(enterKmh = ridingKmh)

    /** Whether the user is riding a vehicle now (platform RIDING). */
    val riding: Boolean get() = ridingDetector.riding

    /** How far the user went by vehicle: not walked, so not in [distanceM] (platform RIDING R-5). */
    var ridingDistanceM = 0.0
        private set

    /** The parts of the route gone by vehicle, ended ones; and where the one under way began (R-9). */
    private val rides = mutableListOf<RouteSpan>()
    private var rideFrom: Int? = null

    /** The steps counted lately, so a ride told late moves them over (R-5). */
    private data class Step(val at: Long, val metres: Double, val kmh: Double, val routeIndex: Int, val riding: Boolean)
    private var lastStepAt: Long? = null
    private val recentSteps = ArrayDeque<Step>()
    val visits = mutableListOf<SpotVisit>()

    /** A channel's cues shown on this walk, by key (API-CHANNEL-PACKAGE `repeat: oncePerWalk`). */
    val shownCues = mutableSetOf<String>()

    /** Spots already talked about during this walk; each is mentioned once per walk. */
    val talkedAbout = mutableSetOf<String>()

    /**
     * Spots a cue names, by id, and when each first came within reach on this walk: kept a while for the cue to be said
     * (REQ-CHANNEL-CONTROLS F-9a).
     */
    val cueReached = mutableMapOf<String, Long>()

    /**
     * Point cues come into, and when, in that order: kept a while after the user leaves the point, for one held back
     * by a talk to be said after it (REQ-CHANNEL-CONTROLS F-9a).
     */
    val pointsReached = mutableListOf<Pair<CueFire, Long>>()

    /** Spots told of ahead on this walk (platform REQ-NEARBY-TALK F-11): once each, and so said when arriving. */
    val previewed = mutableSetOf<String>()

    /** Spots whose narration was made ahead on this walk, to review before arriving (platform TALK-QUALITY C-5 ③): once each. */
    val madeAhead = mutableSetOf<String>()

    /** When a chat was last tried, and the chats' topics so far, oldest first (platform REQ-NEARBY-TALK F-15). */
    var lastChatAt = 0L
    val chatTopics: List<ChatTopic> get() = _chatTopics
    private val _chatTopics = mutableListOf<ChatTopic>()
    private val chatTimes = mutableListOf<Long>()

    /** A chat on [topic] was said at [now]. */
    fun chatSaid(topic: ChatTopic, now: Long) {
        _chatTopics += topic
        chatTimes += now
    }

    /** How long ago, at [now], each topic was last said (platform REQ-RICH-TALK F-17). */
    fun chatSaidAgo(now: Long): Map<ChatTopic, Long> =
        _chatTopics.zip(chatTimes).associate { (topic, at) -> topic to now - at }

    /** The calendar facts told on this walk, by id (platform REQ-KOYOMI F-12). */
    val calendarTalked = mutableSetOf<String>()

    /** The local events around, from the operator's tiles (platform REQ-LOCAL-EVENTS F-23); empty on a channel that doesn't talk of them. */
    var localEvents: List<LocalEvent> = emptyList()

    /** The local events talked of or told of ahead on this walk, in order: each once (F-24, F-26), and kept with the walk (F-32). */
    val eventsTold = mutableListOf<WalkLocalEvent>()
    val eventsTalked: Set<String> get() = eventsTold.mapTo(mutableSetOf()) { it.id }

    fun tell(event: LocalEvent, how: String, at: Long) {
        eventsTold += WalkLocalEvent(event.id, event.name, event.source.publisher, event.source.dataset, event.source.license, how, at)
    }

    /** The season's songs played on this walk, and when the last one was (platform REQ-NEARBY-TALK F-23). */
    var songsPlayed = 0
    var lastSongAt = 0L

    /** When the companion last started saying anything (a tick cue's `gapMin` counts from it). */
    var lastSpokeAt = startedAt

    /**
     * When the air last went free (speech, a season's song or a studio's audio all ended), and whether
     * something has gone on air since: the silence before the next word counts from it (platform REQ-NEARBY-TALK D-7).
     */
    var airFreeAt = startedAt
        private set
    var airBusy = false
        private set

    /** Notes whether something is on air; true when the air has just gone free. */
    fun noteAir(onAir: Boolean, now: Long): Boolean {
        if (onAir) {
            airBusy = true
            return false
        }
        if (!airBusy) return false
        airBusy = false
        airFreeAt = now
        return true
    }

    /** How long it has been quiet, or null while something is on air (or about to be). */
    fun silentMs(now: Long): Long? = if (airBusy) null else now - airFreeAt

    /** When a card without a voice was last shown (platform REQ-LANGUAGES D-9); null when none was. */
    private var silentCardAt: Long? = null

    fun silentCardShown(now: Long) {
        silentCardAt = now
    }

    /**
     * Whether such a card is still to be read: no small talk (a chat, a song, a topic's next part, a tick cue)
     * takes its place yet. What can't wait (a spot, the weather, a facility) does. The silence counts on meanwhile.
     */
    fun silentCardUp(now: Long): Boolean = silentCardAt?.let { now - it < SILENT_CARD_MS } == true

    /**
     * A chat made ahead (platform REQ-NEARBY-TALK D-22・F-36), with its credit and when it was made: a topic's first
     * part, and the [rest] said after it with a short gap (platform TALK-QUALITY S-2・S-3).
     */
    data class KeptChat(
        val text: String,
        val topic: ChatTopic,
        val credit: String?,
        val at: Long,
        val rest: List<String> = emptyList(),
        /** The town, river or road a [ChatTopic.PLACE] chat tells of (platform REQ-RICH-TALK F-16), and its credits. */
        val area: KeptArea? = null,
    )

    /** The area of a kept chat: its id and name, and the credits of the 参考の文章 it was told from. */
    data class KeptArea(val id: String, val name: String, val credits: List<LineSource>, val grounds: List<String>)

    /**
     * A part to say a short gap after the last line (platform TALK-QUALITY S-3・S-4): a spot's more after its
     * narration (with where the spot is, REQ-NEARBY-TALK F-39), or the next part of a chat's topic (no place).
     */
    data class KeptMore(val text: String, val spotName: String?, val lat: Double?, val lon: Double?, val credit: String?)

    private val keptChats = ArrayDeque<KeptChat>()
    private val keptMore = ArrayDeque<KeptMore>()

    /** Whether chats are being made ahead now, so they aren't asked for twice. */
    var makingChats = false

    val keptChatCount: Int get() = keptChats.size

    fun keepChats(chats: List<KeptChat>) {
        keptChats += chats
    }

    /**
     * The next chat kept, if one is still fresh; older ones are dropped. While [stopped], one told from 参考の文章
     * ([ChatTopic.STOPPED_FIRST]) comes first (platform REQ-RICH-TALK F-25). Without what was said already on this
     * walk ([unsaid]); a chat with nothing else is passed over.
     */
    fun takeChat(now: Long, stopped: Boolean = false): KeptChat? {
        keptChats.removeAll { now - it.at > KEPT_CHAT_MS }
        while (true) {
            val first = if (stopped) keptChats.indexOfFirst { it.topic in ChatTopic.STOPPED_FIRST } else -1
            val chat = (if (first > 0) keptChats.removeAt(first) else keptChats.removeFirstOrNull()) ?: return null
            val parts = (listOf(chat.text) + chat.rest).map(::unsaid).filter { it.isNotBlank() }
            if (parts.isNotEmpty()) return chat.copy(text = parts.first(), rest = parts.drop(1))
        }
    }

    private val said = SaidLines()

    /** [text] without the sentences said already on this walk (platform REQ-NEARBY-TALK F-16); empty when nothing is left. */
    fun unsaid(text: String): String = said.unsaid(text)

    /** The areas talked of on this walk (platform REQ-RICH-TALK F-15): not chosen again. */
    val areasTalked: MutableSet<String> = mutableSetOf()

    /** The areas of the chats kept and not yet said: a break may tell one of them at length instead (F-26 ①). */
    fun keptAreaIds(): Set<String> = keptChats.mapNotNullTo(mutableSetOf()) { it.area?.id }

    /** Drops the kept chat on [areaId], told at length on a break instead (F-26 ①). */
    fun dropKeptArea(areaId: String) {
        keptChats.removeAll { it.area?.id == areaId }
    }

    /** When the break began, while one lasts [TalkDecider.REST_MINUTES] or more; else null (platform REQ-RICH-TALK F-26). */
    fun breakSince(now: Long = System.currentTimeMillis()): Long? = restSince.takeIf { restMinutes(now) >= TalkDecider.REST_MINUTES }

    /** The break ([breakSince]) a place was told at length on: once a break (F-26 ①). */
    var longPlaceBreak: Long? = null

    /** After a spot, a facility or the weather came up, the chats made before are no longer of the moment. */
    fun dropKeptChats() = keptChats.clear()

    /** On a vehicle the last spot's lines are of a place left behind (platform RIDING R-7). */
    fun dropKeptMore() = keptMore.clear()

    /** When the last part was said: a topic's parts go on within [PART_KEPT_MS] of each other (S-8). */
    private var lastPartAt = 0L

    /** Whether a part waits to be said after a short gap (S-3). */
    val hasMore: Boolean get() = keptMore.isNotEmpty()

    /** A chat's [KeptChat.rest] after its first part was said: they go on before any other chat (S-3・S-8). */
    fun keepRest(chat: KeptChat, now: Long) {
        keptMore.clear()
        keptMore += chat.rest.map { KeptMore(it, null, null, null, chat.credit) }
        lastPartAt = now
    }

    /** The app's language changed: what was kept is in the one before (platform REQ-LANGUAGES F-2). Returns how many went. */
    fun dropKeptForLanguage(): Int = (keptChats.size + keptMore.size).also {
        keptChats.clear()
        keptMore.clear()
    }

    /** The lines to say after a spot's narration; a new spot's replace those of the last. */
    fun keepMore(more: List<KeptMore>, now: Long = System.currentTimeMillis()) {
        keptMore.clear()
        keptMore += more
        lastPartAt = now
    }

    /**
     * The next part: a spot's, unless [distanceM] says the user is now far from it (F-39); none once [PART_KEPT_MS]
     * passed since the last part (S-8).
     */
    fun takeMore(now: Long = System.currentTimeMillis(), distanceM: (lat: Double, lon: Double) -> Double): KeptMore? {
        val next = keptMore.firstOrNull() ?: return null
        val far = next.lat != null && next.lon != null && distanceM(next.lat, next.lon) > KEPT_MORE_M
        if (far || now - lastPartAt > PART_KEPT_MS) {
            keptMore.clear()
            return null
        }
        lastPartAt = now
        return keptMore.removeFirst()
    }
    var lastSpotTalkAt = 0L

    /** The quiet span the record is in (platform REQ-REQUESTS F-39), its `why` and since when; null when none. */
    var quietWhy: String? = null
    var quietSince: Long? = null
    var lastMilestoneAt = startedAt
    var lastMilestoneDistanceM = 0.0

    private var restAnchor: Location? = null
    private var restSince = 0L
    var restRemarked = false
        private set

    /** A regional channel was told of on this walk: one a walk (platform REQ-REGIONAL-CHANNELS F-10). */
    var regionalTold = false

    /** Whether the companion has mentioned the coming sunset; once per walk. */
    var sunsetWarned = false

    /** When each kind of weather change was last warned about. */
    val weatherWarnedAt = mutableMapOf<WeatherChangeKind, Long>()

    /** Facilities mentioned on this walk (each once), and when each need last came up. */
    val mentionedFacilities = mutableSetOf<String>()
    val facilityMentionAt = mutableMapOf<FacilityNeed, Long>()

    /** Recent lines, so the model can avoid repeating itself. */
    val recentLines = ArrayDeque<String>()

    /** The channels used on this walk, in order (docs/design/channels.md「記録」). */
    val stations = mutableListOf<StationSegment>()

    /** When the user last switched channels mid-walk; 0 if they haven't. */
    var stationSwitchedAt = 0L
        private set

    /** The new channel's greeting, to be said before anything else but weather warnings. */
    var pendingGreeting: String? = null

    /** The channel chosen mid-walk still has its cues for being chosen to show, after its greeting. */
    var pendingSelect = false

    /** The channel the walk starts on; a switch later goes through [switchStation]. */
    fun startStation(key: String) {
        stations += StationSegment(key, startedAt)
    }

    /** Moves to another channel: what was said and where carries over, only the voice changes. */
    fun switchStation(key: String, greeting: String?, now: Long = System.currentTimeMillis()) {
        if (stations.lastOrNull()?.station == key) return
        stations += StationSegment(key, now)
        stationSwitchedAt = now
        pendingGreeting = greeting
    }

    /** Right after a switch the greeting has the floor; spot talks and small talk wait a moment. */
    fun justSwitched(now: Long = System.currentTimeMillis()): Boolean =
        stationSwitchedAt > 0 && now - stationSwitchedAt < SWITCH_QUIET_MS

    fun elapsedMs(now: Long = System.currentTimeMillis()) = now - startedAt

    /**
     * Adds movement to the distance walked, or gone by vehicle while riding, ignoring GPS jitter and
     * poor fixes; returns that the user got on or off a vehicle (platform RIDING).
     */
    fun onLocation(location: Location): RidingChange? {
        if (location.hasAccuracy() && location.accuracy > MAX_ACCURACY_M) return null
        val at = location.time.takeIf { it > 0 } ?: System.currentTimeMillis()
        val change = ridingDetector.update(RidingFix(at, location.latitude, location.longitude, location.accuracy, location.speed.takeIf { location.hasSpeed() }))
        val last = lastCounted
        if (last == null) {
            lastCounted = location
            route += LatLon(location.latitude, location.longitude)
        } else {
            val step = last.distanceTo(location).toDouble()
            if (step >= MIN_STEP_M) {
                if (riding) ridingDistanceM += step else distanceM += step
                lastCounted = location
                val index = if (route.size < MAX_ROUTE_POINTS) route.size.also { route += LatLon(location.latitude, location.longitude) } else -1
                val kmh = lastStepAt?.takeIf { at > it }?.let { step / (at - it) * 3600.0 } ?: 0.0
                recentSteps.addLast(Step(at, step, kmh, index, riding))
                lastStepAt = at
            }
        }
        while (recentSteps.isNotEmpty() && at - recentSteps.first().at > STEPS_KEPT_MS) recentSteps.removeFirst()
        change?.let(::onRidingChange)
        trackRest(location)
        return change
    }

    /**
     * The detector tells a ride some time after it began and an end some time after it: the steps of
     * that time move over (R-5), and the ride's part of the route starts or ends where they began (R-9).
     */
    private fun onRidingChange(change: RidingChange) {
        val since = change.timeMs - if (change.riding) RIDE_TOLD_LATE_MS else RIDE_END_TOLD_LATE_MS
        // Only the steps as fast as a vehicle (or, getting off, slower) move over.
        val moves = { it: Step -> it.at >= since && it.riding != change.riding && (it.kmh > ridingKmh) == change.riding }
        val moved = recentSteps.filter(moves)
        moved.forEach {
            if (change.riding) { distanceM -= it.metres; ridingDistanceM += it.metres } else { ridingDistanceM -= it.metres; distanceM += it.metres }
        }
        val first = moved.firstOrNull { it.routeIndex >= 0 }?.routeIndex
        val point = ((first ?: route.size) - 1).coerceAtLeast(0)
        if (change.riding) {
            rideFrom = point
        } else {
            rideFrom?.let { from -> if (point > from) rides += RouteSpan(from, point) }
            rideFrom = null
        }
        val kept = recentSteps.map { if (moves(it)) it.copy(riding = change.riding) else it }
        recentSteps.clear()
        recentSteps.addAll(kept)
    }

    /** The parts of the route gone by vehicle, the one under way too. */
    fun ridingSpans(): List<RouteSpan> =
        rides + listOfNotNull(rideFrom?.let { from -> RouteSpan(from, route.lastIndex).takeIf { route.lastIndex > from } })

    /** How many points of the route walked so far have been recorded; grows as the user walks. */
    val routeSize: Int get() = route.size

    /** The route walked so far, every recorded point (a copy). */
    fun walkedRoute(): List<LatLon> = route.toList()

    /** The route walked so far, cut down to at most [maxPoints] evenly spread points; ends at the latest one. */
    fun routeSketch(maxPoints: Int): List<LatLon> = RouteGeometry.thin(route, maxPoints)

    /** Minutes the user has stayed within [REST_RADIUS_M], or 0 if moving. */
    fun restMinutes(now: Long = System.currentTimeMillis()): Int =
        if (restAnchor == null) 0 else ((now - restSince) / 60_000).toInt()

    fun markRestRemarked() {
        restRemarked = true
    }

    fun remember(line: String) {
        recentLines.addLast(line)
        said.add(line)
        while (recentLines.size > 4) recentLines.removeFirst()
        lastSpokeAt = System.currentTimeMillis()
        // On air from now: the silence starts over only once this line has ended.
        airBusy = true
    }

    fun toRecord(endedAt: Long = System.currentTimeMillis()) = WalkRecord(
        id = id, startedAt = startedAt, endedAt = endedAt, distanceM = distanceM,
        route = route.toList(), visits = visits.toList(), stations = stations.toList(),
        plan = plan, localEvents = eventsTold.toList(),
        rides = ridingSpans(), ridingDistanceM = ridingDistanceM,
    )

    private fun trackRest(location: Location) {
        val anchor = restAnchor
        if (anchor == null || anchor.distanceTo(location) > REST_RADIUS_M) {
            restAnchor = location
            restSince = location.time.takeIf { it > 0 } ?: System.currentTimeMillis()
            restRemarked = false
        }
    }

    companion object {
        /** The short gap between the parts of one topic or a narration and its more (platform TALK-QUALITY S-3). */
        const val PART_GAP_MS = 5_000L

        /** How long a card without a voice is left to be read before the next small talk. */
        const val SILENT_CARD_MS = 10_000L

        private const val MAX_ACCURACY_M = 50f
        private const val MIN_STEP_M = 8f
        private const val REST_RADIUS_M = 30f
        private const val MAX_ROUTE_POINTS = 3000
        private const val SWITCH_QUIET_MS = 60_000L

        /** Faster than this, kept up, is a vehicle; slower than half of it again, off (platform RIDING R-1・R-2). */
        private const val RIDING_KMH = 12.0

        /** On a walk by bicycle, as CycleGuide tells a vehicle from a bicycle (platform RIDING R-12). */
        private const val BICYCLE_RIDING_KMH = 40.0

        /** How long before it is told a ride began, at most: the speed's window and the 30 seconds it holds. */
        private const val RIDE_TOLD_LATE_MS = 90_000L

        /** How long before it is told a ride ended, at most: the speed's window and the two minutes it stays low. */
        private const val RIDE_END_TOLD_LATE_MS = 180_000L
        private const val STEPS_KEPT_MS = 5 * 60_000L

        /**
         * A chat made ahead is said within this long, else dropped (platform REQ-NEARBY-TALK D-22・F-36): a bundle is
         * three topics of a few parts, so the third comes four or five minutes on (TALK-QUALITY S-8).
         */
        private const val KEPT_CHAT_MS = 10 * 60_000L

        /** A topic's parts go on within this long of each other, else the rest is dropped (TALK-QUALITY S-8). */
        private const val PART_KEPT_MS = 5 * 60_000L

        /** A spot's more is said within this far of it, else dropped (platform REQ-NEARBY-TALK D-23・F-38). */
        private const val KEPT_MORE_M = 300.0
    }
}
