package io.github.duwenji.yorisoi.kit.walk.companion

import org.json.JSONArray
import org.json.JSONObject

data class PlannedStop(
    val poiId: String,
    val name: String,
    val category: String,
    val lat: Double,
    val lon: Double,
)

/**
 * How the user goes about this walk, chosen in the plan (platform RIDING R-11〜R-15): on foot, by bicycle, or on foot
 * with trains and buses between. [json] is the value kept with the walk.
 */
enum class Transport(val json: String) {
    WALK("walk"),
    BICYCLE("bicycle"),
    TRANSIT("transit"),
    ;

    companion object {
        fun of(json: String?): Transport = entries.firstOrNull { it.json == json } ?: WALK
    }
}

data class WalkPlan(
    val themeCategory: String? = null,
    val durationMinutes: Int? = null,
    val distanceKm: Int? = null,
    val note: String? = null,
    val stops: List<PlannedStop> = emptyList(),
    val transport: Transport = Transport.WALK,
) {
    fun promptSummary(): String? = buildList {
        themeCategory?.takeIf { it.isNotBlank() }?.let { add("テーマ: $it") }
        durationMinutes?.let { add("時間: ${it}分") }
        distanceKm?.let { add("距離: ${it}km") }
    }.takeIf { it.isNotEmpty() }?.joinToString("・")

    /** What the next walk begins with: how it is gone about and the wishes, not this walk's own stops and memo. */
    fun forNext(): WalkPlan = copy(note = null, stops = emptyList())

    fun toggleStop(stop: PlannedStop): WalkPlan =
        if (stops.any { it.poiId == stop.poiId }) {
            copy(stops = stops.filterNot { it.poiId == stop.poiId })
        } else {
            copy(stops = stops + stop)
        }
}

object WalkPlanJson {
    fun toJson(plan: WalkPlan): JSONObject = JSONObject()
        .put("themeCategory", plan.themeCategory ?: JSONObject.NULL)
        .put("durationMinutes", plan.durationMinutes ?: JSONObject.NULL)
        .put("distanceKm", plan.distanceKm ?: JSONObject.NULL)
        .put("note", plan.note ?: JSONObject.NULL)
        .put("transport", plan.transport.json)
        .put("stops", JSONArray().apply {
            plan.stops.forEach { stop ->
                put(
                    JSONObject()
                        .put("poiId", stop.poiId)
                        .put("name", stop.name)
                        .put("category", stop.category)
                        .put("lat", stop.lat)
                        .put("lon", stop.lon)
                )
            }
        })

    fun fromJson(json: JSONObject): WalkPlan = WalkPlan(
        themeCategory = json.optionalString("themeCategory"),
        durationMinutes = json.optionalInt("durationMinutes"),
        distanceKm = json.optionalInt("distanceKm"),
        note = json.optionalString("note"),
        // Walks kept before the choice were on foot.
        transport = Transport.of(json.optionalString("transport")),
        stops = json.getJSONArray("stops").let { stops ->
            (0 until stops.length()).map { index ->
                val stop = stops.getJSONObject(index)
                PlannedStop(
                    poiId = stop.getString("poiId"),
                    name = stop.getString("name"),
                    category = stop.getString("category"),
                    lat = stop.getDouble("lat"),
                    lon = stop.getDouble("lon"),
                )
            }
        },
    )

    private fun JSONObject.optionalString(name: String): String? =
        if (!has(name) || isNull(name)) null else getString(name)

    private fun JSONObject.optionalInt(name: String): Int? =
        if (!has(name) || isNull(name)) null else getInt(name)
}
