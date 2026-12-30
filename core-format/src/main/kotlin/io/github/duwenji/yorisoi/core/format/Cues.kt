package io.github.duwenji.yorisoi.core.format

import io.github.duwenji.yorisoi.core.format.material.About
import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.core.format.material.CueParams
import io.github.duwenji.yorisoi.core.format.material.Fetch
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.format.material.Prelude
import io.github.duwenji.yorisoi.core.format.material.Resources
import io.github.duwenji.yorisoi.core.format.material.StudioCategory
import org.json.JSONObject

/** A third-party collection a channel uses, under a name of its own (API-CHANNEL-PACKAGE `collections`). */
data class CollectionUse(val alias: String, val id: String, val minVersion: Int)

/** Choose material by what it is rather than which it is (API-CHANNEL-PACKAGE `selectors`, API-MATERIALS「基準で選ぶ素材提供者」). */
data class Selector(
    val alias: String,
    val type: MaterialType,
    val tags: List<String>,
    val lang: String?,
    val maxDurationSec: Int?,
    /** True: material about the cue's spot or point; false: material about nothing in particular. */
    val aboutTrigger: Boolean,
    /** Producers' account ids to prefer, in order. */
    val producers: List<String>,
)

/** When a cue fires (API-CHANNEL-PACKAGE「きっかけ」). */
sealed interface Trigger {
    data class Spot(val osm: String, val name: String?) : Trigger
    /** Any spot of these kinds (API-CHANNEL-PACKAGE, `"any": true`). */
    data class AnySpot(val categories: List<SpotKind>) : Trigger
    /** [name]: what the point is, for the AI's narration (`builtin:ai-guide`; REQ-CHANNEL-CONTROLS D-10). */
    data class Point(val lat: Double, val lon: Double, val radiusM: Int, val name: String? = null) : Trigger
    data class Event(val event: CueEvent) : Trigger
}

/**
 * [TICK]: between the companion's lines, on the app's 3-second tick when nothing is on air and
 * nothing else is to be said (API-CHANNEL-PACKAGE「語りの合間のきっかけ」). `idle` is read as [TICK].
 */
enum class CueEvent(override val json: String) : JsonValue {
    SELECT("select"), START("start"), FINISH("finish"), TICK("tick");

    companion object {
        /** The other name a channel may write for [TICK]. */
        const val IDLE = "idle"

        fun parse(json: String): CueEvent? = if (json == IDLE) TICK else entries.firstOrNull { it.json == json }
    }
}

/** Whether a spot cue stands in for the AI's narration or follows it (API-CHANNEL-PACKAGE F-12). */
enum class NarrationMode(override val json: String) : JsonValue { REPLACE("replace"), ADD("add") }

enum class Repeat(override val json: String) : JsonValue { ONCE_PER_WALK("oncePerWalk"), ONCE_PER_DAY("oncePerDay"), ONCE("once") }

/**
 * How material is shown, with what each may show and the app stage that first shows it
 * (API-CHANNEL-PACKAGE「見せ方」, F-8). [stageOf] gives the stage for a type: video, for instance, comes later
 * than images on the same sheet.
 */
enum class PresentAs(override val json: String, val types: Set<MaterialType>) : JsonValue {
    SPEAK("speak", setOf(MaterialType.TEXT)),
    CARD("card", setOf(MaterialType.TEXT, MaterialType.IMAGE)),
    NOTIFY("notify", setOf(MaterialType.TEXT, MaterialType.IMAGE)),
    SHEET("sheet", MaterialType.entries.toSet()),
    PLAY("play", setOf(MaterialType.AUDIO)),
    AMBIENT("ambient", setOf(MaterialType.AUDIO)),
    FULLSCREEN("fullscreen", setOf(MaterialType.IMAGE, MaterialType.VIDEO));

    /** The most characters a text may have here (card 200, notify 100), or null for no limit beyond the resource's. */
    val maxTextChars: Int? get() = when (this) {
        CARD -> 200
        NOTIFY -> 100
        else -> null
    }

    fun stageOf(type: MaterialType): Int = when {
        type == MaterialType.VIDEO -> 3
        type == MaterialType.AUDIO || this == PLAY || this == AMBIENT -> 2
        else -> 1
    }
}

