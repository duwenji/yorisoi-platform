package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.kit.geo.NearbyHighlight
import io.github.duwenji.yorisoi.kit.geo.AreaRef
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.SpotFacts
import io.github.duwenji.yorisoi.kit.geo.SpotGrounds
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.walk.companion.Surroundings
import io.github.duwenji.yorisoi.kit.mood.Environment
import io.github.duwenji.yorisoi.kit.channel.material.Ground
import java.util.Locale

/** Values for the spot-guide prompt files (`guide/user`, `fallback/guide`). The wording lives in the files. */
object GuidePrompt {
    /**
     * OSM tags worth showing the model; the rest (addresses, operators, ids...) is noise. The
     * `wikipedia` and `wikidata` links aren't: an id or a title means nothing to the model, and its
     * facts come in `facts` (platform REQ-WIKIDATA F-17).
     */
    private val USEFUL_TAGS = setOf(
        "historic", "tourism", "amenity", "religion", "denomination", "leisure", "natural",
        "heritage", "start_date", "architect", "description", "inscription", "species",
        "opening_hours", "website", "ele",
        // More of what a spot can be told by (platform TALK-QUALITY P-14).
        "cuisine", "subject", "artist_name", "artwork_type", "memorial", "memorial:type", "material", "operator",
        "old_name", "name:etymology", "opening_date", "bridge:name", "height", "historic:period",
    )

    /**
     * [shareLocation]: the user allows coordinates to go to the AI (off by default). [grounds]: the
     * reviewed texts the AI may take as fact (API-MATERIALS「AI の根拠」), each with whose it is. [sky]:
     * the season, the light and the kind of sky only, as the guide is kept and used again (platform
     * REQ-ENVIRONMENT F-10); [moodTone]: the channel speaks in their mood (`mood.tone`). [nearby]: the spots around
     * (platform REQ-NEARBY-TALK F-8), of which only the names and kinds go in. [previewed]: told of
     * ahead a little before (F-11), so the guide doesn't open the same way again.
     */
    /**
     * What a narration's cache key adds for [sky]: the season, the light and the kind of sky it was made
     * under (platform REQ-ENVIRONMENT F-11), so one from a sunny noon isn't told on a rainy night.
     */
    fun skyKey(sky: Environment?): String = sky?.let { "/sky:${it.guideKey}" } ?: ""

    /** Whether [keys] hold a narration for [key] but for the sky it was made under (platform REQ-ENVIRONMENT R-a). */
    fun otherSky(keys: Collection<String>, key: String, sky: Environment?): Boolean {
        val base = key.removeSuffix(skyKey(sky))
        return keys.any { it != key && it.startsWith("$base/sky:") }
    }

