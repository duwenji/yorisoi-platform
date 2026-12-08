package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/**
 * The 参考の文章 of the tiles around (platform REQ-SPOT-REFERENCES F-14), read again after [EVERY_M]: kept
 * tiles are used without asking ([fetch] is `SpotRepository.references`). None that can be had is no error:
 * the last ones stay, and the talk goes on without them.
 */
class References(
    private val fetch: suspend (LatLon) -> SpotReferences,
    private val onRead: (SpotReferences) -> Unit = {},
    private val onError: (Exception) -> Unit = {},
) {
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
        current = read
        at = here
        onRead(read)
        read
    }

    companion object {
        const val EVERY_M = 500.0
    }
}
