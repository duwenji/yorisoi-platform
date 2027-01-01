package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.channel.remote.RegionalNotice
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.kit.companion.TalkEngine
import io.github.duwenji.yorisoi.kit.companion.TalkGates
import io.github.duwenji.yorisoi.kit.companion.TalkRule
import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.NearbyLocalEvent
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.map.DestinationMode
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.channel.material.CueFire
import io.github.duwenji.yorisoi.kit.walk.settings.TalkLevel
import io.github.duwenji.yorisoi.kit.walk.settings.Threshold
import io.github.duwenji.yorisoi.kit.walk.settings.Thresholds
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChange
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeKind
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeDetector
import io.github.duwenji.yorisoi.kit.companion.ChatTopic

/**
 * A spot within reach of the user, as the walk service sees it.
 *
 * @param alreadyThisWalk talked about on this walk already (by id, or the same place by name)
 * @param visitedBefore told of on an earlier walk: a "welcome back" rather than a guide
 * @param visitedRecently visited on an earlier walk less than a day ago: not talked about again (platform REQ-FREQUENT-WAYS F-10)
 * @param cue the channel's cue for this spot that would fire now, if any
 * @param cueReachedAt when the spot first came within [TalkDecider.ANNOUNCE_RADIUS_M] with its cue on this walk: it is
 *   kept a while after the user moves on, so a talk on air then doesn't lose it (REQ-CHANNEL-CONTROLS F-9a)
 * @param previewed told of ahead on this walk (platform REQ-NEARBY-TALK F-11): it is in the list up to
 *   [TalkDecider.PREVIEWED_REACH_M], and said on coming to it without waiting for the gap between spot talks
 */
data class NearbySpot(
    val poi: Poi,
    val distanceM: Float,
    val alreadyThisWalk: Boolean,
    val visitedBefore: Boolean,
    val cue: CueFire? = null,
    val planned: Boolean = false,
    val visitedRecently: Boolean = false,
    val cueReachedAt: Long? = null,
    val previewed: Boolean = false,
)

/**
 * A notable spot a little ahead of the user, worth telling of before arriving (platform
 * REQ-NEARBY-TALK F-10): not talked about or told of on this walk, nor visited less than a day ago.
 * [passM]: how far to the side the way, kept straight, passes it; null when not known.
 */
data class AheadSpot(val poi: Poi, val distanceM: Float, val direction: String?, val passM: Float? = null)

/**
 * Everything [TalkDecider] reads, as plain values gathered by the walk service each time.
 * No Android types, so a scene can be written down in a unit test.
 */
