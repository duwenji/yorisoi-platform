package io.github.duwenji.yorisoi.kit.geo

import android.location.Location
import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.kit.requests.Request
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Where the spots shown came from. */
enum class SpotSource {
    /** Overpass, just now. */
    NETWORK,

    /** A kept answer from nearby, new enough to use without asking ([SpotRepository]'s `freshMs`). */
    CACHE,

    /** An older kept answer from nearby, shown while asking Overpass again. */
    STALE,

    /** The nearest kept answer, because Overpass failed or is being given a rest. */
    FALLBACK,

    /** The operator's tiles ([SpotTiles]), of which one at least was asked about just now. */
    TILES,

    /** The operator's tiles kept on the device, without asking: new enough, or the server couldn't be asked. */
    KEPT_TILES,
}

/**
 * Current location, nearby spots and amenities, shared by the UI and the walk service.
 * [shops] gives the eating and shopping kinds the channel in use adds to the search.
 * With a [cache], answers from nearby are used instead of asking the public Overpass servers
 * again, and are what's shown when they fail. [useCache] turns it off for now (the user's choice),
 * neither reading nor keeping answers; [freshMs] is how new an answer must be to use it without
 * asking, up to [SpotCache.MAX_AGE_MS]. After a failed search, the next waits a while
 * ([retryDelaysMs], by default [RETRY_DELAYS_MS]) rather than asking again at the next location;
 * an app that moves fast waits less, as it soon leaves the kept answers behind.
 *
 * [searchCenter] is where to search from a location: the location itself, or a point ahead of it
 * for an app that moves fast (a cyclist's). [signals] adds the traffic signals to the search, and
 * [facilityKinds] are the amenities searched (a walker's by default).
 *
 * With [tiles], the operator's tiles are used first, kept in the [cache]'s folder the same way;
 * Overpass, and the kept answers from it, only when a tile can't be had (API-SPOT-TILES AP-7).
 */
