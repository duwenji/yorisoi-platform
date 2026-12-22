package io.github.duwenji.yorisoi.kit.app

import io.github.duwenji.yorisoi.core.agent.ResultBook
import io.github.duwenji.yorisoi.core.agent.Step
import io.github.duwenji.yorisoi.core.agent.TalkThread
import io.github.duwenji.yorisoi.core.web.ReadPolicy
import io.github.duwenji.yorisoi.kit.agent.PrepInputText
import io.github.duwenji.yorisoi.kit.agent.PrepKey
import io.github.duwenji.yorisoi.kit.agent.PrepOutcome
import io.github.duwenji.yorisoi.kit.agent.Trigger
import io.github.duwenji.yorisoi.kit.agent.tools.MaterialText
import io.github.duwenji.yorisoi.kit.agent.tools.PrepArea
import io.github.duwenji.yorisoi.kit.agent.tools.PrepEvent
import io.github.duwenji.yorisoi.kit.agent.tools.PrepInput
import io.github.duwenji.yorisoi.kit.agent.tools.PrepSpot
import io.github.duwenji.yorisoi.kit.agent.tools.PrepWeather
import io.github.duwenji.yorisoi.kit.agent.tools.ResearchPolicy
import io.github.duwenji.yorisoi.kit.agent.tools.StandardTools
import io.github.duwenji.yorisoi.kit.calendar.KoyomiFact
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.geo.AreaRef
import io.github.duwenji.yorisoi.kit.channel.material.AreaGrounding
import io.github.duwenji.yorisoi.kit.geo.Municipality
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlight
import io.github.duwenji.yorisoi.kit.geo.NearbyLocalEvent
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.calendar.SunTimes
import io.github.duwenji.yorisoi.kit.mood.TimeOfDay
import io.github.duwenji.yorisoi.kit.llm.Purpose
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import io.github.duwenji.yorisoi.core.agent.ThreadVars
import io.github.duwenji.yorisoi.kit.agent.ResearchedStep
import io.github.duwenji.yorisoi.kit.agent.StepTurns

/**
 * The preparer's work on one walk or ride (platform AGENT A-32・A-39・A-40): preparing when it starts, when the
 * municipality changes and when the channel changes, and handing out the threads' steps one chat at a time.
 */
class Research(private val hub: AgentHub, private val prompt: String, private val zone: ZoneId = ZoneId.of("Asia/Tokyo")) {
    /** What the walk or ride knows when a preparation starts. */
    data class Facts(
        val station: Station,
        val policy: ResearchPolicy,
        val municipality: Municipality,
        val today: LocalDate,
        val timeOfDay: String,
        val situation: String,
        val talked: List<String>,
        val channelTopics: String?,
        val koyomi: List<KoyomiFact>,
        val weather: Weather?,
        /** Today's sunset, worked out on the phone (platform REQ-ENVIRONMENT F-12); null before the place is known. */
        val sunsetAt: Long? = null,
        val events: List<NearbyLocalEvent>,
        /** The spots around and ahead, with their 一言 (platform REQ-RICH-TALK F-14・F-22). */
        val around: List<NearbyHighlight> = emptyList(),
        /** The 参考の文章 around, for `materials` and the areas (F-21); none when the channel doesn't use them. */
        val references: SpotReferences = SpotReferences.NONE,
        /** Outside the channel's regions its own sources aren't read (REQ-CHANNEL-CONTROLS D-15・F-3a). */
        val outsideRegion: Boolean = false,
    )

    private val turns = StepTurns()
    private var key: PrepKey? = null

    /** The municipality the last preparation was for, so a change is noticed (A-32 ②). */
    var municipality: Municipality? = null
        private set

    init {
        hub.preparer.startWalk()
    }

    /** Prepares for [facts] (or takes the day's kept threads) and makes them the walk's or ride's. */
    suspend fun prepare(trigger: Trigger, facts: Facts): PrepOutcome {
        municipality = facts.municipality
        val p = facts.policy
        val k = PrepKey(facts.station.id, facts.station.manifest.version, facts.municipality.code, facts.today, outside = facts.outsideRegion)
        val exclusion = hub.exclusion()?.plus(p.skip)
        val sources = p.sources(facts.station, if (p.ledger) hub.ledgers(facts.municipality.prefecture) else emptyList(), facts.municipality.code, channel = !facts.outsideRegion)
        val input = PrepInput(
            date = facts.today,
            prefecture = facts.municipality.prefecture,
            koyomi = facts.koyomi,
            weather = facts.weather?.forPrep(facts.sunsetAt),
            seasonObs = if ("season" in p.scenes || "calendar" in p.scenes) hub.seasonObs(facts.today) else null,
            events = facts.events.map { it.forPrep() },
            spots = facts.around.map { it.forPrep() },
            areas = facts.areas(),
            materials = facts.materials(facts.around),
            sources = sources,
        )
        val tools = StandardTools(input, p.policy, ReadPolicy(exclusion), hub.fetcher, hub.hints, { system, user ->
            if (!hub.preparer.takeHintCall()) throw IllegalStateException("The hint maker's calls are used up")
            hub.gateway.generate(Purpose.HINTS, system, user)
        }, place = facts.municipality.name)
        val book = ResultBook()
        val prefetched = tools.prefetch(book)
        val text = PrepInputText.build(
            facts.today, facts.timeOfDay, facts.municipality.name, facts.situation, facts.talked, facts.station.name,
            facts.channelTopics, p.scenes, p.paths, p.topics, tools.sourceList(), prefetched,
        )
        val outcome = hub.preparer.prepare(trigger, k, prompt, text, book, p.scenes, tools)
        if (outcome is PrepOutcome.Ready && k != key) {
            key = k
            turns.replace(outcome.kept.threads)
        }
        return outcome
    }