data class TalkSituation(
    val now: Long,
    val weather: Weather?,
    val limits: Thresholds,
    /** Today's sunset, worked out on the phone (platform REQ-ENVIRONMENT D-3); the forecast's until the place is known. */
    val sunsetAt: Long? = null,
    /** The channel's talk level, events it talks on, and the spot kinds it prefers or skips (as `Poi.category`). */
    val level: TalkLevel,
    val events: Set<TalkEventKind>,
    val preferredCategories: Set<String>,
    val skippedCategories: Set<String>,
    /** Whether the well-known spots come first (`WalkProfile.landmarksFirst`). */
    val landmarksFirst: Boolean = false,
    /**
     * A well-known spot within [TalkDecider.LANDMARK_NEAR_M], not talked of on this walk nor visited less than a day
     * ago: while there is, a small spot waits (yorisoi-tabiguide REQ-TABIGUIDE F-2). Read only with [landmarksFirst].
     */
    val landmarkNear: Boolean = false,
    /** Spots within [TalkDecider.ANNOUNCE_RADIUS_M] (or a little more); the decider checks the radius itself. */
    val spots: List<NearbySpot>,
    /** Facilities around, with their distance from the user. */
    val facilities: List<Pair<Facility, Float>>,
    /** The channel's cue for where the user stands, if one would fire now. */
    val pointCue: CueFire?,
    /** When the user came into [pointCue]'s point on this walk; null when not known. */
    val pointCueReachedAt: Long? = null,
    // The walk so far (WalkSession).
    val elapsedMs: Long,
    val distanceM: Double,
    val restMinutes: Int,
    val restRemarked: Boolean,
    val lastSpokeAt: Long,
    /** How long it has been quiet since the air went free, or null while something is on air (platform REQ-NEARBY-TALK D-7). */
    val silentMs: Long?,
    val lastSpotTalkAt: Long,
    val lastMilestoneAt: Long,
    val lastMilestoneDistanceM: Double,
    val sunsetWarned: Boolean,
    val weatherWarnedAt: Map<WeatherChangeKind, Long>,
    val mentionedFacilities: Set<String>,
    val facilityMentionAt: Map<FacilityNeed, Long>,
    val pendingGreeting: String?,
    /** A regional channel to tell of now (platform REQ-REGIONAL-CHANNELS F-8), or null. */
    val regionalNotice: RegionalNotice? = null,
    val pendingSelect: Boolean,
    val justSwitched: Boolean,
    /** Spots a little ahead, from [TalkDecider.ANNOUNCE_RADIUS_M] to [TalkDecider.PREVIEW_RADIUS_M] (platform REQ-NEARBY-TALK F-10). */
    val ahead: List<AheadSpot> = emptyList(),
    /**
     * Whether a spot a channel's cue names, not talked of on this walk, is in front within [TalkDecider.PREVIEW_RADIUS_M]
     * (REQ-CHANNEL-CONTROLS F-8): other spots wait for it, so they don't take its time.
     */
    val cuedAhead: Boolean = false,
    /** Whether the AI can be asked now: a chat has no fixed line (platform REQ-NEARBY-TALK F-17). */
    val aiReady: Boolean = false,
    /** When a chat was last tried, said or not; the chats' topics so far, oldest first. */
    val lastChatAt: Long = 0,
    val chatTopics: List<ChatTopic> = emptyList(),
    /** How long ago each chat topic was last said (platform REQ-RICH-TALK F-17). */
    val chatSaidAgo: Map<ChatTopic, Long> = emptyMap(),
    /** Whether there are spots around with a 一言 to talk of (platform REQ-RICH-TALK F-14). */
    val nearbyKnown: Boolean = false,
    /** Whether a town, river or road around with 参考の文章 is left to talk of on this walk (platform REQ-RICH-TALK F-15). */
    val placeKnown: Boolean = false,
    /** Whether a season's song can be played now (platform REQ-NEARBY-TALK F-23, F-26, F-27). */
    val songReady: Boolean = false,
    /** Whether the walk's first song is still to come: it doesn't wait its turn (platform REQ-KOYOMI F-42). */
    val songFirst: Boolean = false,
    /** Whether a calendar fact is left to tell on this walk (platform REQ-KOYOMI F-10). */
    val calendarKnown: Boolean = false,
    /** Whether a local event held today nearby is left to talk of on this walk, and the channel talks of them in chats (platform REQ-LOCAL-EVENTS F-24〜F-26). */
    val localEventKnown: Boolean = false,
    /** Whether a researched thread has a step left to tell (platform AGENT A-39). */
    val researchedKnown: Boolean = false,
    /** A local event's venue ahead to tell of, while walking, on a channel that tells of them ahead (platform REQ-LOCAL-EVENTS F-27). */
    val eventAhead: NearbyLocalEvent? = null,
    /** Whether the user is riding a vehicle now (platform RIDING R-3). */
    val riding: Boolean = false,
    /**
     * Whether the user goes with trains and buses (the plan's transport, platform RIDING R-13): while riding, only a
     * spot seen from the window ([TalkDecider.seenFromVehicle]) is said, and nothing is told of ahead.
     */
    val transit: Boolean = false,
    /**
     * How the talk keeps to a place the user picked (platform REQ-REQUESTS D-19・D-20): on the way, [spots] and [ahead]
     * hold only those along it (the walk service sees to it) and no new topic starts; at the place reached, only the
     * safety turns are said.
     */
    val destination: DestinationMode = DestinationMode.Free,
) : TalkGates<WalkGate> {
    override fun isOpen(gate: WalkGate): Boolean = when (gate) {
        WalkGate.SPOT_GAP -> now - lastSpotTalkAt >= level.spotGapMs
        WalkGate.CHAT_GAP -> silentMs != null && silentMs >= level.silenceMs
        // While the user stands still, don't run through every spot within reach one by one;
        // the spot they arrived at has been introduced, and a rest remark may be due instead.
        WalkGate.MOVING -> restMinutes < TalkDecider.STATIONARY_MINUTES
        // Right after a switch the new channel's greeting has the floor.
        WalkGate.SETTLED -> !justSwitched
        WalkGate.ON_FOOT -> !riding
    }
}