    fun spotVars(
        poi: Poi,
        distanceM: Int?,
        shareLocation: Boolean = false,
        grounds: List<Ground> = emptyList(),
        sky: Environment? = null,
        moodTone: Boolean = false,
        nearby: List<NearbyHighlight> = emptyList(),
        previewed: Boolean = false,
        riding: Boolean = false,
        researched: List<Map<String, Any?>>? = null,
        refs: List<SpotRef> = emptyList(),
        bicycle: Boolean = false,
        land: AreaRef? = null,
    ): Map<String, Any?> = mapOf(
        "name" to poi.name,
        "category" to poi.category,
        "distance_m" to distanceM,
        "inside" to (distanceM != null && poi.isInside(distanceM)),
        "tags" to poi.tags.filterKeys { it in USEFUL_TAGS || it.startsWith("name") }
            .map { (k, v) -> "$k=$v" },
        "coords" to if (shareLocation) formatLatLon(poi.lat, poi.lon) else null,
        "season" to sky?.guideVars()?.get("season"),
        "daylight" to sky?.guideVars()?.get("daylight"),
        "sky" to sky?.guideVars()?.get("sky"),
        "mood" to (moodTone && sky != null).takeIf { it },
        "grounded" to grounds.isNotEmpty(),
        // A ground can't close its own tag and pass for the prompt (API-MATERIALS I-15).
        "grounds" to grounds.map { mapOf("text" to fence(it.text), "source" to fence(it.producerName)) }.ifEmpty { null },
        "facts" to facts(poi)?.let { mapOf("lines" to it) },
        "previewed" to previewed,
        "riding" to riding,
        // The walk is by bicycle (platform RIDING R-14).
        "bicycle" to bicycle,
        // What the preparer looked up of the spot (platform AGENT A-41・A-43), when it did.
        "researched" to researched?.takeIf { it.isNotEmpty() }?.let { mapOf("facts" to it) },
        "nearby" to Surroundings.guideVars(nearby.filter { it.poi.id != poi.id }),
        // The 参考の文章, the legends apart (platform REQ-SPOT-REFERENCES F-16, REQ-RICH-TALK F-27).
        "refs" to refItems(refs.filter { it.part != SpotRef.Part.LEGEND }),
        "legends" to refItems(refs.filter { it.part == SpotRef.Part.LEGEND }),
        // The town, river or road the spot is in, for a spot with little to go on (platform TALK-QUALITY P-15).
        "land" to land?.let { a ->
            a.refs.firstOrNull()?.let { r -> mapOf("name" to fence(a.name), "kind" to LAND_KINDS[a.kind], "text" to fence(r.text), "source" to fence(refSource(r))) }
        },
    )

    /**
     * Whether the spot has nothing of its own to go on (platform TALK-QUALITY P-15): no ground, 参考の文章 or researched
     * hint, and map data that doesn't tell of it ([SpotGrounds.mapTells]: its kind, sect, reading or hours alone).
     */
    fun thin(poi: Poi, grounds: List<Ground>, researched: List<Map<String, Any?>>?, refs: List<SpotRef>): Boolean =
        grounds.isEmpty() && researched.isNullOrEmpty() && refs.isEmpty() && !SpotGrounds.mapTells(poi)

    /** Whether there is anything to tell of the spot, its land's story included; without, the AI isn't asked (platform TALK-QUALITY P-4). */
    fun grounded(poi: Poi, grounds: List<Ground>, researched: List<Map<String, Any?>>?, refs: List<SpotRef>, land: AreaRef?): Boolean =
        land != null || !thin(poi, grounds, researched, refs)

    private val LAND_KINDS = mapOf(AreaRef.Kind.TOWN to "町", AreaRef.Kind.RIVER to "川", AreaRef.Kind.ROAD to "街道")

    /** 参考の文章 for a prompt, each with its source's name (「Wikipedia」「東京都墨田区 文化財一覧」); null when none. */
    fun refItems(refs: List<SpotRef>): Map<String, Any?>? =
        refs.map { mapOf("text" to fence(it.text), "source" to fence(refSource(it))) }.ifEmpty { null }?.let { mapOf("items" to it) }

    /** Who a 参考の文章 is from, as the prompt names it. */
    fun refSource(r: SpotRef): String = if (r.isWikipedia) r.publisher else "${r.publisher} ${r.title}".trim()

    /** What the map's data says of the spot, as the spot's sheet shows it (kit-geo SpotFacts); null when nothing. */
    fun facts(poi: Poi): List<String>? {
        val f = SpotFacts.of(poi)
        return (listOfNotNull(f.reading?.let { "読み: $it" }) + f.details.map { "${it.label}: ${it.value}" }).ifEmpty { null }
    }

    private fun fence(text: String) = text.replace('<', '＜').replace('>', '＞')

    /** About 1m of precision; more digits only add noise to the prompt. */
    fun formatLatLon(lat: Double, lon: Double): String = "%.5f, %.5f".format(Locale.ROOT, lat, lon)

    fun fallbackVars(poi: Poi): Map<String, Any?> = mapOf(
        "name" to poi.name,
        "category" to poi.category,
        "description" to poi.tags["description"],
        "start_date" to poi.tags["start_date"],
    )
}