/** A reference to material (API-MATERIALS「参照の書き方」). */
sealed interface Reference {
    /** The channel's own resource (`self#id`, or the shorthand `resource`). */
    data class Self(val id: String) : Reference
    data class BuiltIn(val id: String) : Reference
    /** A collection by its alias, with a resource id or choosing by the cue's subject; or a selector (never with an id). */
    data class Alias(val alias: String, val id: String?) : Reference
}

/**
 * One way of showing in a cue: candidates in order for each item (a sheet may show several items),
 * and what the cue tells the built-in producers among them (API-CHANNEL-PACKAGE `present[].params`).
 */
data class Presentation(val presentAs: PresentAs, val items: List<List<Reference>>, val params: CueParams = CueParams.NONE) {
    /** Whether every candidate is a producer fetched by area (`builtin:studio`, `builtin:note`): people's own words. */
    val areaOnly: Boolean
        get() = items.flatten().all { ref -> (ref as? Reference.BuiltIn)?.let { BuiltInProducers.byId(it.id)?.fetch } == Fetch.AREA }
}

data class Cue(
    val id: String,
    val trigger: Trigger,
    /** Null when not written: a cue that asks the AI itself mustn't also say how it relates to the AI. */
    val narration: NarrationMode?,
    /** Not written for a [CueEvent.TICK] cue of area producers only ([areaOnly]): what isn't read out twice follows each kind's own rule (API-MATERIALS P-8). */
    val repeat: Repeat,
    val present: List<Presentation>,
    /** [CueEvent.TICK] only: minutes since the companion last spoke, on top of the app's own gap (API-CHANNEL-PACKAGE `gapMin`). */
    val gapMin: Int? = null,
    /** The ways of going the cue is for; null for all the channel's (REQ-CHANNEL-CONTROLS D-12). An app fires it only for its own. */
    val activities: Set<Activity>? = null,
    /**
     * The operator's song to play once what the cue says is over, by its id in the song catalog (API-CHANNEL-PACKAGE
     * `{ "as": "song" }`, API-SONGS), or null. Kept apart from [present]: it has no material and no producer.
     */
    val song: String? = null,
) {
    /** Whether an app for [activity] fires this cue. */
    fun firesFor(activity: Activity): Boolean = activities == null || activity in activities

    val isTick: Boolean get() = trigger == Trigger.Event(CueEvent.TICK)

    /** Whether every candidate is a producer fetched by area (`builtin:studio`, `builtin:note`): counted by its own kind's rule, not [repeat]. */
    val areaOnly: Boolean get() = present.isNotEmpty() && present.all { it.areaOnly }
}

/**
 * A channel's material: its own resources, the collections and selectors it uses, and its cues.
 *
 * @param shorthandsOff built-in producers the channel turned off in `shorthands`: no shorthand cue
 *   for them (API-MATERIALS「省略形の展開」). Producers the cues name get none either.
 */
data class StationMedia(
    val resources: Resources,
    val collections: List<CollectionUse>,
    val selectors: List<Selector>,
    val cues: List<Cue>,
    val shorthandsOff: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = resources.items.isEmpty() && collections.isEmpty() && selectors.isEmpty() && cues.isEmpty()

    /** The operator's songs the cues name, by id: an app keeps their sounds ahead (API-SONGS AS-2). */
    val songs: Set<String> get() = cues.mapNotNull { it.song }.toSet()

    companion object {
        val NONE = StationMedia(Resources.NONE, emptyList(), emptyList(), emptyList())
    }
}

/**
 * Reads and checks `collections`, `selectors` and `cues` (API-CHANNEL-PACKAGE 確認の手順 9 and the part of
 * 9a that needs nothing outside the package). A collection's resource ids can only be checked
 * against the collection itself, which is the list's job (API-MATERIALS 手順 3・4).
 */
internal object CueReader {
    const val MAX_CUES = 500
    const val MAX_ANY_SPOT_CUES = 5
    const val MAX_COLLECTIONS = 30
    const val MAX_SELECTORS = 5
    const val MAX_GAP_MIN = 60
    /** The different songs a channel's cues may name (API-CHANNEL-PACKAGE「見せ方」): each is kept on the device ahead. */
    const val MAX_SONGS = 10

    /** The presentation that plays one of the operator's songs; read apart from [PresentAs], which shows material. */
    private const val AS_SONG = "song"
    private val SONG_ID = Regex("[a-z0-9-]{2,40}")