/** When a kind of talk may come up on a walk. The situation says which are open. */
enum class WalkGate {
    /** The talk level's gap since the last spot talk has passed. */
    SPOT_GAP,
    /** Nothing is on air, and it has been quiet for the talk level's silence (platform REQ-NEARBY-TALK D-7). */
    CHAT_GAP,
    /** The user isn't standing still. */
    MOVING,
    /** Not right after a channel switch. */
    SETTLED,
    /** Not riding a vehicle: a rest or a facility nearby is of no use on one (platform RIDING R-3). */
    ON_FOOT,
}

/** What to say now, one per tick. The walk service carries it out. */
sealed interface TalkDecision {
    data class WeatherTurn(val change: WeatherChange) : TalkDecision
    /** The new channel's greeting; then its cues for being chosen, if [select]. */
    data class Greeting(val line: String, val select: Boolean) : TalkDecision
    /** A regional channel's region was entered: the fixed line, once a day a channel (platform REQ-REGIONAL-CHANNELS F-8・F-9). */
    data class Regional(val notice: RegionalNotice) : TalkDecision
    /** A spot the channel put a cue on. */
    data class SpotCue(val poi: Poi, val distanceM: Int, val fire: CueFire) : TalkDecision
    /** A spot to introduce, or to greet again if visited on an earlier walk. */
    data class Spot(val poi: Poi, val distanceM: Int) : TalkDecision
    /** A point the channel put a cue on. */
    data class PointCue(val fire: CueFire) : TalkDecision
    /** A notable spot a little ahead, told of before arriving (platform REQ-NEARBY-TALK F-10). */
    data class Preview(val poi: Poi, val distanceM: Int, val direction: String?) : TalkDecision
    /** A local event's venue a little ahead, told of before arriving (platform REQ-LOCAL-EVENTS F-27). */
    data class EventPreview(val event: NearbyLocalEvent) : TalkDecision
    /** A word between the other lines, on [topic] (platform REQ-NEARBY-TALK F-14). */
    data class Chat(val topic: ChatTopic) : TalkDecision
    data class Sunset(val minutesLeft: Int) : TalkDecision
    data class NearFacility(val advice: FacilityAdvice) : TalkDecision
    data class Rest(val minutes: Int) : TalkDecision
    data object Milestone : TalkDecision
    /** A milestone on a channel that doesn't talk on them: only saved to the history. */
    data object Checkpoint : TalkDecision
    data object Nothing : TalkDecision
}

private typealias Rule = TalkRule<TalkSituation, TalkDecision, WalkGate>

/**
 * Decides whether anything is worth saying right now, most important first (architecture.md 図 2):
 * the walk's rules in order, each behind its gates. Pure: the walk service
 * gathers a [TalkSituation] and carries out the [TalkDecision].
 */
object TalkDecider {
    /** Spot talks cover this far from the user (measured from the user, not around each spot). */
    const val ANNOUNCE_RADIUS_M = 60f

    /** A well-known spot this near holds back the small ones, where the well-known come first. */
    const val LANDMARK_NEAR_M = 300f
    /** Standing this long counts as staying put: no running through the spots within reach. */
    const val STATIONARY_MINUTES = 2
    /** A rest remark comes after standing this long. */
    const val REST_MINUTES = 4
    /** A spot this far ahead may be told of before arriving (platform REQ-NEARBY-TALK F-10). */
    const val PREVIEW_RADIUS_M = 300f

    /**
     * How near a spot told of ahead is said on coming to it (platform REQ-NEARBY-TALK F-11): a little wider than
     * [ANNOUNCE_RADIUS_M], as the way can pass a spot seen ahead at a side.
     */
    const val PREVIEWED_REACH_M = 100f
    /** Only spots this notable ([Poi.notability]: with a wikipedia or wikidata link) are told of ahead. */
    const val PREVIEW_NOTABILITY = 2
    /**
     * A spot or a point a cue names, once within reach, is still said this long after and this far off, or to a user
     * standing there, if a talk on air or the silence after it held it back meanwhile (REQ-CHANNEL-CONTROLS F-9a): long
     * enough for two talks before it.
     */
    const val CUE_KEEP_MS = 5 * 60_000L
    const val CUE_KEEP_RADIUS_M = 200f

