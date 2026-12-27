package io.github.duwenji.yorisoi.kit.channel

import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.core.format.CalendarKind
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.format.SoundChoice
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.core.format.StationManifest
import io.github.duwenji.yorisoi.core.format.StationMedia
import io.github.duwenji.yorisoi.core.format.StationPackage
import io.github.duwenji.yorisoi.kit.channel.material.Shorthands
import io.github.duwenji.yorisoi.kit.channel.material.SpotLocator
import io.github.duwenji.yorisoi.kit.channel.material.SubjectMatch
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.format.TalkLevel
import io.github.duwenji.yorisoi.core.format.material.Regions

/**
 * What the user changed in a built-in channel's settings. Only changed values are kept (null =
 * the channel's own value), so a new default in a later version still applies to the rest.
 */
data class StationOverrides(
    val talkLevel: TalkLevel? = null,
    val moodTone: Boolean? = null,
    /** The events to talk on, as a whole (an empty set means none of the six). */
    val events: Set<TalkEventKind>? = null,
    val guideLength: GuideLength? = null,
    val sound: SoundChoice? = null,
    val prefer: Set<SpotKind>? = null,
) {
    val isEmpty: Boolean get() = this == StationOverrides()
}

/**
 * A channel ready to use: its settings with the user's changes applied, and the text it puts into
 * the prompts' slots. A slot the channel leaves empty gets the standard channel's text, so every
 * channel fills the app's prompts completely. How the slots go into the prompts is the app's (its
 * prompt pack); how often [talkLevel] speaks up, too.
 *
 * @param key identifies the channel and its version, e.g. `builtin:standard@1`; it keys caches
 *   and the app's history, so a new version doesn't reuse narrations made for the old one.
 * @param id how settings name the channel: the manifest's id for a built-in one,
 *   `{provider id}/{channel id}` for a third party's (ids are unique only within a provider).
 * @param source who delivers a third party's channel; null for a built-in one.
 * @param materials what a third party's channel can show beyond words; null when
 *   it has no material.
 */
