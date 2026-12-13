package io.github.duwenji.yorisoi.core.format

import io.github.duwenji.yorisoi.core.format.material.About
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.format.material.Resource
import io.github.duwenji.yorisoi.core.format.material.ResourceLocation
import io.github.duwenji.yorisoi.core.format.material.Resources
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-CHANNEL-CONTROLS: spots left out by id (②), a point's name and the AI on it, and cues per way of going (⑤). */
class ChannelControlsTest {
    private fun text() = JSONObject().put("id", "intro").put("type", "text").put("file", "resources/text/intro.md")
        .put("about", JSONObject().put("type", "spot").put("osm", "way/111").put("name", "鶴岡八幡宮").put("lat", 35.3260).put("lon", 139.5563))

    private fun cue(id: String, trigger: JSONObject, source: Any, change: JSONObject.() -> Unit = {}) = JSONObject().put("id", id).put("trigger", trigger)
        .put("present", JSONArray().put(JSONObject().put("as", "speak").put("source", source))).apply(change)

    private fun spotCue(id: String = "hachiman", osm: String = "way/111") = cue(id, JSONObject().put("type", "spot").put("osm", osm), "self#intro")

    private fun point(name: String? = null) = JSONObject().put("type", "point").put("lat", 35.3251).put("lon", 139.5562).put("radiusM", 40)
        .apply { if (name != null) put("name", name) }

    private fun channel(activities: List<String> = listOf("walk", "cycle"), skip: JSONArray = JSONArray().put("artwork"), vararg cues: JSONObject) =
        manifestJson(publisher = null) {
            put("activities", JSONArray(activities))
            put("spots", JSONObject().put("prefer", JSONArray()).put("skip", skip))
            put("resources", JSONArray().put(text()))
            put("cues", JSONArray(cues.toList().ifEmpty { listOf(spotCue()) }))
        }

    private fun files(m: JSONObject) = MemoryStationFiles(packageFiles(m) + ("resources/text/intro.md" to "八幡宮の話。\n".toByteArray()))

    private fun check(m: JSONObject, strictness: Strictness = Strictness.REVIEW) =
        StationValidator.check(files(m), StationOrigin.BUILT_IN, mediaStage = StationValidator.ALL_STAGES, strictness = strictness)

    private fun ok(m: JSONObject, strictness: Strictness = Strictness.REVIEW): StationPackage {
        val r = check(m, strictness)
        assertTrue("$r", r is StationCheck.Ok)
        return (r as StationCheck.Ok).station
    }

    private fun rejected(m: JSONObject, strictness: Strictness = Strictness.REVIEW): RejectCode {
        val r = check(m, strictness)
        assertTrue("expected a rejection, got $r", r is StationCheck.Rejected)
        return (r as StationCheck.Rejected).code
    }

    private fun skipOf(vararg spots: JSONObject) = JSONArray().put("artwork").apply { spots.forEach { put(it) } }
    private fun ref(osm: String, name: String? = null) = JSONObject().put("osm", osm).apply { if (name != null) put("name", name) }

    @Test
    fun `spots_skip holds kinds and spots side by side`() {
        val s = ok(channel(skip = skipOf(ref("way/222", "慰霊碑"), ref("node/333"))))
        assertEquals(listOf(SpotKind.ARTWORK), s.manifest.skip)
        assertEquals(listOf(SpotRef("way/222", "慰霊碑"), SpotRef("node/333", null)), s.manifest.skipSpots)
        assertEquals(listOf("spots.skip osm"), ChannelControls.used(s))
    }

    @Test
    fun `a spot in spots_skip is matched by its id or its name`() {
        val r = SpotRef("way/222", "慰霊碑")
        assertTrue(r.matches("way/222", null))
        assertTrue(r.matches("node/9", "慰霊碑"))
        assertTrue(!r.matches("node/9", "別の碑"))
        assertTrue(!SpotRef("way/222", null).matches("node/9", null))
    }