    /** The walk's rules, in the order they are asked. [TalkRule.safety]: a channel can't switch it off. */
    val rules: List<Rule> = listOf(
        // A turn in the weather comes first, regardless of the talk level: it's about safety.
        Rule("weather", safety = true) { s ->
            val change = s.weather?.let { WeatherChangeDetector.detect(it, s.now, s.limits) }
            val warnedAt = change?.let { s.weatherWarnedAt[it.kind] }
            change?.takeIf { warnedAt == null || s.now - warnedAt >= s.limits.ms(Threshold.WEATHER_REPEAT_MIN) }
                ?.let(TalkDecision::WeatherTurn)
        },
        // The user just switched channels: the new one says hello before anything else. No AI, so it's instant.
        Rule("greeting") { s -> s.pendingGreeting?.let { TalkDecision.Greeting(it, s.pendingSelect) } },
        // A regional channel here: told once, before the spots, as it's about how to be guided here. No AI, so it's
        // instant and the sunset and facilities follow straight after (platform REQ-REGIONAL-CHANNELS D-10).
        Rule("regional") { s -> s.regionalNotice?.let(TalkDecision::Regional) },
        // A spot told of ahead is said on coming to it, without waiting for the gap between spot talks: the preview
        // started that gap again, and at a bicycle's speed the spot comes before it is over (platform REQ-NEARBY-TALK F-11).
        // A spot a cue names within reach goes first, as for the spots below.
        Rule("previewed spot", setOf(WalkGate.MOVING, WalkGate.SETTLED)) { s ->
            if (TalkEventKind.SPOT !in s.events || cuedNear(s) != null) return@Rule null
            s.spots.filter { it.previewed && !it.alreadyThisWalk && it.cue == null && it.distanceM <= PREVIEWED_REACH_M }
                .minByOrNull { it.distanceM }
                ?.let { TalkDecision.Spot(it.poi, it.distanceM.toInt()) }
        },
        Rule("spot", setOf(WalkGate.SPOT_GAP, WalkGate.MOVING, WalkGate.SETTLED)) { s ->
            // A spot a cue names is waited for, near or a little ahead: another's talk now would take its time (the
            // "cued spot" rule below; REQ-CHANNEL-CONTROLS F-7・F-8).
            if (s.cuedAhead || cuedNear(s) != null) return@Rule null
            val nearby = s.spots
                .filter { !it.alreadyThisWalk && it.distanceM <= ANNOUNCE_RADIUS_M }
                // On a train or a bus, only what can be seen from the window (platform RIDING R-13).
                .filter { !(s.transit && s.riding) || seenFromVehicle(it.poi) }
                // Not again the day after, unless the plan points at it.
                .filter { !it.visitedRecently || it.planned }
                .sortedBy { it.distanceM }
            // One spot per tick, by distance from the user (spots' distances to each other don't matter).
            SpotChooser.pick(
                    nearby.map { SpotCandidate(it.poi, it.distanceM, it.visitedBefore, planned = it.planned) },
                    s.preferredCategories, s.skippedCategories,
                    newSpots = TalkEventKind.SPOT in s.events, revisits = TalkEventKind.REVISIT in s.events,
                    landmarks = s.landmarksFirst, onlyLandmarks = s.landmarksFirst && s.landmarkNear,
                )?.let { chosen ->
                    // A plan can't jump ahead of an active point cue; ordinary spot ordering stays unchanged.
                    s.pointCue?.takeIf { chosen.planned }?.let(TalkDecision::PointCue)
                        ?: TalkDecision.Spot(chosen.poi, chosen.distanceM.toInt())
                }
        },
        // A point the channel put a cue on. Standing still, only one come into a short while ago (F-9a), as for the
        // spots a cue names; one of those within reach comes first (the "cued spot" rule below).
        Rule("point", setOf(WalkGate.SETTLED)) { s ->
            s.pointCue?.takeIf { (s.isOpen(WalkGate.MOVING) || justReached(s, s.pointCueReachedAt)) && cuedNear(s) == null }?.let(TalkDecision::PointCue)
        },
        // Nothing to talk of here: a notable spot a little ahead, told of before arriving. The spot gap
        // holds, as for a spot; not on a quiet level (platform REQ-NEARBY-TALK F-10〜F-13).
        Rule("preview", setOf(WalkGate.SPOT_GAP, WalkGate.MOVING, WalkGate.SETTLED)) { s ->
            if (s.level == TalkLevel.QUIET || TalkEventKind.PREVIEW !in s.events) return@Rule null
            // On a train or a bus the user can't stop at it (platform RIDING R-13).
            if (s.transit && s.riding) return@Rule null
            // A spot a cue names is coming: it is waited for (REQ-CHANNEL-CONTROLS F-8).
            if (s.cuedAhead) return@Rule null
            // A local event today is gone tomorrow; a spot will still be there (platform REQ-LOCAL-EVENTS F-27).
            s.eventAhead?.let { return@Rule TalkDecision.EventPreview(it) }
            s.ahead
                .filter { it.poi.notability >= PREVIEW_NOTABILITY && it.poi.category !in s.skippedCategories }
                .filter { it.distanceM > ANNOUNCE_RADIUS_M && it.distanceM <= PREVIEW_RADIUS_M }
                // Only one the way will pass near enough to be said on coming to it (platform REQ-NEARBY-TALK F-10・D-26):
                // "ahead" spans 45° each side, and a spot far to a side would be told of and then passed unsaid.
                .filter { it.passM == null || it.passM <= PREVIEWED_REACH_M }
                .minWithOrNull(
                    compareBy<AheadSpot> { if (it.poi.category in s.preferredCategories) 0 else 1 }
                        .thenByDescending { it.poi.notability }
                        .thenBy { it.distanceM },
                )
                ?.let { TalkDecision.Preview(it.poi, ((it.distanceM.toInt() + 25) / 50 * 50).coerceAtLeast(50), it.direction) }
        },
        // Heads-up before dark, regardless of the talk level: it's about getting home, not chat.
        Rule("sunset", safety = true) { s ->
            val minutesLeft = (s.sunsetAt ?: s.weather?.sunsetAt)?.let { ((it - s.now) / 60_000).toInt() }
            // Too close to be useful below the latest minute; an empty range if the settings cross.
            minutesLeft?.takeIf { !s.sunsetWarned && it in s.limits[Threshold.SUNSET_LATEST_MIN]..s.limits[Threshold.SUNSET_NOTICE_MIN] }
                ?.let(TalkDecision::Sunset)
        },
        // From here on the small-talk gap holds. Facilities still come up right after a switch.
        Rule("facility", setOf(WalkGate.CHAT_GAP, WalkGate.ON_FOOT), safety = true) { s ->
            FacilityAdvisor.pick(s.facilities, s.elapsedMs, s.weather, s.mentionedFacilities, s.facilityMentionAt, s.now, s.limits)
                ?.let(TalkDecision::NearFacility)
        },
        // A spot the channel put a cue on, even of a kind it skips or with spot talk off: the channel placed it on
        // purpose (API-CHANNEL-PACKAGE「きっかけ」). Not held back by the gap since the last spot talk, only by the
        // silence after any talk (REQ-CHANNEL-CONTROLS D-7・D-8), and after the safety notices above (N-3). Nor by the
        // user standing there: people stop at a monument while the park around it is talked of (F-9a).
        Rule("cued spot", setOf(WalkGate.CHAT_GAP, WalkGate.SETTLED)) { s ->
            cuedNear(s)?.let { TalkDecision.SpotCue(it.poi, it.distanceM.toInt(), it.cue!!) }
        },
        // Small talk right after the greeting would crowd it.
        Rule("rest", setOf(WalkGate.CHAT_GAP, WalkGate.SETTLED, WalkGate.ON_FOOT)) { s ->
            TalkDecision.Rest(s.restMinutes).takeIf {
                s.level.remarkOnRest && TalkEventKind.REST in s.events && s.restMinutes >= REST_MINUTES && !s.restRemarked
            }
        },
        Rule("milestone", setOf(WalkGate.CHAT_GAP, WalkGate.SETTLED)) { s ->
            val walkedSinceMilestone = s.distanceM - s.lastMilestoneDistanceM
            val due = walkedSinceMilestone >= s.level.milestoneDistanceM ||
                (s.now - s.lastMilestoneAt >= s.level.milestoneIntervalMs && walkedSinceMilestone > 100)
            // Still a checkpoint for the history on a quiet channel or on a ride, so the walk isn't lost if the service dies.
            if (!due) null else if (TalkEventKind.MILESTONE in s.events && !s.riding) TalkDecision.Milestone else TalkDecision.Checkpoint
        },
        // Nothing else to say for the small-talk gap: a word between, with the AI only, standing still
        // too (the rest remark above comes first). Not on a quiet level (platform REQ-NEARBY-TALK F-14〜F-18, D-20).
        // The channel's tick cues come before it (D-10): the walk service tries them first.
        // Without the AI there is no chat, but a season's song still plays after its fixed word (REQ-KOYOMI F-43).
        Rule("chat", setOf(WalkGate.CHAT_GAP, WalkGate.SETTLED)) { s ->
            if (s.level == TalkLevel.QUIET || TalkEventKind.CHAT !in s.events) return@Rule null
            // A chat the AI didn't answer isn't asked again before another silence has passed (platform REQ-NEARBY-TALK F-14).
            if (s.now - s.lastChatAt < s.level.silenceMs) return@Rule null
            // The song is then the only topic, so not the turn's "not one of the last two": the gap above
            // holds back a try again, and songReady the two a walk, twenty minutes apart (F-23).
            if (!s.aiReady) return@Rule TalkDecision.Chat(ChatTopic.SONG).takeIf { s.songReady }
            ChatTopic.next(s.chatTopics, s.elapsedMs, s.nearbyKnown, s.songReady, s.songFirst, s.calendarKnown, s.localEventKnown, s.researchedKnown, s.chatSaidAgo, s.placeKnown)?.let(TalkDecision::Chat)
        },
    )

