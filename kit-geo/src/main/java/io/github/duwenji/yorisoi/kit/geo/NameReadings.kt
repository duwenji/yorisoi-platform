package io.github.duwenji.yorisoi.kit.geo

/** What speech reads a name as (ADR-PLACE-READINGS P-5); [fromSpot] when it is a spot's own reading, not a town's. */
data class NameReading(val reading: String, val fromSpot: Boolean)

/**
 * The names around the point and what speech reads them as (ADR-PLACE-READINGS P-5): each spot's own
 * reading ([SpotFacts.reading]: OSM `name:ja-Hira` and the like, or Wikidata P1814) for its name, then
 * the towns' readings ([NearbyResult.places]) for the names the spots don't have. A spot name with two
 * readings, one of a single character, or one already in kana is left out.
 */
fun NearbyResult.readings(): Map<String, NameReading> {
    val spots = mutableMapOf<String, String>()
    val split = mutableSetOf<String>()
    for (poi in this.spots) {
        val name = poi.name
        val reading = SpotFacts.of(poi).reading?.replace(Regex("[\\s　]"), "")?.takeIf { KANA.matches(it) } ?: continue
        if (name.length < 2 || KANA.matches(name) || name in split) continue
        val seen = spots.putIfAbsent(name, reading)
        if (seen != null && seen != reading) {
            spots.remove(name)
            split += name
        }
    }
    return places.mapValues { NameReading(it.value, fromSpot = false) } + spots.mapValues { NameReading(it.value, fromSpot = true) }
}

private val KANA = Regex("[ぁ-ゖァ-ヺー]+")