    private val CUE_ID = Regex("[a-z0-9-]{1,40}")
    private val ALIAS = Regex("[a-z0-9-]{1,20}")
    private val OSM = Regex("(node|way|relation)/[1-9][0-9]*")

    /**
     * @param lenient an app reading a package (API-CHANNEL-PACKAGE G-3): a cue with a trigger it doesn't
     *   know is left out, and so is a presentation it doesn't know (and the cue, if none is left)
     */
    fun read(json: JSONObject, resources: Resources, lenient: Boolean = false): StationMedia {
        val collections = readCollections(json)
        val selectors = readSelectors(json)
        val aliases = collections.map { it.alias } + selectors.map { it.alias }
        aliases.groupBy { it }.values.firstOrNull { it.size > 1 }?.let { reject(RejectCode.BAD_CUE, "alias \"${it[0]}\" twice") }

        val cueItems = json.optList("cues", RejectCode.BAD_CUE).objects("cues", RejectCode.BAD_CUE)
        if (cueItems.size > MAX_CUES) reject(RejectCode.BAD_CUE, "${cueItems.size} cues (max $MAX_CUES)")
        val cues = cueItems.mapNotNull { c ->
            try {
                readCue(c, resources, collections, selectors, lenient)
            } catch (e: UnknownValue) {
                if (lenient) null else throw e
            }
        }
        cues.groupBy { it.id }.values.firstOrNull { it.size > 1 }?.let { reject(RejectCode.BAD_CUE, "cue id \"${it[0].id}\" twice") }
        val anySpot = cues.count { it.trigger is Trigger.AnySpot }
        if (anySpot > MAX_ANY_SPOT_CUES) reject(RejectCode.BAD_CUE, "$anySpot cues for any spot (max $MAX_ANY_SPOT_CUES)")
        val songs = cues.mapNotNull { it.song }.toSet()
        if (songs.size > MAX_SONGS) reject(RejectCode.BAD_CUE, "${songs.size} songs (max $MAX_SONGS)")

        val off = readShorthands(json, lenient)
        // Every declared selector must be used by some cue (once the cues an app left out are gone,
        // that may no longer hold, and needn't). A declared collection may go unused when it holds
        // material about a town, river or road, which only its contents tell: CollectionReferences.resolve
        // checks collections (platform REQ-AREA-MATERIALS D-18).
        if (lenient) return StationMedia(resources, collections, selectors, cues, off)
        val used = cues.flatMap { c -> c.present.flatMap { p -> p.items.flatten() } }.filterIsInstance<Reference.Alias>().map { it.alias }.toSet()
        (selectors.map { it.alias } - used).firstOrNull()?.let { reject(RejectCode.BAD_CUE, "\"$it\" is declared but no cue uses it") }
        return StationMedia(resources, collections, selectors, cues, off)
    }

    /**
     * `shorthands`: built-in producers whose shorthand cue the channel doesn't want, each set to false
     * (API-CHANNEL-PACKAGE). An app ignores producers it doesn't know; the review turns them away.
     */
    fun readShorthands(json: JSONObject, lenient: Boolean): Set<String> {
        val value = json.optNullable("shorthands") ?: return emptySet()
        val o = value as? JSONObject ?: reject(RejectCode.BAD_CUE, "shorthands is not an object")
        return o.keySet().mapNotNull { key ->
            if (o.opt(key) != false) reject(RejectCode.BAD_CUE, "shorthands.$key must be false")
            when {
                BuiltInProducers.withShorthand.any { it.id == key } -> key
                lenient -> null
                else -> reject(RejectCode.BAD_VALUE, "shorthands \"$key\"")
            }
        }.toSet()
    }

    private fun readCollections(json: JSONObject): List<CollectionUse> {
        val items = json.optList("collections", RejectCode.BAD_CUE).objects("collections", RejectCode.BAD_CUE)
        if (items.size > MAX_COLLECTIONS) reject(RejectCode.BAD_CUE, "${items.size} collections (max $MAX_COLLECTIONS)")
        return items.map { c ->
            val use = CollectionUse(alias(c), c.string("id", RejectCode.BAD_CUE), c.int("minVersion", RejectCode.BAD_CUE))
            if (!ID_PATTERN.matches(use.id)) reject(RejectCode.BAD_CUE, "collection id \"${use.id}\"")
            if (use.minVersion < 1) reject(RejectCode.BAD_CUE, "${use.alias}: minVersion ${use.minVersion}")
            use
        }
    }

