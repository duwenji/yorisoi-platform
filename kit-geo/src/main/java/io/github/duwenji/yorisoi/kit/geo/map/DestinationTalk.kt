package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.kit.geo.OverpassClient
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.requests.DestinationFacts
import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.requests.Place
import io.github.duwenji.yorisoi.kit.requests.RequestLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The place being headed for, as a spot for its introduction (platform REQ-REQUESTS 段 3, F-28): its OSM tags without
 * those said on arriving ([DestinationFacts.forIntro]), so the introduction and the arrival never say the same thing.
 */
data class DestinationSubject(val target: RouteTarget, val poi: Poi, val leftM: Double)

/**
 * What is said on the way to the place the user picked (F-29〜F-35), from [DestinationTracker]'s events: the first turn,
 * the introduction (F-30), near (F-31) and arrived with what helps there (F-32), at most once each (D-14).
 *
 * The introduction is made when the way starts (F-27): by [introByAi] when the app can (the AI's narration of the
 * place, null when it can't), else from the map data ([DestinationFacts.intro]). It is said at the halfway turn, or as
 * soon as it is made on a way shorter than [DestinationTracker.HALFWAY_FROM_M], and before the near turn when that
 * comes first; never after arriving. A place without
 * tags (a facility picked on the map) has no introduction. [placeOf] gives the candidate's place, with its tags.
 */
class DestinationTalk(
    private val scope: CoroutineScope,
    private val mover: Mover,
    private val placeOf: (RouteTarget) -> Place?,
    private val introByAi: suspend (DestinationSubject) -> String?,
    private val say: (String) -> Unit,
    private val record: (String, List<Pair<String, Any?>>) -> Unit = { _, _ -> },
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val holiday: (LocalDate) -> Boolean = { false },
    /** The errand layer's Wikidata values of a place (REQ-WIKIDATA F-31): the introduction's 地図データの情報. */
    private val wikidataOf: (String) -> io.github.duwenji.yorisoi.kit.geo.SpotWikidata? = { null },
) {
    private class Way(val target: RouteTarget, val place: Place?, val short: Boolean) {
        var job: Job? = null
        var intro: String? = null
        var halfway = false
        var introSaid = false
    }

    private var way: Way? = null

    /** Hears of an event on the way (RouteKeeper's onDestination) and says what goes with it. */
    fun on(event: DestinationEvent) {
        // Whether the introduction was said in time, as the way ends (F-40).
        val introSaid = if (event is DestinationEvent.Arrived || event is DestinationEvent.Left || event is DestinationEvent.Ended) {
            synchronized(this) { current(event)?.introSaid }
        } else {
            null
        }
        record("destination", DestinationRecord.fields(event).toList() + listOfNotNull(introSaid?.let { "introSaid" to it }))
        val name = event.target.name
        synchronized(this) {
            when (event) {
                is DestinationEvent.Started -> {
                    end()
                    val w = Way(event.target, placeOf(event.target), event.leftM < DestinationTracker.HALFWAY_FROM_M)
                    way = w
                    say(RequestLines.destinationStarted(name, event.leftM, event.bearingDeg, mover))
                    w.job = w.place?.takeIf { it.tags.isNotEmpty() }?.let { makeIntro(w, it, event.leftM) }
                }
                is DestinationEvent.Halfway -> current(event)?.let { w ->
                    w.halfway = true
                    sayIntro(w)
                }
                is DestinationEvent.Near -> {
                    // Near before halfway (riding, near is 500 m): the introduction goes first all the same (F-31).
                    current(event)?.let { w ->
                        w.halfway = true
                        sayIntro(w)
                    }
                    say(RequestLines.destinationNear(name, event.leftM, event.bearingDeg))
                }
                is DestinationEvent.Arrived -> {
                    val w = current(event)
                    end()
                    val at = now()
                    val facts = w?.place?.tags?.let { DestinationFacts.arrival(it, at, holiday = holiday(at.toLocalDate()), holidayBefore = holiday(at.toLocalDate().minusDays(1))) }.orEmpty()
                    say(RequestLines.destinationArrived(name, facts))
                }
                is DestinationEvent.Rerouted -> say(RequestLines.destinationRerouted(name, event.distanceM, event.bearingDeg))
                is DestinationEvent.Left -> {
                    end()
                    say(RequestLines.destinationLeft(name))
                }
                // Taken off or another picked: nothing is said, and what was being made is dropped (F-35).
                is DestinationEvent.Ended -> if (current(event) != null) end()
            }
        }
    }

    private fun makeIntro(w: Way, place: Place, leftM: Double): Job = scope.launch {
        val poi = Poi(place.id, w.target.name, place.lat, place.lon, OverpassClient.categoryOf(place.tags), DestinationFacts.forIntro(place.tags), wikidata = wikidataOf(place.id))
        val started = System.currentTimeMillis()
        val byAi = try {
            introByAi(DestinationSubject(w.target, poi, leftM))?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val text = byAi ?: DestinationFacts.intro(w.target.name, place.tags)
        record("destination_intro", listOf("how" to if (byAi != null) "ai" else if (text != null) "map" else "none", "tookMs" to System.currentTimeMillis() - started))
        synchronized(this@DestinationTalk) {
            if (way !== w) return@launch
            w.intro = text
            sayIntro(w)
        }
    }

    /** Says the introduction when it is made and its turn has come (F-30); at most once. */
    private fun sayIntro(w: Way) {
        val text = w.intro ?: return
        if (w.introSaid || !(w.short || w.halfway)) return
        w.introSaid = true
        say(text)
    }

    private fun current(event: DestinationEvent): Way? = way?.takeIf { it.target == event.target }

    private fun end() {
        way?.job?.cancel()
        way = null
    }
}
