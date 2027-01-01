package io.github.duwenji.yorisoi.kit.walk.companion

import android.location.Location
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.geo.BareText
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlight
import io.github.duwenji.yorisoi.kit.geo.NearbyHighlights
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.SpotReferences

/**
 * The spots around the user that the AI is told of, so that it can talk of what is near
 * (platform REQ-NEARBY-TALK F-6〜F-9): picked from the spots found, leaving out those talked about
 * on this walk, by the channel's kinds.
 */
class Surroundings(
    private val spots: () -> List<Poi>,
    private val location: () -> Location?,
    private val talkedAbout: () -> Set<String>,
    private val station: () -> Station,
    /** The 参考の文章 around, for the nearest spots' 一言 (platform REQ-RICH-TALK F-14). */
    private val references: () -> SpotReferences = { SpotReferences.NONE },
    /** The spots the lines of this walk have named, for [untold]. */
    private val named: () -> Set<String> = { emptySet() },
) {
    /** Around the user now, leaving out [except] too (the spot being told about); empty before a location. */
    fun now(except: String? = null): List<NearbyHighlight> = pick(talkedAbout() + listOfNotNull(except))

    /** Around the user now, for a chat: those a line of this walk has already named are left out too (F-6). */
    fun untold(): List<NearbyHighlight> = pick(talkedAbout() + named())

    private fun pick(exclude: Set<String>): List<NearbyHighlight> {
        val here = location() ?: return emptyList()
        val st = station()
        val picked = NearbyHighlights.pick(
            spots(),
            LatLon(here.latitude, here.longitude),
            headingDeg = heading(here),
            exclude = exclude,
            prefer = st.prefer,
            skip = st.skip,
        )
        // The nearest ones' 一言 (F-14), unless the channel doesn't use 参考の文章 (REQ-SPOT-REFERENCES F-19).
        return if (st.manifest.guideRefs) NearbyHighlights.withOneLines(picked, references()) else picked
    }

    companion object {
        /** Walking speed, below which the bearing says nothing (as for the amenities' direction). */
        private const val MIN_HEADING_SPEED = 0.5f

        fun heading(location: Location): Double? =
            location.bearing.toDouble().takeIf { location.hasBearing() && location.speed >= MIN_HEADING_SPEED }

        /**
         * For the spot guide (`guide/user` の `nearby`): those with a 一言 that says more than the place and the kind only, with it
         * (platform REQ-RICH-TALK F-13). The guide
         * is kept and told again from wherever one comes, so where they are from here isn't in it (D-6).
         */
        fun guideVars(list: List<NearbyHighlight>): Map<String, Any?>? =
            list.filter { it.oneLine?.let(BareText::tells) == true }
                .map { mapOf("name" to it.poi.name, "category" to it.poi.category, "one_line" to it.oneLine?.let(::fence)) }
                .ifEmpty { null }?.let { mapOf("spots" to it) }

        private fun fence(text: String) = text.replace('<', '＜').replace('>', '＞')

        /** For the companion (`companion/situation` の `nearby`): with how far and which way. */
        fun companionVars(list: List<NearbyHighlight>): Map<String, Any?>? =
            list.map {
                mapOf(
                    "name" to it.poi.name,
                    "category" to it.poi.category,
                    "distance_m" to it.distanceM,
                    "compass" to it.compass,
                    "side" to it.side,
                    // The nearest ones' 一言 (F-14).
                    "one_line" to it.oneLine?.let(::fence),
                )
            }.ifEmpty { null }?.let { mapOf("spots" to it) }
    }
}
