package io.github.duwenji.yorisoi.core.format

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** API-CHANNEL-PACKAGE「場所と結んだ歌」: the operator's song after what a cue says. */
class CueSongTest {
    private val spot = JSONObject().put("type", "spot").put("osm", "node/13971355059").put("name", "花の碑")
    private val point = JSONObject().put("type", "point").put("lat", 35.0).put("lon", 139.0).put("radiusM", 50).put("name", "歌の碑")
    private val anySpot = JSONObject().put("type", "spot").put("any", true).put("categories", JSONArray().put("temple"))
    private val start = JSONObject().put("type", "event").put("event", "start")
    private val speak = JSONObject().put("as", "speak").put("source", "builtin:ai-guide")

    private fun song(id: Any? = "hana", change: JSONObject.() -> Unit = {}) = JSONObject().put("as", "song").apply { if (id != null) put("song", id) }.apply(change)

    private fun cue(trigger: JSONObject, vararg present: JSONObject, id: String = "c1", narration: String? = null) =
        JSONObject().put("id", id).put("trigger", trigger).put("present", JSONArray(present.toList()))
            .apply { if (narration != null) put("narration", narration) }

    private fun check(cues: List<JSONObject>, strictness: Strictness) = StationValidator.check(
        MemoryStationFiles(packageFiles(manifestJson(publisher = null) { put("cues", JSONArray(cues)) })),
        StationOrigin.BUILT_IN, mediaStage = StationValidator.ALL_STAGES, strictness = strictness,
    )

    private fun cues(vararg cues: JSONObject, strictness: Strictness = Strictness.REVIEW): List<Cue> {
        val r = check(cues.toList(), strictness)
        assertTrue("$r", r is StationCheck.Ok)
        return (r as StationCheck.Ok).station.media.cues
    }

    private fun assertRejected(vararg cues: JSONObject) {
        val r = check(cues.toList(), Strictness.REVIEW)
        assertTrue("expected a rejection, got $r", r is StationCheck.Rejected)
        assertEquals(RejectCode.BAD_CUE, (r as StationCheck.Rejected).code)
    }

    @Test
    fun `a song follows the AI's narration or another presentation`() {
        for (strictness in Strictness.entries) {
            val added = cues(cue(spot, song(), narration = "add"), strictness = strictness).single()
            assertEquals("hana", added.song)
            assertEquals(emptyList<Presentation>(), added.present)
            assertFalse(added.areaOnly)
            val after = cues(cue(point, speak, song("tetsudo-shoka")), strictness = strictness).single()
            assertEquals("tetsudo-shoka", after.song)
            assertEquals(listOf(PresentAs.SPEAK), after.present.map { it.presentAs })
        }
        assertNull(cues(cue(point, speak)).single().song)
    }

    @Test
    fun `a song needs something said before it`() {
        assertRejected(cue(spot, song()))
        assertRejected(cue(spot, song(), narration = "replace"))
        assertRejected(cue(point, song()))
    }

    @Test
    fun `a song is one, last, and for one place`() {
        assertRejected(cue(spot, song(), speak))
        assertRejected(cue(spot, speak, song(), song("sakura")))
        assertRejected(cue(anySpot, speak, song()))
        assertRejected(cue(start, speak, song()))
    }

    @Test
    fun `a song names an id and no material`() {
        assertRejected(cue(spot, speak, song(null)))
        assertRejected(cue(spot, speak, song("Hana!")))
        assertRejected(cue(spot, speak, song { put("source", "builtin:ai-guide") }))
        assertRejected(cue(spot, speak, song { put("params", JSONObject()) }))
    }

    @Test
    fun `a channel names at most 10 different songs`() {
        fun songs(n: Int) = (1..n).map { cue(point, speak, song("song-$it"), id = "c$it") }.toTypedArray()
        assertEquals(11, cues(*songs(10), cue(point, speak, song("song-1"), id = "again")).size)
        assertRejected(*songs(11))
    }

    @Test
    fun `an app keeps the song when it doesn't know the presentation before it, only with narration`() {
        val hologram = JSONObject().put("as", "hologram")
        assertEquals("hana", cues(cue(spot, hologram, song(), narration = "add"), strictness = Strictness.APP).single().song)
        assertEquals(0, cues(cue(point, hologram, song()), strictness = Strictness.APP).size)
    }
}
