package io.github.duwenji.yorisoi.core.format

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `narrator.styles` of `channel.json` (platform REQ-NARRATOR-STYLE F-3・F-4, AC-2・AC-3). */
class NarratorStyleTest {
    private class MemoryFiles(val files: Map<String, ByteArray>) : StationFiles {
        override fun list() = files.keys.toList()
        override fun read(path: String) = files[path]
    }

    private fun check(narrator: String?, strictness: Strictness): StationCheck {
        val json = JSONObject(
            """
            {
              "format": 1, "id": "standard", "version": 1, "name": "標準", "summary": "その場で話します", "lang": "ja",
              "activities": ["walk"], "greeting": "歩きましょう。",
              "talk": { "level": "normal", "events": { "spot": true, "revisit": true, "milestone": true, "rest": true, "start": true, "finish": true } },
              "spots": { "prefer": [], "skip": [] }, "guide": { "length": "normal" }, "mood": { "tone": true, "sound": "auto" }
              ${narrator?.let { ", \"narrator\": $it" } ?: ""}
            }
            """.trimIndent(),
        )
        return StationValidator.check(MemoryFiles(mapOf("channel.json" to json.toString().toByteArray())), StationOrigin.BUILT_IN, strictness = strictness)
    }

    private fun manifest(narrator: String?, strictness: Strictness = Strictness.REVIEW): StationManifest {
        val r = check(narrator, strictness)
        assertTrue("expected Ok, got $r", r is StationCheck.Ok)
        return (r as StationCheck.Ok).station.manifest
    }

    @Test
    fun `left out, every style is allowed`() {
        val m = manifest(null)
        assertNull(m.narratorStyles)
        for (s in NarratorStyle.entries) assertEquals(s, m.styleFor(s))
        assertNull(manifest("{}").narratorStyles)
    }

    @Test
    fun `a style the channel doesn't allow speaks as default`() {
        val m = manifest("""{ "styles": ["scholar"] }""")
        assertEquals(setOf(NarratorStyle.SCHOLAR), m.narratorStyles)
        assertEquals(NarratorStyle.SCHOLAR, m.styleFor(NarratorStyle.SCHOLAR))
        assertEquals(NarratorStyle.DEFAULT, m.styleFor(NarratorStyle.HUMOR))
        assertEquals(NarratorStyle.DEFAULT, m.styleFor(NarratorStyle.DEFAULT))
    }

    @Test
    fun `an empty list allows none`() {
        val m = manifest("""{ "styles": [] }""")
        assertEquals(emptySet<NarratorStyle>(), m.narratorStyles)
        for (s in NarratorStyle.entries) assertEquals(NarratorStyle.DEFAULT, m.styleFor(s))
    }

    /** F-4: an app drops an id it doesn't know and keeps the channel; the review turns it away. */
    @Test
    fun `an unknown id is dropped by the app and rejected in review`() {
        val m = manifest("""{ "styles": ["gentle", "comic"] }""", Strictness.APP)
        assertEquals(setOf(NarratorStyle.GENTLE), m.narratorStyles)
        assertTrue(m.unknownRestrictions.isEmpty())
        for (bad in listOf("""{ "styles": ["comic"] }""", """{ "styles": ["default"] }""")) {
            val r = check(bad, Strictness.REVIEW)
            assertTrue("expected a rejection, got $r", r is StationCheck.Rejected)
            assertEquals(RejectCode.BAD_VALUE, (r as StationCheck.Rejected).code)
        }
        assertTrue(check("""{ "styles": ["humor", "humor"] }""", Strictness.REVIEW) is StationCheck.Rejected)
        assertTrue(check(""""humor"""", Strictness.REVIEW) is StationCheck.Rejected)
    }

    @Test
    fun `a kept setting this version doesn't know is default`() {
        assertEquals(NarratorStyle.HUMOR, NarratorStyle.of("humor"))
        assertEquals(NarratorStyle.DEFAULT, NarratorStyle.of("poet"))
        assertEquals(NarratorStyle.DEFAULT, NarratorStyle.of(null))
    }
}