    private fun readSelectors(json: JSONObject): List<Selector> {
        val items = json.optList("selectors", RejectCode.BAD_CUE).objects("selectors", RejectCode.BAD_CUE)
        if (items.size > MAX_SELECTORS) reject(RejectCode.BAD_CUE, "${items.size} selectors (max $MAX_SELECTORS)")
        return items.map { s ->
            val alias = alias(s)
            val match = s.obj("match", RejectCode.BAD_CUE)
            val typeName = match.string("type", RejectCode.BAD_CUE)
            val type = MaterialType.entries.firstOrNull { it.json == typeName } ?: reject(RejectCode.BAD_CUE, "$alias: type \"$typeName\"")
            val tags = match.list("tags", RejectCode.BAD_CUE).strings("$alias tags", RejectCode.BAD_CUE)
            if (tags.size !in 1..5) reject(RejectCode.BAD_CUE, "$alias: ${tags.size} tags (1..5)")
            val lang = match.optString("lang", RejectCode.BAD_CUE)
            if (lang != null && lang != "ja") reject(RejectCode.BAD_CUE, "$alias: lang \"$lang\"")
            val maxDuration = match.optInt("maxDurationSec", RejectCode.BAD_CUE)
            if (maxDuration != null && (maxDuration < 1 || type !in setOf(MaterialType.AUDIO, MaterialType.VIDEO))) {
                reject(RejectCode.BAD_CUE, "$alias: maxDurationSec $maxDuration")
            }
            val subject = match.optString("subject", RejectCode.BAD_CUE) ?: "trigger"
            if (subject != "trigger" && subject != "none") reject(RejectCode.BAD_CUE, "$alias: subject \"$subject\"")
            val producers = s.optList("producers", RejectCode.BAD_CUE).strings("$alias producers", RejectCode.BAD_CUE)
            if (producers.size > 10) reject(RejectCode.BAD_CUE, "$alias: ${producers.size} producers (max 10)")
            producers.firstOrNull { !ACCOUNT_ID_PATTERN.matches(it) }?.let { reject(RejectCode.BAD_CUE, "$alias: producer \"$it\"") }
            Selector(alias, type, tags, lang, maxDuration, subject == "trigger", producers)
        }
    }

    private fun alias(o: JSONObject): String {
        val alias = o.string("as", RejectCode.BAD_CUE)
        if (!ALIAS.matches(alias) || alias == "self" || alias == "builtin") reject(RejectCode.BAD_CUE, "alias \"$alias\"")
        return alias
    }