class Station(
    private val pkg: StationPackage,
    private val standard: StationPackage,
    val key: String,
    val overrides: StationOverrides = StationOverrides(),
    val id: String = pkg.manifest.id,
    val source: StationSource? = null,
    val materials: ChannelMaterials? = null,
) {
    val manifest: StationManifest get() = pkg.manifest

    /** The channel's cues with the built-in producers' shorthand cues added (API-MATERIALS「省略形の展開」). */
    val cueMedia: StationMedia by lazy { Shorthands.expand(materials?.media ?: pkg.media) }
    /** The name in the app's language, else as written (REQ-LANGUAGES F-15・F-17). */
    val name: String get() = manifest.name(Languages.current.tag)

    /** The summary in the app's language, else as written. */
    val summary: String get() = manifest.summary(Languages.current.tag)

    /**
     * What the channel description says of the preparer (platform AGENT A-10), so the user knows before choosing it:
     * null when the channel doesn't plan. Shown under [summary].
     */
    val researchNote: String? get() {
        val agent = manifest.agent
        if (!agent.plan) return null
        val research = localized("その場で調べて話します。", "Looks things up on the spot to talk about.", "会当场查找资料来讲。", "그 자리에서 찾아보고 이야기합니다.")
        if (!agent.web) return research
        return research + localized(
            "自治体などのウェブのページも読みます。", " Also reads web pages, such as those of local governments.",
            "也会阅读地方政府等的网页。", " 지자체 등의 웹 페이지도 읽습니다.",
        )
    }

    /** [summary] with [researchNote] under it, as the channel's description. */
    val description: String get() = listOfNotNull(summary, researchNote).joinToString("\n")

    /** The greeting in the app's language, or null when the channel has none in it: then it isn't read (D-8). */
    val greeting: String? get() = manifest.greeting(Languages.current.tag)

    /** The name as screens show it: a channel on trial says so (API-CHANNEL-LIST 試用チケット). */
    val displayName: String get() = when {
        source?.trial == true -> name + localized("（審査前の試用）", " (trial before review)", "（审核前试用）", " (심사 전 체험)")
        else -> name
    }

    /** How often the companion speaks up on this channel. */
    val talkLevel: TalkLevel get() = overrides.talkLevel ?: manifest.talkLevel
    val defaultTalkLevel: TalkLevel get() = manifest.talkLevel

    /** Whether the companion talks on [kind]. Safety events aren't asked: they always speak. */
    fun talksOn(kind: TalkEventKind): Boolean = kind in events
    val events: Set<TalkEventKind> get() = overrides.events ?: manifest.events

    /** Spot kinds to bring up first, and ones not to bring up (a kind the user prefers is never skipped). */
    val prefer: Set<SpotKind> get() = overrides.prefer ?: manifest.prefer.toSet()
    val skip: Set<SpotKind> get() = manifest.skip.toSet() - prefer

    /**
     * Whether the channel leaves out the spot [id] named [name] at [lat], [lon] by itself (`spots.skip` objects;
     * REQ-CHANNEL-CONTROLS D-4): it isn't talked of anywhere a skipped kind isn't, and is still on the map. Matched as
     * a spot cue is ([SubjectMatch.names]).
     */
    fun leavesOut(id: String, name: String?, lat: Double, lon: Double, spots: SpotLocator): Boolean =
        manifest.skipSpots.any { SubjectMatch.names(it.osm, it.name, id, name, lat, lon, spots) }

    /**
     * Whether [lat], [lon] is outside the regions the list gives this channel (REQ-CHANNEL-CONTROLS D-1・F-1): false for a
     * channel without regions (a built-in one, one of anywhere). Matched on the phone, as REQ-REGIONAL-CHANNELS D-1.
     */
    fun outsideRegion(lat: Double, lon: Double): Boolean {
        val regions = source?.regions.orEmpty().filter { it.isNotEmpty() }
        if (regions.isEmpty()) return false
        val here = Regions.geohash(lat, lon, 8)
        return regions.none { here.startsWith(it) }
    }

    /** The same as [prefer] and [skip], as `Poi.category` values. */
    val preferredCategories: Set<String> get() = prefer.map { it.category }.toSet()
    val skippedCategories: Set<String> get() = skip.map { it.category }.toSet()

    /** Kinds the spot search adds while this channel is in use (eating and shopping, only when preferred). */
    val searchedKinds: Set<SpotKind> get() = prefer.filter { it.onlyWhenPreferred }.toSet()

    /** Calendar kinds to bring up first, and ones not to bring up (REQ-KOYOMI F-21, F-22). The user doesn't change these. */
    val calendarPrefer: Set<CalendarKind> get() = manifest.calendarPrefer.toSet()
    val calendarSkip: Set<CalendarKind> get() = manifest.calendarSkip.toSet()

    val guideLength: GuideLength get() = overrides.guideLength ?: manifest.guideLength

    /** Whether the companion's tone follows the mood. */
    val moodTone: Boolean get() = overrides.moodTone ?: manifest.moodTone

    val sound: SoundChoice get() = overrides.sound ?: manifest.sound

    /** Built-in channels can be adjusted by the user; a third party's are as its publisher made them (CHANNELS). */
    val isBuiltIn: Boolean get() = manifest.publisher == null

    fun withOverrides(overrides: StationOverrides) =
        Station(pkg, standard, key, if (isBuiltIn) normalize(overrides) else StationOverrides(), id, source, materials)

    /** [overrides] without the values that equal this channel's own, so only real changes are kept. */
    fun normalize(overrides: StationOverrides): StationOverrides = StationOverrides(
        talkLevel = overrides.talkLevel?.takeIf { it != defaultTalkLevel },
        moodTone = overrides.moodTone?.takeIf { it != manifest.moodTone },
        events = overrides.events?.takeIf { it != manifest.events },
        guideLength = overrides.guideLength?.takeIf { it != manifest.guideLength },
        sound = overrides.sound?.takeIf { it != manifest.sound },
        prefer = overrides.prefer?.takeIf { it != manifest.prefer.toSet() },
    )

    /** The channel's text for [slot], or the standard channel's when it leaves the slot empty. */
    fun slot(slot: Slot): String? = pkg.slots[slot] ?: standard.slots[slot]

    companion object {
        /** A channel's slot text, falling back to the standard channel's for any slot it leaves empty. */
        fun slots(pkg: StationPackage, standard: StationPackage): (Slot) -> String? = { pkg.slots[it] ?: standard.slots[it] }
    }
}

/**
 * Where a third party's channel comes from, for the screens (API-CHANNEL-LIST `publisherName`, the
 * provider's name). [trial] marks a package read from a test ticket, before review (API-CHANNEL-LIST 試用チケット).
 */
data class StationSource(
    val providerId: String, val providerName: String, val publisherName: String, val trial: Boolean = false,
    /** The list operator's contact (API-CHANNEL-LIST `contact`), where problems are reported (AI-ROLES H-11). */
    val contact: String? = null,
    /** The list's `channels[].regions` (geohash prefixes); empty for a channel of anywhere (REQ-CHANNEL-CONTROLS D-1). */
    val regions: List<String> = emptyList(),
    /**
     * The publisher's account ids (`sg1…`): the one it signs with now, and those it used before moving to a new
     * key. A studio names them as who may read it out (REQ-STUDIO D-27).
     */
    val publisherIds: Set<String> = emptySet(),
)