    @Test
    fun `badly written spots in spots_skip are turned away`() {
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("street/1")))))
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("way/2"), ref("way/2")))))
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("way/2").put("why", "慰霊")))))
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("way/2", "")))))
        val many = skipOf(*(1..StationValidator.MAX_SKIP_SPOTS + 1).map { ref("node/$it") }.toTypedArray())
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = many)))
        assertEquals(RejectCode.BAD_MANIFEST, rejected(channel(skip = JSONArray().put(3))))
    }

    @Test
    fun `a cue on a spot the channel skips is turned away in review`() {
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("way/111")))))
        // By name: the cue on way/111 is named 鶴岡八幡宮.
        val named = JSONObject().put("type", "spot").put("osm", "way/111").put("name", "鶴岡八幡宮")
        assertEquals(RejectCode.BAD_VALUE, rejected(channel(skip = skipOf(ref("node/9", "鶴岡八幡宮")), cues = arrayOf(cue("hachiman", named, "self#intro")))))
        // An app reads it as written: the review is where it's caught.
        ok(channel(skip = skipOf(ref("way/111"))), Strictness.APP)
    }

    @Test
    fun `a collection's material about a skipped spot is found`() {
        val manifest = ok(channel(skip = skipOf(ref("node/9", "鶴岡八幡宮")), cues = arrayOf(cue("hello", JSONObject().put("type", "event").put("event", "select"), "self#intro")))).manifest
        fun text(id: String, osm: String, name: String) = Resource(
            id, MaterialType.TEXT, ResourceLocation.File("resources/text/$id.md"), durationSec = null, alt = null, transcript = null,
            poster = null, credit = null, about = About.Spot(osm, name, 35.3, 139.5), tags = emptyList(),
        )
        val resources = Resources.NONE.copy(items = listOf(text("a", "way/1", "鶴岡八幡宮"), text("b", "way/2", "長谷寺")))
        assertEquals(listOf("a"), ChannelControls.aboutSkipped(manifest, resources))
    }

    @Test
    fun `a point may have a name, and the AI's narration needs it`() {
        val named = ok(channel(cues = arrayOf(cue("kirido", point("切通し"), JSONArray(listOf("builtin:ai-guide", "builtin:fallback-text"))))))
        assertEquals(Trigger.Point(35.3251, 139.5562, 40, "切通し"), named.media.cues[0].trigger)
        assertEquals(listOf("point builtin:ai-guide"), ChannelControls.used(named))
        assertEquals(RejectCode.BAD_CUE, rejected(channel(cues = arrayOf(cue("kirido", point(), "builtin:ai-guide")))))
        assertEquals(RejectCode.BAD_CUE, rejected(channel(cues = arrayOf(cue("kirido", point("x".repeat(61)), "self#intro")))))
        // A name alone, with the channel's own material, asks for nothing newer.
        assertEquals(emptyList<String>(), ChannelControls.used(ok(channel(cues = arrayOf(cue("kirido", point("切通し"), "self#intro"))))))
    }

    @Test
    fun `a cue may be for some of the channel's ways of going`() {
        val s = ok(channel(cues = arrayOf(spotCue().put("activities", JSONArray(listOf("cycle"))))))
        val c = s.media.cues[0]
        assertEquals(setOf(Activity.CYCLE), c.activities)
        assertTrue(c.firesFor(Activity.CYCLE))
        assertTrue(!c.firesFor(Activity.WALK))
        assertTrue(spotCue().let { ok(channel(cues = arrayOf(it))).media.cues[0].firesFor(Activity.TRAVEL) })
        assertEquals(listOf("cues.activities"), ChannelControls.used(s))
    }

    @Test
    fun `a cue's ways of going are checked in review and read leniently by an app`() {
        fun with(vararg a: String) = channel(cues = arrayOf(spotCue().put("activities", JSONArray(a.toList()))))
        assertEquals(RejectCode.BAD_CUE, rejected(with("travel")))           // not the channel's
        assertEquals(RejectCode.BAD_CUE, rejected(with()))                   // empty
        assertEquals(RejectCode.BAD_CUE, rejected(with("walk", "walk")))
        assertEquals(RejectCode.BAD_VALUE, rejected(with("ski")))
        // An app drops what it doesn't know, and a cue left with none.
        assertEquals(setOf(Activity.WALK), ok(with("walk", "ski"), Strictness.APP).media.cues[0].activities)
        assertEquals(0, ok(with("ski"), Strictness.APP).media.cues.size)
    }
}