    private fun readCue(c: JSONObject, resources: Resources, collections: List<CollectionUse>, selectors: List<Selector>, lenient: Boolean): Cue {
        val id = c.string("id", RejectCode.BAD_CUE)
        if (!CUE_ID.matches(id)) reject(RejectCode.BAD_CUE, "cue id \"$id\"")
        val trigger = readTrigger(id, c.obj("trigger", RejectCode.BAD_CUE))
        val narration = c.optString("narration", RejectCode.BAD_CUE)?.let { parseEnum<NarrationMode>(it) ?: reject(RejectCode.BAD_CUE, "$id: narration \"$it\"") }
        if (narration != null && trigger !is Trigger.Spot && trigger !is Trigger.AnySpot) reject(RejectCode.BAD_CUE, "$id: narration is for spot cues")
        val tick = trigger == Trigger.Event(CueEvent.TICK)
        val gapMin = c.optInt("gapMin", RejectCode.BAD_CUE)
        if (gapMin != null && !tick) reject(RejectCode.BAD_CUE, "$id: gapMin is for tick cues")
        if (gapMin != null && gapMin !in 1..MAX_GAP_MIN) reject(RejectCode.BAD_CUE, "$id: gapMin $gapMin (1..$MAX_GAP_MIN)")
        val repeat = c.optString("repeat", RejectCode.BAD_CUE)?.let { parseEnum<Repeat>(it) ?: reject(RejectCode.BAD_CUE, "$id: repeat \"$it\"") }
            ?: Repeat.ONCE_PER_WALK
        val present = c.list("present", RejectCode.BAD_CUE).objects("$id present", RejectCode.BAD_CUE)
        if (present.size !in 1..4) reject(RejectCode.BAD_CUE, "$id: ${present.size} presentations (1..4)")
        val song = readSong(id, present, trigger)
        val presentations = (if (song == null) present else present.dropLast(1)).mapNotNull { p ->
            try {
                readPresentation(id, p, resources, collections, selectors, lenient)
            } catch (e: UnknownValue) {
                if (lenient) null else throw e
            }
        }
        // A song follows something said: the AI's narration (`narration: add`) or another presentation.
        if (song != null && present.size == 1 && narration != NarrationMode.ADD) reject(RejectCode.BAD_CUE, "$id: a song alone, with nothing said before it")
        if (presentations.isEmpty() && !(song != null && narration == NarrationMode.ADD)) unknownValue(RejectCode.BAD_CUE, "$id: no presentation this app knows")
        val asksAi = presentations.any { p -> p.items.flatten().contains(Reference.BuiltIn(BuiltInProducers.AI_GUIDE.id)) }
        if (asksAi && narration != null) reject(RejectCode.BAD_CUE, "$id: a cue that asks builtin:ai-guide can't also set narration")
        // The AI needs to know what a point is to tell of it (REQ-CHANNEL-CONTROLS D-10). An app reading one without a name
        // has the AI's narration come to nothing there, and goes on to the next candidate.
        if (!lenient && asksAi && trigger is Trigger.Point && trigger.name == null) reject(RejectCode.BAD_CUE, "$id: a point cue that asks builtin:ai-guide needs a name")
        val activities = readActivities(id, c, lenient)
        val cue = Cue(id, trigger, narration, repeat, presentations, gapMin, activities, song)
        // Producers fetched by area count what they read out by their own rule (API-MATERIALS P-8).
        if (tick && cue.areaOnly && c.has("repeat")) reject(RejectCode.BAD_CUE, "$id: a tick cue of producers fetched by area has no repeat")
        return cue
    }

    /**
     * The song of a cue's `{ "as": "song", "song": "<id>" }`, or null without one: at a spot or point only, one, and
     * last. Whether the operator's catalog has it is the review's to check; the app passes over one it doesn't find.
     */
    private fun readSong(cue: String, present: List<JSONObject>, trigger: Trigger): String? {
        val at = present.indices.filter { present[it].opt("as") == AS_SONG }
        if (at.isEmpty()) return null
        if (at.size > 1) reject(RejectCode.BAD_CUE, "$cue: ${at.size} songs (max 1)")
        if (at[0] != present.lastIndex) reject(RejectCode.BAD_CUE, "$cue: the song must come last")
        if (trigger !is Trigger.Spot && trigger !is Trigger.Point) reject(RejectCode.BAD_CUE, "$cue: a song is for a spot or point cue")
        val p = present[at[0]]
        listOf("resource", "resources", "source", "sources", "params").firstOrNull { p.optNullable(it) != null }
            ?.let { reject(RejectCode.BAD_CUE, "$cue: a song takes no $it") }
        val id = p.string("song", RejectCode.BAD_CUE)
        if (!SONG_ID.matches(id)) reject(RejectCode.BAD_CUE, "$cue: song \"$id\"")
        return id
    }

    /**
     * `activities` of a cue (REQ-CHANNEL-CONTROLS D-12): 1–3 different ways of going. An app drops the values it doesn't
     * know, and the cue if none is left: such a cue is for other apps.
     */
    private fun readActivities(id: String, c: JSONObject, lenient: Boolean): Set<Activity>? {
        if (c.optNullable("activities") == null) return null
        val written = c.list("activities", RejectCode.BAD_CUE).strings("$id activities", RejectCode.BAD_CUE)
        if (written.size !in 1..3 || written.toSet().size != written.size) reject(RejectCode.BAD_CUE, "$id: activities must be 1..3 different values")
        val known = written.mapNotNull { a -> parseEnum<Activity>(a) ?: if (lenient) null else reject(RejectCode.BAD_VALUE, "$id: activities \"$a\"") }
        if (known.isEmpty()) unknownValue(RejectCode.BAD_CUE, "$id: activities this app doesn't know")
        return known.toSet()
    }

