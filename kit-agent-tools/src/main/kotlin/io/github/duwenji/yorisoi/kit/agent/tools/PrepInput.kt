package io.github.duwenji.yorisoi.kit.agent.tools

import io.github.duwenji.yorisoi.core.web.Source
import io.github.duwenji.yorisoi.kit.calendar.KoyomiFact
import io.github.duwenji.yorisoi.kit.calendar.KoyomiKind
import io.github.duwenji.yorisoi.kit.calendar.SeasonObsFile
import java.time.LocalDate

/**
 * What the channel lets the preparer use (platform AGENT A-6・A-7), already read from `channel.json`:
 * the scenes that pass the channel's own items, and the items the tools apply.
 */
data class AgentPolicy(
    /** `agent.scenes` without those the channel's `talk.events` stopped (A-7). */
    val scenes: Set<String>,
    val calendarPrefer: Set<KoyomiKind> = emptySet(),
    val calendarSkip: Set<KoyomiKind> = emptySet(),
    val spotsPrefer: Set<String> = emptySet(),
    val spotsSkip: Set<String> = emptySet(),
    /** Whether the channel uses reference texts (REQ-SPOT-REFERENCES D-7). */
    val references: Boolean = true,
    /** `agent.web`: whether pages are read at all. */
    val web: Boolean = true,
)

/**
 * A text for the tool `materials`: the app turns the channel's materials, and the spots' and the areas' 参考の文章
 * (kit-geo `SpotRef`, AGENT A-57), into these.
 */
data class MaterialText(
    /** The spot it is about (its id), or null for one about a topic or an area. */
    val spotId: String?,
    val topic: String?,
    val text: String,
    /** Who wrote it: a material's author; a reference text's article or dataset name. */
    val author: String?,
    /** A reference text (REQ-SPOT-REFERENCES), left out when the channel doesn't use them. */
    val reference: Boolean,
    /** The town, river or road it is about ([PrepArea.id]), for a reference text of an area. */
    val areaId: String? = null,
    /** A reference text's `legend` part: told as a legend (AGENT A-57). */
    val legend: Boolean = false,
    /** The page of a reference text, for its origin. */
    val url: String? = null,
)

/**
 * One preparation's facts, as the app has them for the talk (platform AGENT A-4・A-12): nothing here is a
 * coordinate (A-14). [sources] are the ledger's rows and the channel's own for this place and these scenes.
 */
data class PrepInput(
    val date: LocalDate,
    /** The prefecture's number (「18」), for the season's observations. */
    val prefecture: String,
    val koyomi: List<KoyomiFact> = emptyList(),
    val weather: PrepWeather? = null,
    val seasonObs: SeasonObsFile? = null,
    val events: List<PrepEvent> = emptyList(),
    val spots: List<PrepSpot> = emptyList(),
    /** The towns, rivers and roads around with 参考の文章 (kit-geo `AreaRef`, REQ-RICH-TALK F-21). */
    val areas: List<PrepArea> = emptyList(),
    val materials: List<MaterialText> = emptyList(),
    val sources: List<Source> = emptyList(),
    /** A spot's preparation (A-3): pages without a date, or older than 30 days, may serve it (A-18). */
    val forSpot: Boolean = false,
    /** The id of the place the user heads for (REQ-REQUESTS D-12): its official site may be read whatever its kind (A-59). */
    val destination: String? = null,
)

/** The weather now, as the talk has it (kit-geo `Weather` in the apps). */
data class PrepWeather(val description: String, val temperatureC: Double, val sunsetAt: Long? = null)

/** A local event near (kit-geo `NearbyLocalEvent` in the apps), with whoever published it. */
data class PrepEvent(val name: String, val venue: String, val startDate: LocalDate, val endDate: LocalDate, val publisher: String)

/**
 * A spot around (kit-geo `NearbyHighlight` in the apps): its distance and compass point from here, never a
 * coordinate (A-14). [side] is "ahead" for one ahead on the way. [oneLine] is its 一言 (REQ-RICH-TALK F-14);
 * [site] its official site (the tile's `wikidata.website`; for the place headed for, its `website` tag first), given out
 * only for the kinds in A-55・A-58 and the place headed for (A-59).
 */
data class PrepSpot(
    val id: String,
    val name: String,
    val category: String,
    val distanceM: Int,
    val compass: String,
    val side: String? = null,
    val oneLine: String? = null,
    val site: String? = null,
)

/** A town, river or road around (kit-geo `AreaRef`): [kind] in the user's words (町・川・街道). */
data class PrepArea(val id: String, val name: String, val kind: String)
