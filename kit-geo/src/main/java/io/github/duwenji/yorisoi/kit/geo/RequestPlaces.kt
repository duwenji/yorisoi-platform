package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.kit.requests.Place
import io.github.duwenji.yorisoi.kit.requests.Request
import io.github.duwenji.yorisoi.kit.requests.RequestCondition
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import org.json.JSONObject

/**
 * The places found for a request (REQ-REQUESTS F-5), within its range, nearest first; choose the ones to offer with
 * kit-requests' `Candidates`. [source] is where they came from ([SpotSource.TILES], [SpotSource.KEPT_TILES] or
 * [SpotSource.NETWORK]); [failed] when neither the tiles nor Overpass could be had.
 */
data class RequestPlaces(val places: List<Place>, val source: SpotSource?, val failed: Boolean = false)

/** How a request's places are made from the tiles and from Overpass. Pure logic. */
internal object RequestSearch {
    /** The facility kinds the request looks for in the base layer. */
    fun facilityKinds(kind: RequestKind): Set<FacilityKind> = FacilityKind.entries.filter { it.name in kind.facilities }.toSet()

    /** The places of the tiles' answer within the range: the errand layer's of the kind, and the facilities of its kinds. */
    fun fromTiles(found: SpotTiles.ForRequest, request: Request, from: LatLon): List<Place> {
        val kinds = facilityKinds(request.kind)
        val errands = found.errands.filter { request.kind.matches(it.tags) }.map { place(it.id, it.lat, it.lon, it.tags, from) }
        val facilities = found.facilities.filter { it.kind in kinds }.map { facility(it, from) }
        return within(errands + facilities, request)
    }

    /**
     * The Overpass query for the request's kind and conditions only (API-SPOT-TILES AP-18), one output per statement so
     * that a street of vending machines can't crowd out the rest. Facilities are left out when there are conditions:
     * they have no tags to meet them.
     */
    fun query(request: Request, lat: Double, lon: Double): String {
        val around = "around:${request.rangeM},$lat,$lon"
        val conditions = request.conditions.joinToString("") { filter(it) }
        val errands = request.kind.errand.map { (key, values) ->
            """nwr($around)["name"]["$key"~"^(${values.sorted().joinToString("|")})$"]$NOT_PRIVATE$conditions;"""
        }
        val facilities = if (request.conditions.isNotEmpty()) emptyList() else facilityKinds(request.kind).flatMap { kind ->
            kind.filters.map { "nwr($around)$it;" }
        }
        return "[out:json][timeout:25];\n" + (errands + facilities).joinToString("\n") { "$it\nout tags center $LIMIT;" }
    }

    /** The places of Overpass's answer to [query] within the range. */
    fun fromOverpass(json: String, request: Request, from: LatLon): List<Place> {
        val kinds = facilityKinds(request.kind)
        val elements = JSONObject(json).getJSONArray("elements")
        val found = (0 until elements.length()).mapNotNull { i ->
            val e = elements.getJSONObject(i)
            val tagsJson = e.optJSONObject("tags") ?: return@mapNotNull null
            val tags = tagsJson.keys().asSequence().associateWith { tagsJson.getString(it) }
            val point = if (e.has("lat")) e else e.optJSONObject("center") ?: return@mapNotNull null
            val id = "${e.getString("type")}/${e.getLong("id")}"
            val lat = point.getDouble("lat")
            val lon = point.getDouble("lon")
            // An amenity is never an errand (API-SPOT-TILES「抜き出しの条件」), as in the tiles.
            val kind = FacilityKind.of(tags)
            when {
                kind != null -> if (kind in kinds) {
                    facility(Facility(id, kind, lat, lon, OverpassClient.facilityName(kind, tags["name:ja"] ?: tags["name"], tags["shelter_type"] == "public_transport")), from)
                } else {
                    null
                }
                request.kind.matches(tags) -> place(id, lat, lon, tags, from)
                else -> null
            }
        }
        return within(found.distinctBy { it.id }, request)
    }

    private fun place(id: String, lat: Double, lon: Double, tags: Map<String, String>, from: LatLon): Place {
        val at = LatLon(lat, lon)
        return Place(id, tags["name:ja"] ?: tags["name"], lat, lon, RouteGeometry.distanceM(from, at), RouteGeometry.bearingDeg(from, at), tags)
    }

    /** A facility has no tags (the tiles keep only its kind, place and name); it is said by its kind when it has no name. */
    private fun facility(f: Facility, from: LatLon): Place {
        val at = LatLon(f.lat, f.lon)
        return Place(f.id, f.name, f.lat, f.lon, RouteGeometry.distanceM(from, at), RouteGeometry.bearingDeg(from, at), label = f.kind.labelWords)
    }

    private fun within(places: List<Place>, request: Request) = places.filter { it.distanceM <= request.rangeM }.sortedBy { it.distanceM }

    /** Overpass's filter for a condition, as kit-requests' `RequestCondition.matches` reads the tags. */
    private fun filter(c: RequestCondition): String = when (c) {
        is RequestCondition.Cuisine -> """["cuisine"~"(^|;) *(${c.cuisine.osm.sorted().joinToString("|")}) *(;|$)",i]"""
        RequestCondition.Wheelchair -> """["wheelchair"="yes"]"""
        RequestCondition.Outdoor -> """["outdoor_seating"="yes"]"""
        RequestCondition.Takeaway -> """["takeaway"~"^(yes|only)$"]"""
        RequestCondition.NoSmoking -> """["smoking"~"^(no|outside)$"]"""
    }

    private const val NOT_PRIVATE = """["access"!~"^(private|no)$"]"""

    /** At most this many of each statement: a request offers ten at most. */
    private const val LIMIT = 60
}
