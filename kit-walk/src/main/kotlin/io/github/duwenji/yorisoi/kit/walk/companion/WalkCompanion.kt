package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.core.format.NarratorStyle
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.calendar.KoyomiFact
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlight
import io.github.duwenji.yorisoi.kit.geo.NearbyLocalEvent
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.walk.guide.GuidePrompt
import io.github.duwenji.yorisoi.kit.walk.guide.GuideRepository
import io.github.duwenji.yorisoi.kit.walk.history.HistoryStore
import io.github.duwenji.yorisoi.kit.walk.history.SpotVisit
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import io.github.duwenji.yorisoi.kit.mood.Mood
import io.github.duwenji.yorisoi.kit.mood.Season
import io.github.duwenji.yorisoi.core.prompt.PromptTemplates
import io.github.duwenji.yorisoi.kit.channel.Station
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import io.github.duwenji.yorisoi.kit.walk.station.eventInstructions
import io.github.duwenji.yorisoi.kit.walk.station.companionSystemVars
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPromptPack
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChange
import io.github.duwenji.yorisoi.kit.geo.weather.WeatherChangeKind
import io.github.duwenji.yorisoi.kit.companion.ChatTopic
import io.github.duwenji.yorisoi.kit.calendar.CalendarChoice
import io.github.duwenji.yorisoi.kit.agent.ResearchedStep
import io.github.duwenji.yorisoi.kit.geo.LocalEventTalk
import io.github.duwenji.yorisoi.kit.mood.Skies
import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts

/** Something that happened on the walk that the companion may talk about. */
sealed interface TalkEvent {
    data object Start : TalkEvent
    data class Revisit(val poi: Poi, val pastVisits: List<SpotVisit>) : TalkEvent
    data object Milestone : TalkEvent
    data class Rest(val minutes: Int) : TalkEvent
    data class Sunset(val minutes: Int) : TalkEvent
    data class WeatherTurn(val change: WeatherChange) : TalkEvent
    /** [direction] is relative to the walking direction, or null when the heading is unknown. */
    data class NearFacility(val advice: FacilityAdvice, val direction: String?) : TalkEvent
    data class Finish(val walk: WalkRecord) : TalkEvent
    /** A notable spot a little ahead (platform REQ-NEARBY-TALK F-10); [distanceM] to 50m, [direction] as for a facility. */
    /** [toldOnArrival]: the spot is said on coming to it, so the preview may say so (platform REQ-NEARBY-TALK F-12). */
    data class Preview(val poi: Poi, val distanceM: Int, val direction: String?, val toldOnArrival: Boolean = true) : TalkEvent
    /** A local event's venue a little ahead (platform REQ-LOCAL-EVENTS F-27); [at] is when, for its day. */
    data class EventPreview(val event: NearbyLocalEvent, val at: Long = System.currentTimeMillis()) : TalkEvent
    /**
     * A word between the other lines, on [topic] (platform REQ-NEARBY-TALK F-14); the AI's only.
     * [songTitle]: the song played after it, when the topic is a season's song (F-24); [songNote]: what the catalog says of it.
     * [calendar]: the calendar fact told of, when the topic is the calendar (platform REQ-KOYOMI F-13).
     * [localEvent]: the local event talked of, when the topic is a local event (platform REQ-LOCAL-EVENTS F-28); [at] is when, for its day.
     */
    data class Chat(
        val topic: ChatTopic,
        val songTitle: String? = null,
        val calendar: KoyomiFact? = null,
        val localEvent: NearbyLocalEvent? = null,
        /** The researched thread's step, for [ChatTopic.RESEARCHED] (platform AGENT A-39). */
        val researched: ResearchedStep? = null,
        /** On a break, how long the line may be (platform REQ-RICH-TALK F-26 ②); null for the usual. */
        val maxChars: Int? = null,
        val at: Long = System.currentTimeMillis(),
        val songNote: String? = null,
    ) : TalkEvent