    private val engine = TalkEngine(rules, TalkDecision.Nothing)

    /** A spot worth a word from a train or a bus window (platform RIDING R-13): a notable one, as told of ahead. */
    fun seenFromVehicle(poi: Poi): Boolean = poi.notability >= PREVIEW_NOTABILITY

    fun decide(s: TalkSituation): TalkDecision = when (s.destination) {
        DestinationMode.Free -> engine.decide(s)
        is DestinationMode.OnTheWay -> onTheWay.decide(s)
        DestinationMode.Stayed -> stayed.decide(s)
    }

    /** On the way to a place picked: no new topic of small talk (platform REQ-REQUESTS F-38). */
    private val onTheWay = TalkEngine(rules.filter { it.name != "chat" }, TalkDecision.Nothing)

    /**
     * At the place reached: the safety turns, a channel's greeting the user asked for by switching, and the walk's
     * checkpoint for the history (F-39).
     */
    private val stayed = TalkEngine(rules.filter { it.name in setOf("weather", "greeting", "sunset", "milestone") }, TalkDecision.Nothing)

    /**
     * Whether a request's line (platform REQ-REQUESTS) goes before what was [decided]: after a turn in the weather and
     * the sunset, before the rest (D-10). A topic's or a spot's parts left go on after it (TALK-QUALITY S-8).
     */
    fun requestFirst(decided: TalkDecision): Boolean = decided !is TalkDecision.WeatherTurn && decided !is TalkDecision.Sunset