    private fun readTrigger(id: String, t: JSONObject): Trigger = when (val type = t.string("type", RejectCode.BAD_CUE)) {
        "spot" -> if (t.optNullable("any") == true) {
            if (t.has("osm")) reject(RejectCode.BAD_CUE, "$id: osm and any together")
            val kinds = t.list("categories", RejectCode.BAD_CUE).strings("$id categories", RejectCode.BAD_CUE)
                .map { parseEnum<SpotKind>(it) ?: unknownValue(RejectCode.BAD_CUE, "$id: category \"$it\"") }
            if (kinds.size !in 1..8 || kinds.toSet().size != kinds.size) reject(RejectCode.BAD_CUE, "$id: categories must be 1..8 different kinds")
            Trigger.AnySpot(kinds)
        } else {
            if (t.has("any")) reject(RejectCode.BAD_CUE, "$id: any must be true when written")
            val osm = t.string("osm", RejectCode.BAD_CUE)
            if (!OSM.matches(osm)) reject(RejectCode.BAD_CUE, "$id: osm \"$osm\"")
            Trigger.Spot(osm, t.optString("name", RejectCode.BAD_CUE)?.also { checkLength("$id name", it, 1, 60, RejectCode.BAD_CUE) })
        }
        "point" -> {
            val lat = t.double("lat", RejectCode.BAD_CUE)
            val lon = t.double("lon", RejectCode.BAD_CUE)
            val radius = t.int("radiusM", RejectCode.BAD_CUE)
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) reject(RejectCode.BAD_CUE, "$id: the point is not on the earth")
            if (radius !in 20..300) reject(RejectCode.BAD_CUE, "$id: radiusM $radius (20..300)")
            Trigger.Point(lat, lon, radius, t.optString("name", RejectCode.BAD_CUE)?.also { checkLength("$id name", it, 1, 60, RejectCode.BAD_CUE) })
        }
        "event" -> t.string("event", RejectCode.BAD_CUE).let { e ->
            Trigger.Event(CueEvent.parse(e) ?: unknownValue(RejectCode.BAD_CUE, "event \"$e\""))
        }
        else -> unknownValue(RejectCode.BAD_CUE, "$id: trigger type \"$type\"")
    }

    private fun readPresentation(
        cue: String, p: JSONObject, resources: Resources, collections: List<CollectionUse>, selectors: List<Selector>, lenient: Boolean,
    ): Presentation {
        val presentAs = p.string("as", RejectCode.BAD_CUE).let { parseEnum<PresentAs>(it) ?: unknownValue(RejectCode.BAD_CUE, "as \"$it\"") }
        val written = listOf("resource", "resources", "source", "sources").filter { p.optNullable(it) != null }
        if (written.size != 1) reject(RejectCode.BAD_CUE, "$cue: ${presentAs.json} needs one of resource, resources, source or sources")
        val many = written[0] == "resources" || written[0] == "sources"
        if (many && presentAs != PresentAs.SHEET) reject(RejectCode.BAD_CUE, "$cue: only a sheet shows several items")
        val asWritten: List<List<Reference>> = when (written[0]) {
            "resource" -> listOf(listOf(Reference.Self(p.string("resource", RejectCode.BAD_CUE))))
            "resources" -> p.list("resources", RejectCode.BAD_CUE).strings("$cue resources", RejectCode.BAD_CUE).map { listOf(Reference.Self(it)) }
            "source" -> listOf(candidates(cue, p.required("source", RejectCode.BAD_CUE)))
            else -> p.list("sources", RejectCode.BAD_CUE).map { candidates(cue, it) }
        }
        if (asWritten.isEmpty() || asWritten.size > 10) reject(RejectCode.BAD_CUE, "$cue: ${asWritten.size} items on the sheet (1..10)")
        // An app passes over built-in producers it doesn't know, as if they had nothing (API-MATERIALS 互換性).
        val items = if (!lenient) asWritten else asWritten.map { c -> c.filter { it !is Reference.BuiltIn || BuiltInProducers.byId(it.id) != null } }
        if (items.any { it.isEmpty() }) unknownValue(RejectCode.BAD_CUE, "$cue: no candidate this app knows")
        items.flatten().forEach { check(cue, presentAs, it, resources, collections, selectors) }
        val params = p.optNullable("params")?.let { v ->
            readParams(cue, v as? JSONObject ?: reject(RejectCode.BAD_CUE, "$cue: params is not an object"), items, lenient)
        } ?: CueParams.NONE
        return Presentation(presentAs, items, params)
    }

    /** `present[].params`: only what the built-in producers among the candidates declare, with a rule for its values (API-MATERIALS I-8). */
    private fun readParams(cue: String, o: JSONObject, items: List<List<Reference>>, lenient: Boolean): CueParams {
        val declared = items.flatten().filterIsInstance<Reference.BuiltIn>().mapNotNull { BuiltInProducers.byId(it.id) }.flatMap { it.params }.toSet()
        var params = CueParams.NONE
        for (key in o.keySet()) {
            if (key !in declared) reject(RejectCode.BAD_CUE, "$cue: no producer here takes \"$key\"")
            params = when (key) {
                CueParams.CATEGORIES -> {
                    val written = o.list(key, RejectCode.BAD_CUE).strings("$cue categories", RejectCode.BAD_CUE)
                    if (written.size !in 1..StudioCategory.entries.size || written.toSet().size != written.size) {
                        reject(RejectCode.BAD_CUE, "$cue: categories must be 1..${StudioCategory.entries.size} different values")
                    }
                    // A category this app doesn't know just matches nothing here.
                    params.copy(categories = written.mapNotNull { c -> parseEnum<StudioCategory>(c) ?: if (lenient) null else reject(RejectCode.BAD_VALUE, "$cue: category \"$c\"") })
                }
                CueParams.PRELUDE -> {
                    val written = o.string(key, RejectCode.BAD_CUE)
                    params.copy(prelude = parseEnum<Prelude>(written) ?: if (lenient) Prelude.NONE else reject(RejectCode.BAD_VALUE, "$cue: prelude \"$written\""))
                }
                // Other declared instructions (an AI's persona, a sound) come from the channel's own fields, not from cues.
                else -> reject(RejectCode.BAD_CUE, "$cue: \"$key\" can't be set in a cue")
            }
        }
        return params
    }

    /** One source: a reference, or 1–3 of them in order. */
    private fun candidates(cue: String, value: Any): List<Reference> {
        val texts = when (value) {
            is String -> listOf(value)
            is org.json.JSONArray -> (0 until value.length()).map { value.opt(it) as? String ?: reject(RejectCode.BAD_CUE, "$cue: a source is not a string") }
            else -> reject(RejectCode.BAD_CUE, "$cue: source is neither a string nor a list")
        }
        if (texts.size !in 1..3) reject(RejectCode.BAD_CUE, "$cue: ${texts.size} candidates (1..3)")
        return texts.map { parseReference(cue, it) }
    }

    private fun parseReference(cue: String, text: String): Reference {
        if (text.startsWith(BuiltInProducers.PREFIX)) return Reference.BuiltIn(text)
        val alias = text.substringBefore('#')
        val id = text.substringAfter('#', "").takeIf { '#' in text }
        if (id != null && id.isEmpty()) reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: \"$text\"")
        return if (alias == "self") Reference.Self(id ?: reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: \"self\" needs an id")) else Reference.Alias(alias, id)
    }

    private fun check(
        cue: String, presentAs: PresentAs, ref: Reference, resources: Resources, collections: List<CollectionUse>, selectors: List<Selector>,
    ) {
        fun mismatch(what: String): Nothing = reject(RejectCode.BAD_CUE, "$cue: ${presentAs.json} can't show $what")
        when (ref) {
            is Reference.Self -> {
                val r = resources[ref.id] ?: reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: no resource \"${ref.id}\"")
                if (r.type !in presentAs.types) mismatch("${r.type.json} \"${r.id}\"")
                val max = presentAs.maxTextChars
                val text = resources.texts[r.id]
                if (max != null && text != null && text.charCount() > max) reject(RejectCode.BAD_CUE, "$cue: ${presentAs.json} text \"${r.id}\" over $max chars")
            }
            is Reference.BuiltIn -> {
                val d = BuiltInProducers.byId(ref.id) ?: reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: unknown producer \"${ref.id}\"")
                if (d.types.none { it in presentAs.types }) mismatch(d.id)
            }
            is Reference.Alias -> {
                val selector = selectors.firstOrNull { it.alias == ref.alias }
                when {
                    selector != null -> {
                        if (ref.id != null) reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: selector \"${ref.alias}\" can't name an id")
                        if (selector.type !in presentAs.types) mismatch("${selector.type.json} (selector \"${selector.alias}\")")
                    }
                    collections.none { it.alias == ref.alias } -> reject(RejectCode.UNRESOLVED_REFERENCE, "$cue: \"${ref.alias}\" is not declared")
                }
            }
        }
    }
}

