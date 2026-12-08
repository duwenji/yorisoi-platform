package io.github.duwenji.yorisoi.kit.walk.diagnostics

import io.github.duwenji.yorisoi.kit.walk.history.WalkJson
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The file the developer exports from the history screen: every saved walk in the history's own
 * format, each with its developer's record (platform kit-companion's SessionRecorder) when the walk was recorded in developer mode.
 * The field names are what analysis scripts read; [VERSION] goes up when one changes meaning. The format and the
 * file are named after the app (its ECOSYSTEM `AppIds`, e.g. `sanpoguide-walk-export`).
 *
 * Times stay epoch milliseconds for the scripts, and each one has a readable copy right after it in
 * the phone's time zone: `exportedTime`, a walk's `startedAtTime` and `endedAtTime`, `atTime` of its
 * visits and local events, `fromTime` of its channels, an event's `time`, and `…Time` for the other
 * times an event carries ([EVENT_TIME_KEYS]).
 */
object WalkExport {
    /** The format's name for the app [appId]. */
    fun format(appId: String) = "$appId-walk-export"

    const val VERSION = 1

    /** Event fields that hold epoch milliseconds, besides `t`. */
    val EVENT_TIME_KEYS = setOf("dawn", "sunrise", "sunset", "dusk", "sunsetAt")

    private val READABLE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS xxx")

    /** E.g. `2026-11-29 10:07:01.444 +09:00`. */
    fun readable(ms: Long, zone: ZoneId): String = READABLE.format(Instant.ofEpochMilli(ms).atZone(zone))

    fun toJson(
        appId: String, walks: List<WalkRecord>, diagnostics: (Long) -> JSONArray, appVersion: String, exportedAt: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): JSONObject =
        JSONObject()
            .put("format", format(appId))
            .put("formatVersion", VERSION)
            .put("app", appVersion)
            .put("exportedAt", exportedAt)
            .put("exportedTime", readable(exportedAt, zone))
            .put("walks", JSONArray().apply {
                walks.forEach { w ->
                    val walk = withTimes(WalkJson.toJson(w), zone, setOf("startedAt", "endedAt"))
                    eachIn(walk, "visits") { withTimes(it, zone, setOf("at")) }
                    eachIn(walk, "localEvents") { withTimes(it, zone, setOf("at")) }
                    eachIn(walk, "stations") { withTimes(it, zone, setOf("from")) }
                    put(walk.put("diagnostics", events(diagnostics(w.id), zone)))
                }
            })

    /** The record's events, `time` right after `t`. */
    private fun events(events: JSONArray, zone: ZoneId) = JSONArray().apply {
        for (i in 0 until events.length()) {
            events.optJSONObject(i)?.let { put(withTimes(it, zone, EVENT_TIME_KEYS + "t")) }
        }
    }

    private fun eachIn(o: JSONObject, key: String, change: (JSONObject) -> JSONObject) {
        val list = o.optJSONArray(key) ?: return
        o.put(key, JSONArray().apply { for (i in 0 until list.length()) list.optJSONObject(i)?.let { put(change(it)) } })
    }

    /** [o] with a readable copy right after each of [keys] that holds a number (`t` → `time`, `x` → `xTime`). */
    private fun withTimes(o: JSONObject, zone: ZoneId, keys: Set<String>) = JSONObject().apply {
        o.keys().forEach { key ->
            val v = o.get(key)
            put(key, v)
            if (key in keys && v is Number) put(if (key == "t") "time" else "${key}Time", readable(v.toLong(), zone))
        }
    }

    /** A file name that sorts by date, e.g. `sanpoguide-walks-20261018-1530.json`. */
    fun fileName(appId: String, stamp: String) = "$appId-walks-$stamp.json"
}