class SpotRepository(
    private val overpass: OverpassClient,
    private val shops: () -> Set<SpotKind> = { emptySet() },
    private val cache: SpotCache? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val useCache: () -> Boolean = { true },
    private val freshMs: () -> Long = { SpotCache.FRESH_MS },
    private val searchCenter: (Location) -> LatLon = { LatLon(it.latitude, it.longitude) },
    private val signals: Boolean = false,
    private val facilityKinds: Set<FacilityKind> = FacilityKind.WALK,
    private val retryDelaysMs: LongArray = RETRY_DELAYS_MS,
    private val tiles: SpotTiles? = null,
) {
    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val _spots = MutableStateFlow<List<Poi>>(emptyList())
    val spots: StateFlow<List<Poi>> = _spots.asStateFlow()

    private val _facilities = MutableStateFlow<List<Facility>>(emptyList())
    val facilities: StateFlow<List<Facility>> = _facilities.asStateFlow()

    private val _signals = MutableStateFlow<List<LatLon>>(emptyList())

    /** The traffic signals around the answer shown; always empty unless the repository was made with `signals`. */
    val trafficSignals: StateFlow<List<LatLon>> = _signals.asStateFlow()

    private val _readings = MutableStateFlow<Map<String, NameReading>>(emptyMap())

    /**
     * What speech reads the names around the answer shown as ([NearbyResult.readings], PLACE-READINGS
     * P-5・P-6): the spots' own readings, and the towns' from the tiles. Give it to the speaker.
     */
    val readings: StateFlow<Map<String, NameReading>> = _readings.asStateFlow()

    /** Where the spots shown came from; null before the first search. */
    @Volatile
    var source: SpotSource? = null
        private set

    /** How many times the spots shown have been replaced; a change across [onLocation] means it searched. */
    @Volatile
    var updates: Int = 0
        private set

    /** Where Overpass was last asked about, whether it answered or not; null before the first time. */
    @Volatile
    var searchedAt: LatLon? = null
        private set

    private val fetchLock = Mutex()

    /** The centre of the answer shown, while it is good: from Overpass, or kept and fresh. */
    private var shownAt: LatLon? = null
    private var lastShops: Set<SpotKind> = emptySet()

    /** The kept answer shown, if one is; not read and shown again at every location. */
    private var shownKept: SpotCache.Entry? = null
    private var failures = 0
    private var retryAt = 0L

    /**
     * Updates the location, re-querying spots only after moving [REFETCH_DISTANCE_M] from the
     * answer shown or when the channel now wants other shops. [forceRefresh] asks Overpass even
     * when the answer shown, or a kept one, would do, and even while waiting after a failure.
     * True when the spots shown were replaced by this call, not by another one at the same time.
     */
    suspend fun onLocation(location: Location, forceRefresh: Boolean = false): Boolean {
        _location.value = location
        val center = searchCenter(location)
        return search(center.lat, center.lon, forceRefresh)
    }

    /**
     * Updates where the user is without searching, for what is worked out before the search ends: the spots around
     * are then measured from here, and the ones left from far away fall outside the radius.
     */
    fun moveTo(location: Location) {
        _location.value = location
    }

    /** Searches again where the user is, if the channel's shops changed (a switch of channel). */
    suspend fun onShopsChanged() {
        _location.value?.let { onLocation(it) }
    }

    internal suspend fun search(lat: Double, lon: Double, forceRefresh: Boolean = false): Boolean = fetchLock.withLock {
        val before = updates
        searchAt(lat, lon, forceRefresh)
        updates != before
    }

    private suspend fun searchAt(lat: Double, lon: Double, forceRefresh: Boolean) {
        val here = LatLon(lat, lon)
        val shops = shops()
        val shown = shownAt
        val cache = cache?.takeIf { useCache() }
        if (!forceRefresh && shown != null && shops == lastShops && RouteGeometry.distanceM(shown, here) <= REFETCH_DISTANCE_M) return
        tiles?.nearby(lat, lon, shops, signals, facilityKinds, cache?.tiles, freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS), forceRefresh)?.let { found ->
            show(found.result, if (found.asked) SpotSource.TILES else SpotSource.KEPT_TILES)
            shownKept = null
            shownAt = here
            lastShops = shops
            return
        }
        if (!forceRefresh) {
            cache?.find(lat, lon, shops, REFETCH_DISTANCE_M, freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS), signals, facilityKinds)?.let { kept ->
                if (show(kept, SpotSource.CACHE)) {
                    shownAt = kept.center
                    lastShops = shops
                    return
                }
            }
            if (now() < retryAt) {
                cache?.let { showFallback(it, lat, lon, shops) }
                return
            }
        }
        val stale = cache?.find(lat, lon, shops, REFETCH_DISTANCE_M, SpotCache.MAX_AGE_MS, signals, facilityKinds)?.takeIf { show(it, SpotSource.STALE) }
        searchedAt = here
        try {
            val body = overpass.fetch(lat, lon, shops = shops, signals = signals, facilities = facilityKinds)
            show(overpass.parse(body), SpotSource.NETWORK)
            shownKept = null
            cache?.put(lat, lon, shops, body, replaceWithinM = REPLACE_DISTANCE_M, signals = signals, facilities = facilityKinds)
            shownAt = here
            lastShops = shops
            failures = 0
            retryAt = 0L
        } catch (e: IOException) {
            retryAt = now() + retryDelaysMs[minOf(failures, retryDelaysMs.lastIndex)]
            failures++
            // The answer shown is no longer good here; search again once the wait is over.
            shownAt = null
            if (stale == null) cache?.let { showFallback(it, lat, lon, shops) }
            throw e
        }
    }

    /**
     * Searches ahead of time along each of [ways], in order (REQ-FREQUENT-WAYS F-6, F-8), keeping
     * the answers without showing them: one search every [spacingM], skipping where a kept answer
     * is fresh, at most [maxSearches] in all, [pauseMs] apart. Stops at the first failure: the
     * servers are busy. Does nothing without a cache. Returns how many searches it made.
     * With [tiles], fetches the tiles along the ways instead, at most [maxTiles], without a pause;
     * searches Overpass as above only if a tile can't be had.
     */
    suspend fun prefetch(
        ways: List<List<LatLon>>,
        spacingM: Double = PREFETCH_SPACING_M,
        maxSearches: Int = PREFETCH_MAX_SEARCHES,
        pauseMs: Long = PREFETCH_PAUSE_MS,
        maxTiles: Int = PREFETCH_MAX_TILES,
    ): Int {
        val cache = cache?.takeIf { useCache() } ?: return 0
        val shops = shops()
        val fresh = freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS)
        val centers = ways.flatMap { FrequentWayFinder.resample(it, spacingM) }
        val tiled = tiles?.prefetch(centers, shops, cache.tiles, fresh, maxTiles)
        if (tiled != null && !tiled.second) return tiled.first
        var searches = 0
        for (center in centers) {
            if (searches >= maxSearches) break
            // The point before is [spacingM] away: only an answer nearer than half of that is this point's.
            if (cache.find(center.lat, center.lon, shops, spacingM / 2, fresh, signals, facilityKinds) != null) continue
            if (searches > 0) delay(pauseMs)
            searches++
            val body = try {
                overpass.fetch(center.lat, center.lon, shops = shops, signals = signals, facilities = facilityKinds)
            } catch (e: IOException) {
                break
            }
            fetchLock.withLock {
                cache.put(center.lat, center.lon, shops, body, replaceWithinM = REPLACE_DISTANCE_M, signals = signals, facilities = facilityKinds)
            }
        }
        return searches
    }

    /**
     * The local events from the operator's tiles around [at], by default the search centre of the
     * last location (REQ-LOCAL-EVENTS F-23, API-SPOT-TILES AP-9〜AP-11): kept and asked about again
     * as the spot tiles are, following [useCache] and [freshMs]. Empty without [tiles] or a
     * location, and when the tiles can't be had. Call it only when the channel talks of local
     * events (`talk.events.localEvent`, and chat or preview); pick from it with [LocalEvents.nearby].
     */
    suspend fun localEvents(at: LatLon? = null): List<LocalEvent> {
        val tiles = tiles ?: return emptyList()
        val center = at ?: _location.value?.let(searchCenter) ?: return emptyList()
        return tiles.events(center.lat, center.lon, cache?.takeIf { useCache() }?.tiles, freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS))
    }

    /**
     * The 参考の文章 from the operator's tiles around [at], by default the search centre of the last
     * location (API-SPOT-TILES AP-14〜AP-16): the spots' texts by id and the towns, rivers and roads.
     * [SpotReferences.NONE] without tiles or when they can't be had. Ask only when the channel
     * uses them (`guide.refs`, REQ-SPOT-REFERENCES F-19).
     */
    suspend fun references(at: LatLon? = null): SpotReferences {
        val tiles = tiles ?: return SpotReferences.NONE
        val center = at ?: _location.value?.let(searchCenter) ?: return SpotReferences.NONE
        return tiles.references(center.lat, center.lon, cache?.takeIf { useCache() }?.tiles, freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS))
    }

    /** Shows the nearest kept answer that still covers the point, if any. */
    /**
     * The places for a [request] around [from], the user's position (REQ-REQUESTS F-5): from the operator's tiles,
     * fetched for it (the errand layer only when the request's kind needs it, API-SPOT-TILES AP-17) and kept as the
     * other tiles are; from Overpass, asked for the request's kind and conditions only, when a tile can't be had or
     * there are no [tiles] (AP-18). Doesn't change the spots shown, nor wait after the spots' failed searches.
     */
    suspend fun placesFor(request: Request, from: LatLon): RequestPlaces {
        val kinds = RequestSearch.facilityKinds(request.kind)
        val found = tiles?.forRequest(
            from.lat, from.lon, request.rangeM.toDouble(), request.kind.needsErrandLayer, kinds.isNotEmpty(),
            cache?.takeIf { useCache() }?.tiles, freshMs().coerceIn(0L, SpotCache.MAX_AGE_MS),
        )
        if (found != null) {
            if (errandWikidata.size > ERRAND_WIKIDATA_MAX) errandWikidata.clear()
            found.errands.forEach { e -> e.wikidata?.let { errandWikidata[e.id] = it } }
            return RequestPlaces(RequestSearch.fromTiles(found, request, from), if (found.asked) SpotSource.TILES else SpotSource.KEPT_TILES)
        }
        return try {
            val body = overpass.post(RequestSearch.query(request, from.lat, from.lon))
            RequestPlaces(RequestSearch.fromOverpass(body, request, from), SpotSource.NETWORK)
        } catch (e: IOException) {
            RequestPlaces(emptyList(), null, failed = true)
        } catch (e: org.json.JSONException) {
            RequestPlaces(emptyList(), null, failed = true)
        }
    }

    /** The Wikidata values the errand layer gave a place found for a request (REQ-WIKIDATA F-31), by its id. */
    private val errandWikidata = java.util.concurrent.ConcurrentHashMap<String, SpotWikidata>()

    /** What the tiles' errand layer said of [id]'s Wikidata item, for the place the user heads for (REQ-REQUESTS F-28). */
    fun wikidataOf(id: String): SpotWikidata? = errandWikidata[id]

    private fun showFallback(cache: SpotCache, lat: Double, lon: Double, shops: Set<SpotKind>) {
        cache.find(lat, lon, shops, FALLBACK_DISTANCE_M, SpotCache.MAX_AGE_MS, signals, facilityKinds)?.let { show(it, SpotSource.FALLBACK) }
    }

    /** False when the kept answer can't be read; the cache then just didn't have it. */
    private fun show(kept: SpotCache.Entry, from: SpotSource): Boolean {
        shownKept?.let { if (it.fetchedAt == kept.fetchedAt && it.center == kept.center) return true }
        val found = try {
            kept.body()?.let(overpass::parse)
        } catch (e: org.json.JSONException) {
            null
        } ?: return false
        show(found, from)
        shownKept = kept
        return true
    }

    private fun show(found: NearbyResult, from: SpotSource) {
        _spots.value = found.spots
        _facilities.value = found.facilities
        _signals.value = found.signals
        _readings.value = found.readings()
        source = from
        updates++
    }

    companion object {
        /** Past this many places, the errand layer's Wikidata values kept are dropped and gathered again. */
        private const val ERRAND_WIKIDATA_MAX = 500

        /** Spots are searched 1km around; a search every 500m keeps 500m ahead covered (REQ-NEARBY-TALK F-3). */
        private const val REFETCH_DISTANCE_M = 500.0

        /** A new answer replaces the kept ones whose searches overlap it most. */
        private const val REPLACE_DISTANCE_M = 150.0

        /** A kept answer searched [OverpassClient.SPOT_RADIUS_M] around its centre; past that it has nothing for here. */
        private const val FALLBACK_DISTANCE_M = OverpassClient.SPOT_RADIUS_M.toDouble()

        /** Searches ahead of time along a way: a kept answer is used up to [REFETCH_DISTANCE_M] from its centre, so 500m apart leaves no gap. */
        const val PREFETCH_SPACING_M = 500.0
        const val PREFETCH_MAX_SEARCHES = 20
        const val PREFETCH_PAUSE_MS = 10_000L

        /** A tile is about 4km across: 40 (both layers) cover some 80km of ways. */
        const val PREFETCH_MAX_TILES = 40

        /** How long to wait before asking Overpass again, after one failed search, two, and more. */
        internal val RETRY_DELAYS_MS = longArrayOf(30_000, 60_000, 120_000, 300_000)
    }
}