/**
 * The app stage a channel's material needs (API-CHANNEL-PACKAGE M-1: 1 text and images, 2 audio, 3 video).
 * 0 means no material at all. The management system sets `minAppVersion` from it; the app turns
 * away a channel it can't show yet (`unsupported_resource`).
 *
 * What a collection holds is known only once it's read from the list: pass its resources' types
 * by alias as [collectionTypes]. Without them, collections aren't counted, so the result is the
 * least the channel needs.
 */
object MediaStage {
    fun required(media: StationMedia, collectionTypes: (alias: String, id: String?) -> Set<MaterialType> = { _, _ -> emptySet() }): Int {
        if (media.isEmpty) return 0
        val resourceTypes = media.resources.items.associate { it.id to it.type }
        var stage = 1
        for (p in media.cues.flatMap { it.present }) {
            for (ref in p.items.flatten()) {
                val types = when (ref) {
                    is Reference.Self -> listOfNotNull(resourceTypes[ref.id])
                    is Reference.BuiltIn -> BuiltInProducers.byId(ref.id)?.types?.filter { it in p.presentAs.types }.orEmpty()
                    // A selector says its type; a collection, what it holds.
                    is Reference.Alias -> media.selectors.firstOrNull { it.alias == ref.alias }?.let { listOf(it.type) }
                        ?: collectionTypes(ref.alias, ref.id).filter { it in p.presentAs.types }
                }
                types.forEach { stage = maxOf(stage, p.presentAs.stageOf(it)) }
            }
        }
        // Resources a cue doesn't name directly (a transcript, a poster) still count by their type.
        media.resources.items.forEach { stage = maxOf(stage, if (it.type == MaterialType.VIDEO) 3 else if (it.type == MaterialType.AUDIO) 2 else 1) }
        return stage
    }
}