    /** Chats on [topics], made at once to say one by one later (platform REQ-NEARBY-TALK D-22・F-36); the AI's only. */
    data class Chats(
        val topics: List<ChatTopic>,
        val at: Long = System.currentTimeMillis(),
        /** `place` of `companion/events/chat` when [ChatTopic.PLACE] is one of [topics] (platform REQ-RICH-TALK F-15・F-16). */
        val place: Map<String, Any?>? = null,
        /** The longest part of a topic: longer on a break (platform REQ-RICH-TALK F-26 ①). */
        val partChars: Int = WalkPrompts.PART_CHARS,
    ) : TalkEvent
}

/** Whether a line for the event may talk of the spots around (platform REQ-NEARBY-TALK F-9). */
val TalkEvent.aboutWhereYouAre: Boolean
    get() = this is TalkEvent.Start || this is TalkEvent.Milestone || this is TalkEvent.Rest || this is TalkEvent.Sunset ||
        this is TalkEvent.Chat || this is TalkEvent.Chats

/**
 * The walking companion's voice: turns an event plus the current situation (time, season,
 * weather, this walk, past walks) into one short, natural line.
 *
 * This class only gathers the values; all wording is in the prompt files under
 * `prompts/companion/` and `prompts/fallback/companion/` (resources of `:prompts`), plus
 * the slots of the channel in use; platform core-walk-prompts puts them together.
 */
