package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.kit.geo.Geohash
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * The 参考の文章 of the tiles around (platform REQ-SPOT-REFERENCES F-14), read again after [EVERY_M]: kept
 * tiles are used without asking ([fetch] is `SpotRepository.references`). None that can be had is no error:
 * the last ones stay, and the talk goes on without them.
 *
 * A spot to be told of with no Wikipedia text in the layer is asked of the operator's relay ([ask], `POST /v1/refs`;
 * platform REQ-SPOT-REFERENCES F-29): once a day on this device ([asked]), with only its tile and id. What it finds
 * is used at once when it comes in time ([ASK_WAIT_MS]), else from then on (R-6).
 */
class References(
    private val fetch: suspend (LatLon) -> SpotReferences,
    private val onRead: (SpotReferences) -> Unit = {},
    private val onError: (Exception) -> Unit = {},
    /** The relay's texts for a spot's tile and id; null in a build without a relay. */
    private val ask: (suspend (tile: String, spot: String) -> List<SpotRef>)? = null,
    private val asked: AskedToday = AskedToday.InMemory(),
    private val today: () -> LocalDate = LocalDate::now,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    /** The relay's texts by spot, added to each reading: the kept tiles may be older than the relay's writing. */
    private val found = ConcurrentHashMap<String, List<SpotRef>>()

    /** The asks under way by spot, so a second wish for one waits for the same answer. */
    private val asking = ConcurrentHashMap<String, Deferred<Unit>>()

    /** The last ones read; [SpotReferences.NONE] before any. */
    @Volatile
    var current: SpotReferences = SpotReferences.NONE
        private set

    private var at: LatLon? = null
    private val mutex = Mutex()

    /** The 参考の文章 around [here], read again when it is [EVERY_M] or more from where they were last read. */
    suspend fun around(here: LatLon): SpotReferences = mutex.withLock {
        val last = at
        if (last != null && RouteGeometry.distanceM(last, here) < EVERY_M) return current
        val read = try {
            fetch(here)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e)
            return current
        }
        current = read.plus(found)
        at = here
        onRead(current)
        current
    }

    /**
     * The texts of [poi] for its narration ([SpotReferences.forGuide]), the relay asked first when the layer has no
     * Wikipedia text of it (F-29); waited for at most [waitMs].
     */
    suspend fun forGuide(poi: Poi, waitMs: Long = ASK_WAIT_MS): List<SpotRef> {
        val refs = around(LatLon(poi.lat, poi.lon))
        val asking = lookUp(poi, refs) ?: return refs.forGuide(poi)
        withTimeoutOrNull(waitMs) { asking.await() }
        return current.forGuide(poi)
    }

    /**
     * Asks the relay for [poi]'s texts without waiting (F-29: a spot the preparer looks up); the ask, or null when none
     * is needed or allowed.
     */
    fun lookUp(poi: Poi, refs: SpotReferences = current): Deferred<Unit>? {
        val ask = ask ?: return null
        asking[poi.id]?.let { return it }
        // A spot from Overpass isn't in the tiles the relay reads; a spot with a text needs none (F-29・F-30).
        if (!poi.fromTile || poi.name.isBlank() || refs.hasWikipedia(poi) || found.containsKey(poi.id)) return null
        if (!asked.take(poi.id, today())) return null
        // Kept as under way before it starts, so its end can't come before.
        val job = scope.async(start = CoroutineStart.LAZY) {
            try {
                val texts = ask(Geohash.encode(poi.lat, poi.lon, TILE_PRECISION), poi.id).filter { it.isWikipedia }
                if (texts.isNotEmpty()) {
                    found[poi.id] = texts
                    current = current.plus(mapOf(poi.id to texts))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Off, its limit reached, or unreachable: the talk goes on without (F-29); asked again tomorrow.
                onError(e)
            } finally {
                asking.remove(poi.id)
            }
        }
        asking[poi.id] = job
        job.start()
        return job
    }

    /** The spots asked of the relay on a day, so each is asked once a day on this device (F-29). */
    interface AskedToday {
        /** True, and kept, when [spot] wasn't asked on [day]; false when it was. */
        fun take(spot: String, day: LocalDate): Boolean

        class InMemory : AskedToday {
            private var day: LocalDate? = null
            private val spots = HashSet<String>()

            @Synchronized
            override fun take(spot: String, day: LocalDate): Boolean {
                if (this.day != day) {
                    this.day = day
                    spots.clear()
                }
                return spots.add(spot)
            }
        }
    }

    companion object {
        const val EVERY_M = 500.0

        /** How long a narration waits for the relay's texts (F-29, R-6): it finds one in some 3 to 6 seconds. */
        const val ASK_WAIT_MS = 8_000L

        /** The tiles' geohash length (API-SPOT-TILES ST-3). */
        const val TILE_PRECISION = 5
    }
}
