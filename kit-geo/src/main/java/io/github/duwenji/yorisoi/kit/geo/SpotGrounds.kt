package io.github.duwenji.yorisoi.kit.geo

/**
 * What there is to tell of a spot (platform TALK-QUALITY P-4・P-15). A spot with no 資料, 参考の文章 or researched hint,
 * whose map data doesn't tell of it ([mapTells]) and which has no land's story ([landAt]), is said with a fixed line
 * ([SpotLine]), without the AI.
 */
object SpotGrounds {
    /** The tags that say something of the spot itself; its kind, sect, reading, hours, fee and operator don't. */
    val TELLING_TAGS: Set<String> = setOf(
        "start_date", "historic:period", "artist_name", "architect", "heritage", "inscription", "subject", "material",
        "old_name", "name:etymology", "opening_date", "bridge:name", "height", "species", "cuisine", "ele",
    )

    private val DESCRIPTION_TAGS = listOf("description:ja", "description")

    /** Whether the map data, the tags or the Wikidata values, says something of [poi] itself. */
    fun mapTells(poi: Poi): Boolean {
        val wd = poi.wikidata
        return TELLING_TAGS.any { !poi.tags[it].isNullOrBlank() } ||
            (wd != null && (!wd.inception.isNullOrBlank() || wd.heritage.isNotEmpty() || wd.architects.isNotEmpty() || wd.founders.isNotEmpty())) ||
            (DESCRIPTION_TAGS.map { poi.tags[it] } + wd?.description).any { it != null && BareText.tells(it) }
    }

    /**
     * The nearest town, river or road within its reach of the point that has something to tell (P-15), with that one
     * text alone; a town whose lead says only its name and its administration is told by its history, or passed over
     * for the next nearest. Null when none has.
     */
    fun landAt(areas: List<AreaRef>, lat: Double, lon: Double): AreaRef? =
        within(areas, lat, lon).firstNotNullOfOrNull { a -> a.refs.firstNotNullOfOrNull(::telling)?.let { a.copy(refs = listOf(it)) } }

    /**
     * Why [poi] has nothing to go on, for the developer's record: `weakMap`, its map data says only such as its kind or
     * hours; `bareLand`, there is land around but its texts tell nothing; `refs`, the 参考の文章 are not used by the
     * channel (`off`), couldn't be had (`unread`), or have none of it (`none`).
     */
    fun lack(poi: Poi, references: SpotReferences, refsAllowed: Boolean): Map<String, Any?> = mapOf(
        "weakMap" to SpotFacts.of(poi).details.isNotEmpty(),
        "bareLand" to (refsAllowed && within(references.areas, poi.lat, poi.lon).any()),
        "refs" to when {
            !refsAllowed -> "off"
            references.isEmpty -> "unread"
            else -> "none"
        },
    )

    private fun within(areas: List<AreaRef>, lat: Double, lon: Double): Sequence<AreaRef> =
        areas.map { it to it.distanceM(lat, lon) }.filter { (a, d) -> d <= a.reachM }.sortedBy { it.second }.asSequence().map { it.first }

    /** [ref] with only what it tells of the land, within its part's length; null when nothing. */
    private fun telling(ref: SpotRef): SpotRef? = BareText.landText(ref.text)
        ?.let { SpotReferences.cut(it, SpotReferences.PART_MAX.getValue(ref.part)) }
        ?.let { ref.copy(text = it) }
}
