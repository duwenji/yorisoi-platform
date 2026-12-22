package io.github.duwenji.yorisoi.kit.geo

import org.json.JSONArray
import org.json.JSONObject

/**
 * One text of the `refs` layer (API-SPOT-TILES「参考の文章の層」): a part of a Japanese Wikipedia
 * article, a municipality's 観光施設一覧・文化財一覧・公園一覧 description, or an OSM information board's
 * text (REQ-SPOT-REFERENCES F-27・F-28), cut and tidied by the operator.
 * Given to the AI as 参考の文章 (AI-ROLES H-5), never as material; [publisher], [title], [url] and
 * [license] are for the credit shown beside what was said (REQ-SPOT-REFERENCES F-21).
 */
data class SpotRef(
    val source: Source,
    val part: Part,
    val text: String,
    val title: String,
    val publisher: String,
    val url: String,
    val license: String,
    val retrieved: String,
) {
    enum class Source(val json: String) {
        WIKIPEDIA("wikipedia"),
        MUNICIPAL_TOURISM("municipal-tourism"),
        MUNICIPAL_HERITAGE("municipal-heritage"),
        MUNICIPAL_PARK("municipal-park"),
        OSM_BOARD("osm-board"),
    }

    /** `summary` (the article's lead, a municipality's description), `history`, and `legend` (to be told as a legend). */
    enum class Part(val json: String) { SUMMARY("summary"), HISTORY("history"), LEGEND("legend") }

    val isWikipedia: Boolean get() = source == Source.WIKIPEDIA

    /** [license] as people read it (「CC BY-SA 4.0」「公共データ利用規約 第1.0版」), for the credit. */
    val licenseLabel: String get() = LICENSE_LABELS[license] ?: license

    internal companion object {
        private val LICENSE_LABELS = mapOf(
            "CC-BY-SA-4.0" to "CC BY-SA 4.0",
            "CC-BY-4.0" to "CC BY 4.0",
            "CC-BY-2.1-JP" to "CC BY 2.1 JP",
            "CC-BY" to "CC BY",
            "CC0-1.0" to "CC0 1.0",
            "PDL-1.0" to "公共データ利用規約 第1.0版",
            "ODbL-1.0" to "ODbL 1.0",
        )

        /** An entry, or null when it has a source or part this version doesn't know (API-SPOT-TILES AP-16). */
        fun fromJson(o: JSONObject): SpotRef? {
            val source = Source.entries.firstOrNull { it.json == o.optString("source") } ?: return null
            val part = Part.entries.firstOrNull { it.json == o.optString("part") } ?: return null
            val text = o.optString("text").takeIf { it.isNotBlank() } ?: return null
            val url = o.optString("url").takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return null
            return SpotRef(source, part, text, o.optString("title"), o.optString("publisher"), url, o.optString("license"), o.optString("retrieved"))
        }

        fun list(a: JSONArray?): List<SpotRef> = a?.let { (0 until it.length()).mapNotNull { i -> fromJson(it.getJSONObject(i)) } }.orEmpty()
    }
}

/**
 * A town, river or road with its Wikipedia texts (`areas`, platform REQ-RICH-TALK F-5〜F-8): talked
 * of as 地名と土地の話 (F-15). [id] is its OpenStreetMap element; [points] are a town's representative
 * point, or a river's or road's line thinned to about 200 m (API-SPOT-TILES `points`). Near one, those of one kind
 * and name are taken as one, with all their [ids] (platform REQ-AREA-MATERIALS D-6).
 */
