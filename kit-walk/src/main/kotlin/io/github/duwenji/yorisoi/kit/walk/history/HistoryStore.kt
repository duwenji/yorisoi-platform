package io.github.duwenji.yorisoi.kit.walk.history

import io.github.duwenji.yorisoi.kit.geo.LatLon
import android.content.Context
import android.location.Location
import android.util.AtomicFile
import android.util.Log
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlan
import io.github.duwenji.yorisoi.kit.walk.companion.WalkPlanJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.kit.geo.SpotLine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One stop at a spot during a walk, with what the companion said there. */
data class SpotVisit(
    val poiId: String,
    val name: String,
    val category: String,
    val at: Long,
    val remark: String?,
    val lat: Double,
    val lon: Double,
    /** The channel in use when the companion spoke here (`Station.key`). */
    val station: String,
) {
    /**
     * Whether this visit was to [poi]. OpenStreetMap often maps a place twice (as a point and
     * as an area), and which one a search returns depends on where it was run from, so the
     * id alone isn't stable: the same name close by counts as the same place.
     */
    fun matches(poi: Poi): Boolean {
        if (poiId == poi.id) return true
        if (name != poi.name) return false
        // A large park's center can be far from the point an earlier visit recorded for it.
        poi.shape?.let { return it.distanceM(lat, lon) <= SAME_PLACE_RADIUS_M }
        val d = FloatArray(1)
        Location.distanceBetween(lat, lon, poi.lat, poi.lon, d)
        return d[0] <= SAME_PLACE_RADIUS_M
    }

    /**
     * Whether the spot was told of then, rather than said with its name alone for want of anything to tell (platform
     * TALK-QUALITY P-4): that may come later, as when the 参考の文章 couldn't be had.
     */
    val told: Boolean get() = AppLanguage.entries.none { remark == SpotLine.plain(name, category, it) }

    private companion object {
        const val SAME_PLACE_RADIUS_M = 200f
    }
}

/** Route points [from] to [to] (indices into [WalkRecord.route]) gone by vehicle (platform RIDING R-9). */
data class RouteSpan(val from: Int, val to: Int)

/**
 * A walk's [route] for the map: [walked], cut at the parts gone by vehicle, each part keeping its
 * ends; and [rode], those parts, drawn dashed (platform RIDING R-9).
 */
data class WalkTrack(val route: List<LatLon>, val walked: List<List<LatLon>>, val rode: List<List<LatLon>>) {
    companion object {
        val NONE = WalkTrack(emptyList(), emptyList(), emptyList())

        fun of(route: List<LatLon>, rides: List<RouteSpan>): WalkTrack {
            if (rides.isEmpty()) return WalkTrack(route, listOf(route), emptyList())
            val sorted = rides.sortedBy { it.from }
            val walked = mutableListOf<List<LatLon>>()
            var from = 0
            sorted.forEach { ride ->
                if (ride.from > from) walked += route.subList(from, ride.from + 1)
                from = maxOf(from, ride.to)
            }
            if (from < route.lastIndex) walked += route.subList(from, route.size)
            val rode = sorted.filter { it.to <= route.lastIndex && it.to > it.from }.map { route.subList(it.from, it.to + 1) }
            return WalkTrack(route, walked.filter { it.size >= 2 }, rode)
        }
    }
}

/**
 * A local event talked of on a walk (platform REQ-LOCAL-EVENTS F-32), with where it came from:
 * the municipality, the dataset's page and its licence. [how] is `chat` or `preview`.
 */
data class WalkLocalEvent(
    val id: String,
    val name: String,
    val publisher: String,
    val dataset: String,
    val license: String,
    val how: String,
    val at: Long,
)

/** A frequent way gone along on a walk, and how many times that made (platform REQ-FREQUENT-WAYS F-12); [new] when the walk made it one. */
data class WalkWay(val id: String, val name: String, val passes: Int, val new: Boolean)

data class WalkRecord(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long,
    val distanceM: Double,
    val route: List<LatLon>,
    val visits: List<SpotVisit>,
    /** The channels used, in order. */
    val stations: List<StationSegment>,
    val plan: WalkPlan = WalkPlan(),
    /** The frequent ways gone along (platform REQ-FREQUENT-WAYS F-12). */
    val ways: List<WalkWay> = emptyList(),
    /** The local events talked of (platform REQ-LOCAL-EVENTS F-32). */
    val localEvents: List<WalkLocalEvent> = emptyList(),
    /** The parts of [route] gone by vehicle, and how far: not in [distanceM] (platform RIDING R-5・R-9). */
    val rides: List<RouteSpan> = emptyList(),
    val ridingDistanceM: Double = 0.0,
) {
    val durationMs: Long get() = endedAt - startedAt
}

/** From [fromMs] on, the walk was on [station] (`Station.key`, e.g. `builtin:history@1`). */
data class StationSegment(val station: String, val fromMs: Long)

/**
 * The user's walking history, kept only on this device (app-private storage, no backup).
 * Walks are listed newest first.
 */
class HistoryStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "walk_history.json"))
    private val lock = Mutex()

    private val _walks = MutableStateFlow<List<WalkRecord>>(emptyList())
    val walks: StateFlow<List<WalkRecord>> = _walks.asStateFlow()

    suspend fun load() = lock.withLock {
        _walks.value = withContext(Dispatchers.IO) { read() }
    }

    /** Inserts or replaces a walk (walks in progress are saved repeatedly as they grow). */
    suspend fun save(walk: WalkRecord) = lock.withLock {
        val updated = (listOf(walk) + _walks.value.filter { it.id != walk.id })
            .sortedByDescending { it.startedAt }
            .take(MAX_WALKS)
        _walks.value = updated
        withContext(Dispatchers.IO) { write(updated) }
    }

    suspend fun clear() = lock.withLock {
        _walks.value = emptyList()
        withContext(Dispatchers.IO) { file.delete() }
    }

    /** Past visits to a spot (at most one per walk), newest first, optionally excluding the current walk. */
    fun visitsTo(poi: Poi, excludingWalk: Long? = null): List<SpotVisit> =
        _walks.value.asSequence()
            .filter { it.id != excludingWalk }
            .mapNotNull { walk -> walk.visits.firstOrNull { it.matches(poi) } }
            .sortedByDescending { it.at }
            .toList()

    private fun read(): List<WalkRecord> = try {
        if (!file.baseFile.exists()) {
            emptyList()
        } else {
            val array = JSONArray(String(file.readFully(), Charsets.UTF_8))
            (0 until array.length()).map { WalkJson.fromJson(array.getJSONObject(it)) }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read walk history; starting fresh", e)
        emptyList()
    }

    private fun write(walks: List<WalkRecord>) {
        val json = JSONArray().apply { walks.forEach { put(WalkJson.toJson(it)) } }.toString()
        val out = file.startWrite()
        try {
            out.write(json.toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            Log.w(TAG, "Could not save walk history", e)
        }
    }

    private companion object {
        const val TAG = "HistoryStore"
        const val MAX_WALKS = 500
    }
}

/** The history file's format, one walk at a time. Its field names are a promise: renaming one loses every saved walk. */
object WalkJson {
    fun toJson(w: WalkRecord): JSONObject = JSONObject()
        .put("id", w.id)
        .put("startedAt", w.startedAt)
        .put("endedAt", w.endedAt)
        .put("distanceM", w.distanceM)
        .put("route", JSONArray().apply { w.route.forEach { put(JSONArray().put(it.lat).put(it.lon)) } })
        .put("visits", JSONArray().apply {
            w.visits.forEach { v ->
                put(
                    JSONObject()
                        .put("poiId", v.poiId).put("name", v.name).put("category", v.category)
                        .put("at", v.at).put("remark", v.remark)
                        .put("lat", v.lat).put("lon", v.lon)
                        .put("station", v.station)
                )
            }
        })
        .put("stations", JSONArray().apply {
            w.stations.forEach { put(JSONObject().put("station", it.station).put("from", it.fromMs)) }
        })
        .put("plan", WalkPlanJson.toJson(w.plan))
        .put("ways", JSONArray().apply {
            w.ways.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("passes", it.passes).put("new", it.new)) }
        })
        .put("localEvents", JSONArray().apply {
            w.localEvents.forEach {
                put(
                    JSONObject().put("id", it.id).put("name", it.name).put("publisher", it.publisher)
                        .put("dataset", it.dataset).put("license", it.license).put("how", it.how).put("at", it.at),
                )
            }
        })
        .put("rides", JSONArray().apply { w.rides.forEach { put(JSONArray().put(it.from).put(it.to)) } })
        .put("ridingDistanceM", w.ridingDistanceM)

    fun fromJson(o: JSONObject): WalkRecord {
        val route = o.getJSONArray("route")
        val visits = o.getJSONArray("visits")
        val stations = o.getJSONArray("stations")
        return WalkRecord(
            id = o.getLong("id"),
            startedAt = o.getLong("startedAt"),
            endedAt = o.getLong("endedAt"),
            distanceM = o.getDouble("distanceM"),
            route = (0 until route.length()).map {
                val p = route.getJSONArray(it)
                LatLon(p.getDouble(0), p.getDouble(1))
            },
            visits = (0 until visits.length()).map {
                val v = visits.getJSONObject(it)
                SpotVisit(
                    poiId = v.getString("poiId"),
                    name = v.getString("name"),
                    category = v.getString("category"),
                    at = v.getLong("at"),
                    remark = if (v.isNull("remark")) null else v.getString("remark"),
                    lat = v.getDouble("lat"),
                    lon = v.getDouble("lon"),
                    station = v.getString("station"),
                )
            },
            stations = (0 until stations.length()).map {
                val seg = stations.getJSONObject(it)
                StationSegment(seg.getString("station"), seg.getLong("from"))
            },
            plan = if (o.has("plan")) {
                WalkPlanJson.fromJson(o.getJSONObject("plan"))
            } else {
                WalkPlan()
            },
            ways = o.optJSONArray("ways")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { WalkWay(it.getString("id"), it.getString("name"), it.getInt("passes"), it.getBoolean("new")) } }
            }.orEmpty(),
            localEvents = o.optJSONArray("localEvents")?.let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let {
                        WalkLocalEvent(
                            it.getString("id"), it.getString("name"), it.getString("publisher"), it.getString("dataset"),
                            it.getString("license"), it.getString("how"), it.getLong("at"),
                        )
                    }
                }
            }.orEmpty(),
            rides = o.optJSONArray("rides")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONArray(i).let { RouteSpan(it.getInt(0), it.getInt(1)) } }
            }.orEmpty(),
            ridingDistanceM = o.optDouble("ridingDistanceM", 0.0),
        )
    }
}