/**
 * What a channel writes that only apps reading REQ-CHANNEL-CONTROLS understand (D-13): spots left out by id, cues
 * for some ways of going only, the AI's narration on a point. An older app turns away the first, fires the
 * second for every way of going, and has nothing for the third; the management system sets `minAppVersions` to
 * the apps that read them. Empty when the channel uses none.
 */
object ChannelControls {
    fun used(station: StationPackage): List<String> = buildList {
        if (station.manifest.skipSpots.isNotEmpty()) add("spots.skip osm")
        if (station.media.cues.any { it.activities != null }) add("cues.activities")
        val aiGuide = Reference.BuiltIn(BuiltInProducers.AI_GUIDE.id)
        if (station.media.cues.any { c -> c.trigger is Trigger.Point && c.present.any { p -> p.items.flatten().contains(aiGuide) } }) {
            add("point builtin:ai-guide")
        }
    }

    /**
     * The resources of a collection the channel declares that are about a spot its `spots.skip` names (D-6): the review
     * turns the channel away for them, as it does a cue on such a spot.
     */
    fun aboutSkipped(manifest: StationManifest, resources: Resources): List<String> = resources.items.filter { r ->
        val about = r.about as? About.Spot ?: return@filter false
        manifest.skipSpots.any { it.matches(about.osm, about.name) }
    }.map { it.id }
}

/**
 * What only apps reading platform REQ-AREA-MATERIALS understand (D-14): material about a town, river or road, and more
 * collections than older apps take. An older app turns away a collection with such material whole, and a channel
 * declaring more than [OLD_MAX_COLLECTIONS]; the management system sets `minAppVersions` to the apps that read them.
 */
object AreaMaterials {
    /** What apps before REQ-AREA-MATERIALS take (MATERIALS D-56). */
    const val OLD_MAX_COLLECTIONS = 10

    /** Whether [resources] hold material about an area. */
    fun inCollection(resources: Resources): Boolean = resources.items.any { it.about is About.Area }

    /** What [station] uses that older apps don't read, given whether each collection it declares holds such material ([areaCollections], by id). */
    fun used(station: StationPackage, areaCollections: Set<String>): List<String> = buildList {
        if (station.media.collections.size > OLD_MAX_COLLECTIONS) add("collections > $OLD_MAX_COLLECTIONS")
        station.media.collections.filter { it.id in areaCollections }.forEach { add("about area: ${it.alias}") }
    }
}
