package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.Words
import java.time.LocalDateTime

/**
 * A place found for a request: a shop or station of the errand layer, or a facility of the base layer. [tags] are its
 * OSM tags (none for a facility, whose tiles keep only the kind, the place and the name); [label] says what it is when
 * it has no [name] (a facility's kind: 「トイレ」); [bearingDeg] is the way to it from the user, clockwise from north.
 */
data class Place(
    val id: String,
    val name: String?,
    val lat: Double,
    val lon: Double,
    val distanceM: Double,
    val bearingDeg: Double? = null,
    val tags: Map<String, String> = emptyMap(),
    val label: Words? = null,
)

/**
 * A place offered, with its [number] on the map (1 up) and whether it is [open] now; null for a facility, which has
 * no hours to tell (a toilet, a bench), offered as open.
 */
data class Candidate(val number: Int, val place: Place, val open: OpenState?)

/** Which places to offer for a request, and in what order (F-6〜F-8). */
object Candidates {
    /** The most the fixed line says (F-8). */
    const val SPOKEN = 3

    /** The most the map shows (F-8). */
    const val SHOWN = 10

    /**
     * The places to show, numbered: those within the range that meet the conditions and aren't closed at [at]; the
     * open ones first and the unknown after, each nearest first; of a chain (the same `brand`, or else the same name)
     * only the first. [holiday] and [holidayBefore] are for the rules with `PH` (OpeningHours).
     */
    fun choose(
        places: List<Place>,
        request: Request,
        at: LocalDateTime,
        holiday: Boolean = false,
        holidayBefore: Boolean = false,
    ): List<Candidate> {
        val seen = mutableSetOf<String>()
        return places.asSequence()
            .filter { it.distanceM <= request.rangeM && request.accepts(it.tags) }
            .map { it to if (request.kind.hasHours) stateOf(it, at, holiday, holidayBefore) else null }
            .filter { (_, state) -> state != OpenState.CLOSED }
            .sortedWith(compareBy({ (_, state) -> if (state == OpenState.UNKNOWN) 1 else 0 }, { (place, _) -> place.distanceM }))
            .filter { (place, _) -> chainOf(place)?.let(seen::add) ?: true }
            .take(SHOWN)
            .mapIndexed { i, (place, state) -> Candidate(i + 1, place, state) }
            .toList()
    }

    private fun stateOf(place: Place, at: LocalDateTime, holiday: Boolean, holidayBefore: Boolean): OpenState? =
        if (place.tags.isEmpty()) null else OpeningHours.stateAt(place.tags["opening_hours"], at, holiday, holidayBefore)

    private fun chainOf(place: Place): String? =
        place.tags["brand"]?.takeIf { it.isNotBlank() } ?: place.name?.takeIf { it.isNotBlank() }
}
