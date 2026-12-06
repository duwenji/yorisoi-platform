package io.github.duwenji.yorisoi.kit.geo

import org.json.JSONArray
import org.json.JSONObject

/**
 * One text of the `refs` layer (API-SPOT-TILES「参考の文章の層」): a part of a Japanese Wikipedia
 * article, or a municipality's 観光施設一覧・文化財一覧 description, cut and tidied by the operator.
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
 * of as 地名と土地の話 (F-15). [id] is its OpenStreetMap element.
 */
data class AreaRef(val id: String, val name: String, val kind: Kind, val refs: List<SpotRef>) {
    enum class Kind(val json: String) { TOWN("town"), RIVER("river"), ROAD("road") }

    internal companion object {
        fun fromJson(o: JSONObject): AreaRef? {
            val kind = Kind.entries.firstOrNull { it.json == o.optString("kind") } ?: return null
            val refs = SpotRef.list(o.optJSONArray("refs")).filter { it.isWikipedia && it.part != SpotRef.Part.LEGEND }
            if (refs.isEmpty()) return null
            return AreaRef(o.getString("id"), o.getString("name"), kind, refs)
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

    companion object {
        val NONE = SpotReferences(emptyMap(), emptyList())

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

        /** Several tiles' `refs` as one: a spot's texts from its own tile, an area once (AP-16). */
        internal fun merge(tiles: List<SpotReferences>): SpotReferences {
            if (tiles.isEmpty()) return NONE
            val spots = LinkedHashMap<String, List<SpotRef>>()
            val areas = LinkedHashMap<String, AreaRef>()
            for (t in tiles) {
                spots.putAll(t.spots)
                for (a in t.areas) areas.putIfAbsent(a.id, a)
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
