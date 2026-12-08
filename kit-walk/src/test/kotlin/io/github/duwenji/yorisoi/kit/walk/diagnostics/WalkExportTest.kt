package io.github.duwenji.yorisoi.kit.walk.diagnostics

import io.github.duwenji.yorisoi.kit.companion.SessionRecorder
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.walk.history.SpotVisit
import io.github.duwenji.yorisoi.kit.walk.history.StationSegment
import io.github.duwenji.yorisoi.kit.walk.history.WalkJson
import io.github.duwenji.yorisoi.kit.walk.history.WalkRecord
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId

/** The export of the history with the developer's record of each walk (the record itself is platform kit-companion's). */
class WalkExportTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val diagnostics by lazy { SessionRecorder(File(tmp.root, "diagnostics"), startType = "walk_start", endType = "walk_end") }

    private fun types(events: JSONArray) = (0 until events.length()).map { events.getJSONObject(it).getString("type") }

    @Test
    fun `the export holds each walk in the history's format, with its record`() {
        val walk = WalkRecord(9L, 9L, 70_000L, 120.0, listOf(LatLon(35.0, 139.0)), emptyList(), emptyList())
        diagnostics.start(9L, emptyList())
        diagnostics.finish(9L)

        val json = JSONObject(WalkExport.toJson("sanpoguide", listOf(walk), diagnostics::read, "1.0.0", 100L).toString())

        assertEquals("sanpoguide-walk-export", json.getString("format"))
        assertEquals(WalkExport.VERSION, json.getInt("formatVersion"))
        val exported = json.getJSONArray("walks").getJSONObject(0)
        assertEquals(walk, WalkJson.fromJson(exported))
        assertEquals(listOf("walk_start", "walk_end"), types(exported.getJSONArray("diagnostics")))
    }

    @Test
    fun `each time has a readable copy beside it in the phone's zone`() {
        val ms = 1795914421444L // 2026-11-29 10:07:01.444 in Tokyo
        val visit = SpotVisit("n1", "大巧寺", "temple", ms + 60_000, null, 35.0, 139.0, "builtin:history@1")
        val walk = WalkRecord(ms, ms, ms + 120_000, 120.0, listOf(LatLon(35.0, 139.0)), listOf(visit), listOf(StationSegment("builtin:history@1", ms)))
        val events = JSONArray().put(JSONObject().put("t", ms).put("type", "weather").put("sunsetAt", ms + 60_000).put("km", 0))

        val json = JSONObject(WalkExport.toJson("sanpoguide", listOf(walk), { events }, "1.0.0", ms, ZoneId.of("Asia/Tokyo")).toString())

        assertEquals("2026-11-29 10:07:01.444 +09:00", json.getString("exportedTime"))
        val exported = json.getJSONArray("walks").getJSONObject(0)
        assertEquals(walk, WalkJson.fromJson(exported))
        assertEquals("2026-11-29 10:07:01.444 +09:00", exported.getString("startedAtTime"))
        assertEquals("2026-11-29 10:09:01.444 +09:00", exported.getString("endedAtTime"))
        assertEquals("2026-11-29 10:08:01.444 +09:00", exported.getJSONArray("visits").getJSONObject(0).getString("atTime"))
        assertEquals("2026-11-29 10:07:01.444 +09:00", exported.getJSONArray("stations").getJSONObject(0).getString("fromTime"))
        val e = exported.getJSONArray("diagnostics").getJSONObject(0)
        assertEquals(ms, e.getLong("t"))
        assertEquals("2026-11-29 10:07:01.444 +09:00", e.getString("time"))
        assertEquals("2026-11-29 10:08:01.444 +09:00", e.getString("sunsetAtTime"))
        assertEquals(false, e.has("kmTime"))
    }
}
