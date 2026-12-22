package io.github.duwenji.yorisoi.kit.geo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A way to a spot. [points] run from the user to the spot; [onPaths] is false for the
 * straight line drawn when no route could be found.
 */
data class WalkRoute(val points: List<LatLon>, val distanceM: Double, val onPaths: Boolean) {
    companion object {
        fun straight(from: LatLon, to: LatLon) =
            WalkRoute(listOf(from, to), RouteGeometry.distanceM(from, to), onPaths = false)
    }
}

/**
 * Walking and cycling routes from the FOSSGIS OSRM servers (OpenStreetMap data, no API key; a
 * public service for light use, so callers should ask only when the target or the user's track
 * changes, as RouteKeeper does).
 */
class RouteClient(
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build(),
    private val userAgent: String = "SanpoGuide/0.1 (Android)",
) {
    suspend fun walk(from: LatLon, to: LatLon): WalkRoute = route(FOOT, from, to)

    suspend fun bike(from: LatLon, to: LatLon): WalkRoute = route(BIKE, from, to)

    private suspend fun route(endpoint: String, from: LatLon, to: LatLon): WalkRoute = withContext(Dispatchers.IO) {
        // OSRM takes lon,lat; the "driving" segment is fixed by the API, the profile is in the host path.
        val url = String.format(
            Locale.ROOT, "%s/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson",
            endpoint, from.lon, from.lat, to.lon, to.lat,
        )
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        http.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IOException("Routing error: HTTP ${res.code}")
            parse(res.body!!.string())
        }
    }

    internal fun parse(body: String): WalkRoute {
        val json = JSONObject(body)
        if (json.optString("code") != "Ok") throw IOException("Routing error: ${json.optString("code")}")
        val route = json.getJSONArray("routes").getJSONObject(0)
        val coords = route.getJSONObject("geometry").getJSONArray("coordinates")
        val points = (0 until coords.length()).map { i ->
            coords.getJSONArray(i).let { LatLon(lat = it.getDouble(1), lon = it.getDouble(0)) }
        }
        if (points.size < 2) throw IOException("Routing error: empty route")
        return WalkRoute(points, route.optDouble("distance", 0.0), onPaths = true)
    }

    private companion object {
        const val FOOT = "https://routing.openstreetmap.de/routed-foot/route/v1/driving"
        const val BIKE = "https://routing.openstreetmap.de/routed-bike/route/v1/driving"
    }
}

/** Plane approximations; good to a few meters over walking distances. */
object RouteGeometry {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceM(a: LatLon, b: LatLon): Double {
        val (x, y) = project(b, a.lat)
        val (x0, y0) = project(a, a.lat)
        return hypot(x - x0, y - y0)
    }

    /** The direction from [a] to [b], in degrees clockwise from north (0 until 360). */
    fun bearingDeg(a: LatLon, b: LatLon): Double {
        val (x, y) = project(b, a.lat)
        val (x0, y0) = project(a, a.lat)
        return (Math.toDegrees(atan2(x - x0, y - y0)) + 360.0) % 360.0
    }

    /** The point [distanceM] from [from] towards [bearingDeg] (degrees clockwise from north). */
    fun destination(from: LatLon, bearingDeg: Double, distanceM: Double): LatLon {
        val rad = Math.toRadians(bearingDeg)
        val dLat = distanceM * cos(rad) / EARTH_RADIUS_M
        val dLon = distanceM * sin(rad) / (EARTH_RADIUS_M * cos(Math.toRadians(from.lat)))
        return LatLon(from.lat + Math.toDegrees(dLat), from.lon + Math.toDegrees(dLon))
    }

    /** How far [p] is from the nearest point of the line through [points]. */
    fun distanceToLineM(p: LatLon, points: List<LatLon>): Double {
        if (points.isEmpty()) return Double.MAX_VALUE
        val (px, py) = project(p, p.lat)
        if (points.size == 1) return distanceM(p, points[0])
        return points.zipWithNext().minOf { (a, b) ->
            val (ax, ay) = project(a, p.lat)
            val (bx, by) = project(b, p.lat)
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
            hypot(px - (ax + t * dx), py - (ay + t * dy))
        }
    }

    /**
     * How far is left from [p] to the end of the line through [points], along it: from the nearest point of the line
     * onwards, plus the way from [p] onto the line.
     */
    fun remainingM(p: LatLon, points: List<LatLon>): Double {
        if (points.isEmpty()) return 0.0
        if (points.size == 1) return distanceM(p, points[0])
        val (px, py) = project(p, p.lat)
        var best = Double.MAX_VALUE
        var bestIndex = 0
        var bestT = 0.0
        points.zipWithNext().forEachIndexed { i, (a, b) ->
            val (ax, ay) = project(a, p.lat)
            val (bx, by) = project(b, p.lat)
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
            val d = hypot(px - (ax + t * dx), py - (ay + t * dy))
            if (d < best) {
                best = d
                bestIndex = i
                bestT = t
            }
        }
        val segment = distanceM(points[bestIndex], points[bestIndex + 1])
        val rest = (bestIndex + 1 until points.lastIndex).sumOf { distanceM(points[it], points[it + 1]) }
        return best + segment * (1 - bestT) + rest
    }

    /** At most [maxPoints] (≥ 2) evenly spread points of [points], keeping the first and the last. */
    fun thin(points: List<LatLon>, maxPoints: Int): List<LatLon> {
        if (points.size <= maxPoints) return points.toList()
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        return List(maxPoints) { i -> points[(i * step).roundToInt().coerceAtMost(points.lastIndex)] }
    }

    private fun project(p: LatLon, refLat: Double): Pair<Double, Double> {
        val x = Math.toRadians(p.lon) * cos(Math.toRadians(refLat)) * EARTH_RADIUS_M
        val y = Math.toRadians(p.lat) * EARTH_RADIUS_M
        return x to y
    }
}