    /**
     * Prepares for a spot ahead (A-32 ③・A-41): what the ledger's and the channel's pages say of it, kept by spot for 7
     * days and handed to its narration ([AgentHub.spotHint]). Only the pages' and materials' facts go: the map's own
     * data is in the narration already. Null, without asking the AI, when no page can be read for spots: no source, and
     * no official site of the spot (A-55・A-58) or of the place headed for ([destination], A-59).
     */
    suspend fun prepareSpot(
        facts: Facts, poi: io.github.duwenji.yorisoi.kit.geo.Poi, around: List<io.github.duwenji.yorisoi.kit.geo.NearbyHighlight>, destination: Boolean = false,
    ): PrepOutcome? {
        val p = facts.policy
        val scenes = setOf("spot")
        val k = PrepKey(facts.station.id, facts.station.manifest.version, null, facts.today, spot = poi.id, outside = facts.outsideRegion)
        val exclusion = hub.exclusion()?.plus(p.skip)
        val sources = p.sources(facts.station, if (p.ledger) hub.ledgers(facts.municipality.prefecture) else emptyList(), facts.municipality.code, scenes, channel = !facts.outsideRegion)
        // The place headed for gives its own `website` first (A-59: a shop's site is its OSM tag), the chosen place's tags
        // before those of the same spot around.
        val spots = around.map { h -> h.forPrep().let { if (destination && h.poi.id == poi.id) it.copy(site = shopSite(poi) ?: shopSite(h.poi) ?: it.site) else it } }
        val input = PrepInput(
            facts.today, facts.municipality.prefecture, spots = spots, areas = facts.areas(), materials = facts.materials(around),
            sources = sources, forSpot = true, destination = poi.id.takeIf { destination },
        )
        // With no page to read, a spot's preparation can't give a hint, so it doesn't use the walk's preparations (A-33). Its
        // official site is one even where no ledger reaches (A-58).
        val site = spots.firstOrNull { it.id == poi.id }?.takeIf { StandardTools.readsSite(it, input, p.policy.web) }
        if (sources.isEmpty() && site == null) return null
        val policy = p.policy.copy(scenes = scenes)
        val tools = StandardTools(input, policy, ReadPolicy(exclusion), hub.fetcher, hub.hints, { system, user ->
            if (!hub.preparer.takeHintCall()) throw IllegalStateException("The hint maker's calls are used up")
            hub.gateway.generate(Purpose.HINTS, system, user)
        }, place = facts.municipality.name)
        val book = ResultBook()
        // The spot and its official site's hints are taken first: left to the preparer, the site went unread (A-55).
        val ahead = tools.prefetchSpot(poi.id, book)
        val text = PrepInputText.build(
            facts.today, facts.timeOfDay, facts.municipality.name,
            (if (destination) "利用者が「${poi.name}」（${poi.category}）へ向かい始めた。この場所の紹介に使える事実を、読める出どころのページから調べる。"
            else "前方に「${poi.name}」（${poi.category}）が見えてきた。このスポットの解説に使える事実を、読める出どころのページから調べる。") +
                "読める出どころがあれば 1 回目から read_page で読む。" +
                (if (site != null) "このスポットの公式サイトは先に読んだ（「このスポットの公式サイト」）。使える手がかりの R の番号を提出の spot の refs に入れる。" else "") +
                "なければすぐ提出する。提出の spot には S1 と書く",
            facts.talked, facts.station.name, facts.channelTopics, scenes, emptyList(), p.topics, tools.sourceList(), tools.prefetch(book) + ahead,
        )
        val outcome = hub.preparer.prepare(Trigger.SPOT_AHEAD, k, prompt, text, book, scenes, tools)
        val bundle = (outcome as? PrepOutcome.Ready)?.kept?.spot
        val useful = bundle?.results.orEmpty().filter { it.tool == "read_page" || it.tool == "materials" }
        if (useful.isNotEmpty()) {
            hub.putSpotHint(poi.id, SpotHint(useful.joinToString("|") { it.text }.hashCode().toString(16), ThreadVars.facts(useful), useful.mapNotNull { it.origin }.distinct()))
        }
        return outcome
    }

