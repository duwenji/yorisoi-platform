package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.geo.Poi

/** A spot within reach that hasn't been talked about on this walk. */
data class SpotCandidate(
    val poi: Poi,
    val distanceM: Float,
    /** Visited on an earlier walk: the companion would say "welcome back" rather than guide. */
    val visitedBefore: Boolean,
    val planned: Boolean = false,
)

/** Picks the one spot to talk about next, the way the channel in use wants it. */
object SpotChooser {
    /** Lifts a preferred kind to the level of a well-documented spot of another kind. */
    const val PREFER_BONUS = 2

    /** Lifts a spot marked an attraction or historic to a documented one's level, when the well-known come first. */
    const val LANDMARK_BONUS = 2

    /**
     * A well-known spot, for an app where those come first (yorisoi-tabiguide REQ-TABIGUIDE F-2): documented or
     * designated ([Poi.notability]), or marked an attraction or historic in OpenStreetMap.
     */
    fun isLandmark(poi: Poi): Boolean = poi.notability > 0 || marked(poi)

    private fun marked(poi: Poi): Boolean = poi.tags["tourism"] == "attraction" || "historic" in poi.tags

    /**
     * @param prefer categories (`Poi.category`) to bring up first
     * @param skip categories not to bring up on walks (they stay on the map and the list)
     * @param newSpots whether to guide at spots never visited before
     * @param revisits whether to remark on spots visited on earlier walks
     * @param landmarks whether the well-known spots ([isLandmark]) come first
     * @param onlyLandmarks only the well-known spots (and the planned ones): one not yet talked of is near
     */
    fun pick(
        candidates: List<SpotCandidate>,
        prefer: Set<String>,
        skip: Set<String>,
        newSpots: Boolean,
        revisits: Boolean,
        landmarks: Boolean = false,
        onlyLandmarks: Boolean = false,
    ): SpotCandidate? = rank(candidates, prefer, skip, newSpots, revisits, landmarks, onlyLandmarks).firstOrNull()

    fun rank(
        candidates: List<SpotCandidate>,
        prefer: Set<String>,
        skip: Set<String>,
        newSpots: Boolean,
        revisits: Boolean,
        landmarks: Boolean = false,
        onlyLandmarks: Boolean = false,
    ): List<SpotCandidate> = candidates
        .filter { !onlyLandmarks || it.planned || isLandmark(it.poi) }
        .filter { it.poi.category !in skip }
        .filter { if (it.visitedBefore) revisits else newSpots }
        // The candidates not picked stay candidates: they get their turn once the gap passes, if still in reach.
        .sortedWith(
            compareByDescending<SpotCandidate> { it.planned }
                .thenByDescending { score(it.poi, prefer, landmarks) }
                .thenBy { it.distanceM }
        )

    private fun score(poi: Poi, prefer: Set<String>, landmarks: Boolean): Int =
        poi.notability + (if (poi.category in prefer) PREFER_BONUS else 0) + (if (landmarks && marked(poi)) LANDMARK_BONUS else 0)
}