data class AreaRef(
    val id: String,
    val name: String,
    val kind: Kind,
    val refs: List<SpotRef>,
    val points: List<LatLon> = emptyList(),
    val ids: Set<String> = setOf(id),
) {
    enum class Kind(val json: String) { TOWN("town"), RIVER("river"), ROAD("road") }

    /** What it is known by in what was said of it: one river is one, whichever of its stretches (REQ-AREA-MATERIALS D-6). */
    val key: String get() = "${kind.json}:$name"

    /** Meters from the point to the nearest of [points]; [Double.MAX_VALUE] with none. */
    fun distanceM(lat: Double, lon: Double): Double {
        val here = LatLon(lat, lon)
        return points.minOfOrNull { RouteGeometry.distanceM(here, it) } ?: Double.MAX_VALUE
    }

    /** How near the point must be for this to be talked of there (REQ-RICH-TALK F-15). */
    val reachM: Double get() = if (kind == Kind.TOWN) TOWN_REACH_M else LINE_REACH_M

    companion object {
        /** A town is talked of within this of its representative point (REQ-RICH-TALK F-15). */
        const val TOWN_REACH_M = 1_000.0

        /** A river or road is talked of within this of one of its points (REQ-RICH-TALK F-15). */
        const val LINE_REACH_M = 300.0

        internal fun fromJson(o: JSONObject): AreaRef? {
            val kind = Kind.entries.firstOrNull { it.json == o.optString("kind") } ?: return null
            val refs = SpotRef.list(o.optJSONArray("refs")).filter { it.isWikipedia && it.part != SpotRef.Part.LEGEND }
            if (refs.isEmpty()) return null
            // Without its position it can't be told whether it is near (AP-16).
            val points = points(o.optJSONArray("points")).ifEmpty { return null }
            return AreaRef(o.getString("id"), o.getString("name"), kind, refs, points)
        }

        /** `[lat, lon, …]`, leaving out a pair that isn't a position. */
        private fun points(a: JSONArray?): List<LatLon> {
            if (a == null) return emptyList()
            return (0 until a.length() / 2).mapNotNull { i ->
                val lat = a.optDouble(2 * i)
                val lon = a.optDouble(2 * i + 1)
                if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) null else LatLon(lat, lon)
            }
        }
    }
}

/**
 * The `refs` of the tiles around a point (API-SPOT-TILES AP-14〜AP-16): each spot's texts by its id,
 * and the towns, rivers and roads, each once. Empty when the layer can't be had (AP-15).
 */
data class SpotReferences(val spots: Map<String, List<SpotRef>>, val areas: List<AreaRef>) {
    /** The texts of [poi]; none for a spot from Overpass (AP-15). */
    fun of(poi: Poi): List<SpotRef> = if (poi.fromTile) spots[poi.id].orEmpty() else emptyList()

    /**
     * The spot's 一言 for the list of the spots around (platform REQ-RICH-TALK F-14): the first
     * sentence of its texts, the Wikipedia summary's first, at most [ONE_LINE_MAX] characters; null
     * when it has no text, or none whose first sentence is that short.
     */
    fun oneLine(poi: Poi): String? {
        val refs = of(poi)
        val ordered = refs.filter { it.isWikipedia && it.part == SpotRef.Part.SUMMARY } + refs.filter { !it.isWikipedia }
        return ordered.firstNotNullOfOrNull { firstSentence(it.text) }
    }

    /**
     * The texts of [poi] for its narration (REQ-SPOT-REFERENCES F-16, REQ-RICH-TALK N-1): the municipalities' first,
     * then Wikipedia's summary, history and legend, each cut at a sentence to its share ([PART_MAX]) and all
     * within [GUIDE_MAX] characters. A text cut shorter than [MIN_TEXT] is left out.
     */
    fun forGuide(poi: Poi): List<SpotRef> = fit(of(poi).sortedBy { order(it) }, GUIDE_MAX)

    val isEmpty: Boolean get() = spots.isEmpty() && areas.isEmpty()

    /** Whether the layer has a Wikipedia text of [poi]; without one the relay may be asked for it (REQ-SPOT-REFERENCES F-29). */
    fun hasWikipedia(poi: Poi): Boolean = of(poi).any { it.isWikipedia }

    /**
     * These with the texts the relay found (REQ-SPOT-REFERENCES F-29・F-32) added to their spots, each text once: the
     * kept tiles may be older than the relay's writing.
     */
    fun plus(found: Map<String, List<SpotRef>>): SpotReferences {
        if (found.isEmpty()) return this
        val all = LinkedHashMap(spots)
        for ((id, refs) in found) all[id] = (all[id].orEmpty() + refs).distinctBy { it.source to it.text }
        return copy(spots = all)
    }

    /**
     * These with only the areas near the point, nearest first (REQ-RICH-TALK F-15, API-SPOT-TILES AP-16): a tile is
     * some 5 km across, so a town in the same tiles may be far from where one is.
     */
    fun near(lat: Double, lon: Double): SpotReferences =
        copy(areas = merged(areas.map { it to it.distanceM(lat, lon) }.filter { (a, d) -> d <= a.reachM }.sortedBy { it.second }.map { it.first }))