    /**
     * The spot a cue names to say next, not talked of on this walk (even if visited the day before): within reach, or
     * reached a little earlier and not yet far behind. The one reached first comes first, so a wide spot entered at
     * once (distance 0) doesn't keep putting off a gate reached before it; then the nearest (F-9a). While the user
     * stands still, only one reached a short while ago: the others within reach aren't run through.
     */
    private fun cuedNear(s: TalkSituation): NearbySpot? =
        s.spots.filter { it.cue != null && !it.alreadyThisWalk && (it.distanceM <= ANNOUNCE_RADIUS_M || kept(s, it)) }
            .filter { s.isOpen(WalkGate.MOVING) || justReached(s, it.cueReachedAt) }
            .minWithOrNull(compareBy<NearbySpot> { it.cueReachedAt ?: Long.MAX_VALUE }.thenBy { it.distanceM })

    private fun kept(s: TalkSituation, spot: NearbySpot): Boolean =
        justReached(s, spot.cueReachedAt) && spot.distanceM <= CUE_KEEP_RADIUS_M

    /** Whether a cue's place reached [at] is still to be said, though the user moved on or stands there (F-9a). */
    private fun justReached(s: TalkSituation, at: Long?): Boolean = at != null && s.now - at <= CUE_KEEP_MS

    /**
     * Whether the gap between spot talks ([spotGapMs]) will have passed when the user comes to a spot [distanceM] ahead
     * at [speedMps]: only then is its narration made ahead (platform TALK-QUALITY C-5 ③), as one that can't be
     * said yet would be a call wasted.
     */
    fun spotGapOpenOnArrival(now: Long, lastSpotTalkAt: Long, spotGapMs: Long, distanceM: Float, speedMps: Float): Boolean {
        val reachMs = if (speedMps <= 0f) 0L else (distanceM / speedMps * 1000).toLong()
        return now + reachMs - lastSpotTalkAt >= spotGapMs
    }
}
