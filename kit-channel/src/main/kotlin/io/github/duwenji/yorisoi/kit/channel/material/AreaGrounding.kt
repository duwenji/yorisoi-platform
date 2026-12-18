package io.github.duwenji.yorisoi.kit.channel.material

import io.github.duwenji.yorisoi.core.format.material.About
import io.github.duwenji.yorisoi.core.format.material.AreaKind
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.kit.channel.Station

/**
 * A town, river or road the app may talk of (platform REQ-RICH-TALK F-15): the tiles' `areas` of one [kind] and
 * [name] near the user, taken as one (REQ-AREA-MATERIALS D-6). [ids] are their OSM ids, [points] all their points.
 */
data class AreaSubject(val kind: AreaKind, val name: String, val ids: Set<String>, val points: List<Pair<Double, Double>>)

/**
 * The channel's texts about an area (platform REQ-AREA-MATERIALS D-2〜D-4), from the collections it declares
 * whose producers let the AI take them as grounds (`grants.grounding`), in the order it declares them. Only what was
 * fetched ahead is read.
 */
object AreaGrounding {
    /** How far a point of the area may be from where the material says it is, for a match by kind and name (D-2). */
    const val SAME_NAME_WITHIN_M = 20_000.0

    fun matches(about: About.Area, area: AreaSubject): Boolean =
        about.osm.any { it in area.ids } ||
            (about.kind == area.kind && about.name == area.name &&
                area.points.any { (lat, lon) -> SubjectMatch.distance(about.lat, about.lon, lat, lon) <= SAME_NAME_WITHIN_M })

    /** At most [max] texts and [maxChars] characters in all (as API-MATERIALS W-22). */
    fun collect(area: AreaSubject, station: Station, max: Int = Grounding.MAX_GROUNDS, maxChars: Int = Grounding.MAX_CHARS): List<Ground> {
        val materials = station.materials ?: return emptyList()
        val grounds = mutableListOf<Ground>()
        var left = maxChars
        for (use in materials.media.collections) {
            val c = materials.collection(use.alias) ?: continue
            if (!c.listed.grants.grounding) continue
            for (r in c.pkg.resources.items) {
                val about = r.about as? About.Area ?: continue
                if (r.type != MaterialType.TEXT || !matches(about, area)) continue
                val text = c.pkg.resources.texts[r.id]?.takeIf { it.isNotBlank() } ?: continue
                val cut = text.take(left)
                grounds += Ground(cut, c.listed.producerName, r.credit?.author, c.listed.id, c.listed.version, r.id)
                left -= cut.length
                if (grounds.size == max || left <= 0) return grounds
            }
        }
        return grounds
    }

    /** Whether the channel has any text about [area] (D-5). */
    fun has(area: AreaSubject, station: Station): Boolean = collect(area, station, max = 1, maxChars = 1).isNotEmpty()
}