class WalkCompanion(
    private val guides: GuideRepository,
    private val history: HistoryStore,
    /** The app's prompt pack, whose `companion/system` [prompts] renders. */
    private val pack: WalkPromptPack,
    private val prompts: PromptTemplates,
    /** The current mood for the companion's tone, or null when the user has turned moods off. */
    private val mood: () -> Mood? = { null },
    /** Whether the user allows coordinates to go to the AI (off by default). */
    private val shareLocation: () -> Boolean = { false },
    /** The spots around now (platform REQ-NEARBY-TALK F-9). */
    private val nearby: () -> List<NearbyHighlight> = { emptyList() },
    /** The sky and the weather where the user is (platform REQ-ENVIRONMENT F-8). */
    private val skies: Skies = Skies(where = { null }),
    /** The narrator's style the user chose (platform REQ-NARRATOR-STYLE F-1); the channel narrows it. */
    private val style: () -> NarratorStyle = { NarratorStyle.DEFAULT },
) {
    /**
     * The AI's line for [event] on [channel], whose slots fill the system prompt and add to the
     * event prompts; null when no AI is set up. Throws when the AI fails.
     */
    suspend fun aiLine(event: TalkEvent, session: WalkSession?, weather: Weather?, channel: Station): String? {
        val kind = kindOf(event)
        val instructions = kind.stationEvent?.let(channel::eventInstructions)
        val user = WalkPrompts.companionUser(prompts, situationVars(event, session, weather), kind, eventVars(event), instructions)
        val system = prompts.render(WalkPrompts.Talk.SYSTEM, channel.companionSystemVars(pack, styleFor(event, style()), guides.outsideRegion(channel)))
        // A bundle is kept to say later, so it is reviewed first; a line for an event is said at once (platform TALK-QUALITY C-5・C-6).
        return if (event is TalkEvent.Chats) guides.chatsReviewed(system, user) else guides.chat(system, user)
    }

    /** The fixed line for [event], used when the AI isn't set up or fails. */
    fun fallbackLine(event: TalkEvent, session: WalkSession?): String =
        prompts.render(WalkPrompts.Fallback.of(WalkPrompts.Fallback.companion(kindOf(event)), Languages.current), fallbackVars(event, session, eventVars(event)))

    private fun kindOf(event: TalkEvent) = when (event) {
        TalkEvent.Start -> WalkPrompts.Event.START
        is TalkEvent.Revisit -> WalkPrompts.Event.REVISIT
        TalkEvent.Milestone -> WalkPrompts.Event.MILESTONE
        is TalkEvent.Rest -> WalkPrompts.Event.REST
        is TalkEvent.Sunset -> WalkPrompts.Event.SUNSET
        is TalkEvent.WeatherTurn -> WalkPrompts.Event.WEATHER_CHANGE
        is TalkEvent.NearFacility -> WalkPrompts.Event.FACILITY
        is TalkEvent.Finish -> WalkPrompts.Event.FINISH
        is TalkEvent.Preview -> WalkPrompts.Event.PREVIEW
        is TalkEvent.EventPreview -> WalkPrompts.Event.EVENT_PREVIEW
        is TalkEvent.Chat, is TalkEvent.Chats -> WalkPrompts.Event.CHAT
    }

    /** Variables for `companion/situation` (documented at the top of that file). */
    private fun situationVars(event: TalkEvent, session: WalkSession?, weather: Weather?): Map<String, Any?> {
        val now = Calendar.getInstance()
        val nowMs = now.timeInMillis
        val finishedId = (event as? TalkEvent.Finish)?.walk?.id
        val past = history.walks.value.filter { it.id != session?.id && it.id != finishedId }
        val last = past.firstOrNull()
        val weekAgo = nowMs - TimeUnit.DAYS.toMillis(7)
        val today = past.filter { daysBetween(it.startedAt, nowMs) == 0 }
        val currentM = session?.distanceM ?: (event as? TalkEvent.Finish)?.walk?.distanceM ?: 0.0
        // Spot lines should be about the spot; given the weather, models mention it every time.
        val sky = skies.at(weather?.takeIf { event !is TalkEvent.Revisit })

        return mapOf(
            "now" to formatDateTime(now),
            "season" to Season.of(now).label,
            "plan" to session?.plan?.promptSummary(),
            // Spot lines should be about the spot, like the weather below.
            "mood" to mood()?.takeIf { event !is TalkEvent.Revisit }?.let { mapOf("summary" to it.summary) },
            "walk" to session?.let { s ->
                mapOf(
                    "minutes" to minutes(s.elapsedMs()),
                    "km" to km(s.distanceM),
                    // Gone by vehicle: not walked, so the AI doesn't speak of it as walked (platform RIDING R-6).
                    "ride_km" to s.ridingDistanceM.takeIf { it >= MIN_RIDE_TOLD_M }?.let(::km),
                    "riding" to s.riding,
                    // How the user goes about the walk, as chosen in the plan (platform RIDING R-14).
                    "bicycle" to (s.plan.transport == Transport.BICYCLE),
                    "transit" to (s.plan.transport == Transport.TRANSIT),
                    "spots" to s.visits.joinToString("、") { it.name }.ifEmpty { null },
                )
            },
            "last_walk" to last?.let { w ->
                mapOf(
                    "past_count" to past.size,
                    "when" to daysAgoLabel(w.startedAt, nowMs),
                    "clock" to clock(w.startedAt),
                    "km" to km(w.distanceM),
                    "minutes" to minutes(w.durationMs),
                    "spots" to w.visits.take(3).joinToString("、") { it.name }.ifEmpty { null },
                    "week_count" to past.count { it.startedAt >= weekAgo },
                    "today_number" to (today.size + 1).takeIf { today.isNotEmpty() },
                    // The day's sum, this walk included: given the last walk only, the AI added the two up as the day's.
                    "today_km" to km(today.sumOf { it.distanceM } + currentM).takeIf { today.isNotEmpty() },
                )
            },
            "recent" to session?.recentLines?.toList()?.takeIf { it.isNotEmpty() }?.let { mapOf("lines" to it) },
            // A line about a spot, an amenity, the weather turning or the walk's end has its subject.
            "nearby" to Surroundings.companionVars(if (event.aboutWhereYouAre) nearby() else emptyList()),
            "location" to session?.takeIf { shareLocation() }?.routeSketch(ROUTE_SKETCH_POINTS)
                ?.takeIf { it.isNotEmpty() }
                ?.let { route ->
                    mapOf(
                        "here" to route.last().let { GuidePrompt.formatLatLon(it.lat, it.lon) },
                        "route" to route.takeIf { it.size > 1 }
                            ?.joinToString(" → ") { GuidePrompt.formatLatLon(it.lat, it.lon).replace(" ", "") },
                    )
                },
            // platform REQ-ENVIRONMENT F-9: shared/environment.
        ) + sky.companionVars()
    }

    /** Variables for `companion/events/<event>` (documented at the top of each file). */
    private fun eventVars(event: TalkEvent): Map<String, Any?> = when (event) {
        TalkEvent.Start, TalkEvent.Milestone -> emptyMap()
        is TalkEvent.Revisit -> {
            val now = System.currentTimeMillis()
            val last = event.pastVisits.first()
            val todayCount = event.pastVisits.count { daysBetween(it.at, now) == 0 } + 1
            mapOf(
                "name" to event.poi.name,
                "category" to event.poi.category,
                "total_count" to event.pastVisits.size + 1,
                "today_count" to todayCount.takeIf { it > 1 },
                "last_when" to daysAgoLabel(last.at, now),
                "last_remark" to last.remark?.take(200),
            )
        }
        is TalkEvent.Rest -> mapOf("minutes" to event.minutes)
        is TalkEvent.Sunset -> mapOf("minutes" to event.minutes)
        is TalkEvent.WeatherTurn -> event.change.let { c ->
            mapOf(
                "description" to c.description,
                // Forecasts aren't minute-exact: "まもなく" under 10 minutes, else steps of 5.
                "minutes" to c.minutes.takeIf { it >= 10 }?.let { (it + 2) / 5 * 5 },
                "thunder" to (c.kind == WeatherChangeKind.THUNDER),
                "heavy_rain" to (c.kind == WeatherChangeKind.HEAVY_RAIN),
                "rain" to (c.kind == WeatherChangeKind.RAIN),
            )
        }
        is TalkEvent.NearFacility -> event.advice.let { a ->
            mapOf(
                "label" to a.facility.kind.label,
                "name" to a.facility.name,
                // Rounded: GPS isn't accurate enough for "73m" to mean anything.
                "distance_m" to ((a.distanceM + 5) / 10 * 10).coerceAtLeast(10),
                "direction" to event.direction,
                "need_shelter" to (a.need == FacilityNeed.SHELTER),
                "rain_coming" to a.forecast,
                "need_toilet" to (a.need == FacilityNeed.TOILET),
                "need_drink" to (a.need == FacilityNeed.DRINK),
                "need_seat" to (a.need == FacilityNeed.SEAT),
            )
        }
        is TalkEvent.Chat -> chatVars(event)
        is TalkEvent.Chats -> chatsVars(event)
        is TalkEvent.Preview -> mapOf(
            "name" to event.poi.name,
            "category" to event.poi.category,
            "distance_m" to event.distanceM,
            "direction" to event.direction,
            "told_on_arrival" to event.toldOnArrival,
        )
        is TalkEvent.EventPreview -> LocalEventTalk.previewVars(event.event, event.at)
        is TalkEvent.Finish -> mapOf(
            "km" to km(event.walk.distanceM),
            "minutes" to minutes(event.walk.durationMs),
            "spot_count" to event.walk.visits.size,
            "spots" to event.walk.visits.joinToString("、") { it.name }.ifEmpty { null },
        )
    }

    /** Variables for `fallback/companion/<event>`: the event's own plus a few live figures. */
    private fun fallbackVars(event: TalkEvent, session: WalkSession?, eventVars: Map<String, Any?>) = when (event) {
        TalkEvent.Start -> mapOf("greeting" to greeting(Calendar.getInstance()))
        TalkEvent.Milestone -> mapOf(
            "minutes" to minutes(session?.elapsedMs() ?: 0),
            "km" to km(session?.distanceM ?: 0.0),
        )
        else -> eventVars
    }

    companion object {
        /**
         * The style for [event] when the user chose [chosen]: none for a safety notice (the weather turning, sunset,
         * a facility) or the closing review, which are to be understood first (platform REQ-NARRATOR-STYLE D-5・F-11).
         */
        fun styleFor(event: TalkEvent, chosen: NarratorStyle): NarratorStyle = when (event) {
            is TalkEvent.Sunset, is TalkEvent.WeatherTurn, is TalkEvent.NearFacility, is TalkEvent.Finish -> NarratorStyle.DEFAULT
            else -> chosen
        }

        /**
         * Whether [event] may be asked of the AI: a calendar chat only with its fact, never the topic
         * alone, which would leave the AI to pick a fact with none of the ways to tell it (platform REQ-KOYOMI D-8, D-4).
         */
        fun canTell(event: TalkEvent.Chat): Boolean = when (event.topic) {
            ChatTopic.CALENDAR -> event.calendar != null
            // Nor a local event without the one chosen (platform REQ-LOCAL-EVENTS F-28).
            ChatTopic.LOCAL_EVENT -> event.localEvent != null
            // Nor the researched topic without its step (platform AGENT A-39).
            ChatTopic.RESEARCHED -> event.researched != null
            else -> true
        }

        /** `companion/events/chat.md`'s variables: every topic passes `calendar`, null unless the calendar's (platform REQ-KOYOMI F-13). */
        fun chatVars(event: TalkEvent.Chat): Map<String, Any?> = mapOf(
            "batch" to false,
            "count" to null,
            "topics" to null,
            "max_chars" to event.maxChars,
            "topic" to event.topic.label,
            "nearby_topic" to (event.topic == ChatTopic.NEARBY),
            "body_topic" to (event.topic == ChatTopic.BODY),
            "channel_topic" to (event.topic == ChatTopic.CHANNEL),
            "song_topic" to (event.topic == ChatTopic.SONG),
            "song_title" to event.songTitle,
            "song_note" to event.songNote,
            "calendar" to event.calendar?.let(CalendarChoice::vars),
            "local_event" to event.localEvent?.let { LocalEventTalk.chatVars(it, event.at) },
            "thread" to event.researched?.vars(),
            "place" to null,
        )

        /** `companion/events/chat.md`'s variables for chats made several at a time (platform REQ-NEARBY-TALK D-22・F-36). */
        fun chatsVars(event: TalkEvent.Chats): Map<String, Any?> = mapOf(
            "batch" to true,
            "count" to event.topics.size,
            // One part of a topic's talk (platform TALK-QUALITY S-2).
            "max_chars" to event.partChars,
            "topics" to event.topics.mapIndexed { i, t -> mapOf("n" to i + 1, "label" to t.label) },
            "topic" to null,
            "nearby_topic" to (ChatTopic.NEARBY in event.topics),
            "body_topic" to (ChatTopic.BODY in event.topics),
            "channel_topic" to (ChatTopic.CHANNEL in event.topics),
            "song_topic" to false,
            "song_title" to null,
            "song_note" to null,
            "calendar" to null,
            "local_event" to null, "thread" to null,
            "place" to event.place?.takeIf { ChatTopic.PLACE in event.topics },
        )

        /** Enough to show the shape of a walk without filling the prompt with numbers. */
        private const val ROUTE_SKETCH_POINTS = 20

        /** A ride shorter than this isn't told to the AI. */
        const val MIN_RIDE_TOLD_M = 300.0

        fun km(m: Double) = "%.1f".format(Locale.ROOT, m / 1000)
        fun minutes(ms: Long) = (ms / 60_000).toInt()

        private fun daysAgoLabel(t: Long, now: Long): String =
            daysBetween(t, now).let { if (it == 0) "今日" else "${it}日前" }

        private fun daysBetween(from: Long, to: Long): Int {
            fun dayStart(t: Long) = Calendar.getInstance().apply {
                timeInMillis = t
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            return TimeUnit.MILLISECONDS.toDays(dayStart(to) - dayStart(from) + TimeUnit.HOURS.toMillis(1)).toInt()
        }

        private fun clock(t: Long): String {
            val c = Calendar.getInstance().apply { timeInMillis = t }
            return "%d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        }

        private fun formatDateTime(c: Calendar): String {
            val week = "日月火水木金土"[c.get(Calendar.DAY_OF_WEEK) - 1]
            return "%d月%d日（%s）%d:%02d".format(
                c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), week,
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE),
            )
        }

        private fun greeting(c: Calendar) = when (c.get(Calendar.HOUR_OF_DAY)) {
            // Read out by the fixed line, in the app's language (platform REQ-LANGUAGES F-14).
            in 4..9 -> localized("おはようございます", "Good morning", "早上好", "좋은 아침입니다")
            in 10..17 -> localized("こんにちは", "Hello", "你好", "안녕하세요")
            else -> localized("こんばんは", "Good evening", "晚上好", "안녕하세요")
        }
    }
}