    companion object {
        val NONE = SpotReferences(emptyMap(), emptyList())

        /** One spot's entries as the relay gives them (API-AI-RELAY `POST /v1/refs`), leaving out those this version can't read (AP-16). */
        fun entries(a: JSONArray?): List<SpotRef> = SpotRef.list(a)

        /**
         * [areas] (nearest first) with those of one kind and name taken as one (REQ-AREA-MATERIALS D-6): the nearest one's
         * id, all ids and points, and the texts without repeats. The tiles hold a river's stretches as elements of their own.
         */
        fun merged(areas: List<AreaRef>): List<AreaRef> = areas.groupBy { it.key }.values.map { same ->
            val first = same.first()
            if (same.size == 1) first
            else first.copy(refs = same.flatMap { it.refs }.distinctBy { it.text }, points = same.flatMap { it.points }, ids = same.flatMapTo(LinkedHashSet()) { it.ids })
        }

        /** All the texts of one narration (REQ-RICH-TALK N-1). */
        const val GUIDE_MAX = 1_300

        /** Each part's share of [GUIDE_MAX] (REQ-RICH-TALK N-1): a municipality's text is 300 at most already. */
        val PART_MAX: Map<SpotRef.Part, Int> = mapOf(SpotRef.Part.SUMMARY to 400, SpotRef.Part.HISTORY to 600, SpotRef.Part.LEGEND to 300)

        /** A text cut shorter than this says too little (REQ-RICH-TALK F-2). */
        const val MIN_TEXT = 30

        private fun order(r: SpotRef): Int = when {
            !r.isWikipedia -> if (r.source == SpotRef.Source.MUNICIPAL_HERITAGE) 0 else 1
            else -> 2 + r.part.ordinal
        }

        /** [refs] in their order, each cut to its share and what is left of [max]. */
        fun fit(refs: List<SpotRef>, max: Int): List<SpotRef> {
            var left = max
            return refs.mapNotNull { r ->
                val share = minOf(left, PART_MAX[r.part] ?: left)
                val text = cut(r.text, share)?.takeIf { it.length >= MIN_TEXT } ?: return@mapNotNull null
                left -= text.length
                r.copy(text = text)
            }
        }

        /** [text] whole if it fits [max], else up to its last sentence end within [max]; null when no sentence fits. */
        internal fun cut(text: String, max: Int): String? {
            if (text.length <= max) return text
            val end = text.lastIndexOfAny(charArrayOf('。', '！', '？'), max - 1)
            return if (end < 0) null else text.substring(0, end + 1)
        }

        /** REQ-RICH-TALK F-14. */
        const val ONE_LINE_MAX = 60

        /** A sentence shorter than this (a heritage list's 「町指定史跡。」) says too little; the next one is taken. */
        private const val ONE_LINE_MIN = 12

        internal fun firstSentence(text: String): String? =
            Regex("[^。！？]*[。！？]").findAll(text).map { it.value.trim() }
                .firstOrNull { it.length >= ONE_LINE_MIN }
                ?.takeIf { it.length <= ONE_LINE_MAX }

        /** Several tiles' `refs` as one: a spot's texts from its own tile, an area once with the points of all (AP-16). */
        internal fun merge(tiles: List<SpotReferences>): SpotReferences {
            if (tiles.isEmpty()) return NONE
            val spots = LinkedHashMap<String, List<SpotRef>>()
            val areas = LinkedHashMap<String, AreaRef>()
            for (t in tiles) {
                spots.putAll(t.spots)
                for (a in t.areas) areas.merge(a.id, a) { old, new -> old.copy(points = (old.points + new.points).distinct()) }
            }
            return SpotReferences(spots, areas.values.toList())
        }

        internal fun parse(o: JSONObject): SpotReferences {
            val spots = LinkedHashMap<String, List<SpotRef>>()
            o.optJSONObject("spots")?.let { s ->
                for (id in s.keys()) SpotRef.list(s.getJSONArray(id)).takeIf { it.isNotEmpty() }?.let { spots[id] = it }
            }
            val areas = o.optJSONArray("areas")?.let { a -> (0 until a.length()).mapNotNull { AreaRef.fromJson(a.getJSONObject(it)) } }.orEmpty()
            return SpotReferences(spots, areas)
        }
    }
}