    /** A channel switch: the old channel's threads aren't told (A-32 ④). */
    fun dropThreads() {
        turns.replace(emptyList())
        key = null
    }

    /** The next step to tell at [now], or null ([StepTurns.next]). */
    fun next(now: Long): ResearchedStep? = turns.next(now)

    fun told(step: ResearchedStep, now: Long) = turns.told(step, now)

    /**
     * Whether the walk's threads tell of [name] (a calendar fact's or a local event's): told or still to tell, it is left
     * out of the calendar's and the local events' own turns (A-40), so the same thing isn't said twice.
     */
    fun covers(name: String): Boolean = name.isNotBlank() && turns.threads.any { t ->
        t.steps.any { step -> step.results.any { r -> r.tool in COVERED_TOOLS && r.text.contains(name) } }
    }

    /** The topics of the threads prepared on this walk, for the next preparation's input (A-4). */
    fun topics(): List<String> = turns.threads.flatMap { t -> t.steps.map { it.topic } }

    /** By the Sun where it is known, as the companion is told (platform REQ-ENVIRONMENT F-2). */
    fun timeOfDay(at: Instant, sun: SunTimes?): String = TimeOfDay.of(at, sun, zone).label

    private companion object {
        val COVERED_TOOLS = setOf("calendar", "local_events")
    }
}

/**
 * What the preparer looked up of one spot (platform AGENT A-41): the facts for `guide/user`'s `researched`, and
 * where they came from, for the narration's sources (A-31). [key] keeps narrations with other hints apart.
 */
data class SpotHint(val key: String, val facts: List<Map<String, Any?>>, val origins: List<io.github.duwenji.yorisoi.core.agent.Origin>)

/** The talk's kit-geo values as the standard tools take them (kit-agent-tools is plain JVM, platform AGENT A-54). */
private fun Weather.forPrep(sunset: Long?) = PrepWeather(description, temperatureC, sunset ?: sunsetAt)
private fun NearbyLocalEvent.forPrep() = PrepEvent(event.name, event.venue, event.startDate, event.endDate, event.source.publisher)
/** A shop's official site from its OSM tags (AGENT A-59), when it is a web address. */
private fun shopSite(poi: io.github.duwenji.yorisoi.kit.geo.Poi): String? =
    StandardTools.shopSiteOf(poi.tags["website"]) ?: StandardTools.shopSiteOf(poi.tags["contact:website"])

private fun NearbyHighlight.forPrep() = PrepSpot(poi.id, poi.name, poi.category, distanceM, compass, side, oneLine, poi.wikidata?.website)

/**
 * The towns, rivers and roads around with 参考の文章 (platform AGENT A-57) when the channel uses them, and those the channel
 * wrote of (REQ-AREA-MATERIALS F-9) either way.
 */
private fun Research.Facts.areas(): List<PrepArea> =
    references.areas.filter { station.manifest.guideRefs || channelTexts(it).isNotEmpty() }.map { PrepArea(it.id, it.name, it.kind.label()) }

/**
 * The texts for the tool `materials` (A-57): the 参考の文章 of [around], and of each area the channel's texts about it
 * before its 参考の文章 (REQ-AREA-MATERIALS F-9), the legends marked, each with its page. No 参考の文章 when the channel
 * takes none.
 */
private fun Research.Facts.materials(around: List<NearbyHighlight>): List<MaterialText> {
    val refs = station.manifest.guideRefs
    fun text(r: SpotRef, spotId: String?, areaId: String?) = MaterialText(
        spotId, null, r.text, if (r.isWikipedia) "${r.publisher}『${r.title}』" else "${r.publisher} ${r.title}".trim(),
        reference = true, areaId = areaId, legend = r.part == SpotRef.Part.LEGEND, url = r.url,
    )
    val spots = if (!refs) emptyList() else around.flatMap { h -> references.of(h.poi).map { text(it, h.poi.id, null) } }
    return spots + references.areas.flatMap { a ->
        channelTexts(a).map { g -> MaterialText(null, null, g.text, g.author ?: g.producerName, reference = false, areaId = a.id) } +
            (if (refs) a.refs.map { text(it, null, a.id) } else emptyList())
    }
}

/** The channel's texts about [area] (REQ-AREA-MATERIALS D-2). */
private fun Research.Facts.channelTexts(area: AreaRef) = AreaGrounding.collect(area.materialSubject(), station)

/** A town, river or road's kind in the user's words. */
fun AreaRef.Kind.label(): String = when (this) {
    AreaRef.Kind.TOWN -> "町"
    AreaRef.Kind.RIVER -> "川"
    AreaRef.Kind.ROAD -> "街道"
}
