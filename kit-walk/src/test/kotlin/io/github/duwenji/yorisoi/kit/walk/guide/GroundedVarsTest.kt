package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.kit.channel.material.Ground
import io.github.duwenji.yorisoi.kit.geo.AreaRef
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Platform TALK-QUALITY P-14・P-15 (AC-15): more of a spot's tags go in, and a spot with little to go on gets its land's story. */
class GroundedVarsTest {
    private val park = Poi("way/1", "砂原第三公園", 35.7, 139.8, "公園", mapOf("leisure" to "park", "name" to "砂原第三公園"))
    private val memorial = Poi(
        "node/2", "初代市川猿翁句碑", 35.71, 139.79, "史跡",
        mapOf("historic" to "memorial", "memorial" to "stone", "inscription" to "翁の句", "artist_name" to "市川猿翁", "subject" to "俳句"),
    )
    private val ramen = Poi("node/3", "麺屋さくら", 35.7, 139.8, "飲食店", mapOf("amenity" to "restaurant", "cuisine" to "ramen"))
    private val ref = SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, "葛西は江戸時代に新田として開かれた。", "葛西", "Wikipedia", "https://ja.wikipedia.org/wiki/葛西", "CC-BY-SA-4.0", "2026-12-20")
    private val town = AreaRef("relation/9", "葛西", AreaRef.Kind.TOWN, listOf(ref), listOf(LatLon(35.7, 139.8)))

    @Suppress("UNCHECKED_CAST")
    private fun tags(vars: Map<String, Any?>) = vars["tags"] as List<String>

    @Test
    fun `the tags that tell of a spot go in`() {
        val t = tags(GuidePrompt.spotVars(memorial, null))
        assertTrue("memorial=stone" in t)
        assertTrue("artist_name=市川猿翁" in t)
        assertTrue("subject=俳句" in t)
        assertTrue("cuisine=ramen" in tags(GuidePrompt.spotVars(ramen, null)))
    }

    @Test
    fun `a spot with little to go on is thin, one with tags that tell of it is not`() {
        assertTrue(GuidePrompt.thin(park, emptyList(), null, emptyList()))
        assertFalse(GuidePrompt.thin(memorial, emptyList(), null, emptyList()))
        assertFalse(GuidePrompt.thin(park, emptyList(), null, listOf(ref)))
    }

    @Test
    fun `a spot whose only map data is its reading is thin`() {
        val bridge = Poi("way/4", "新大橋", 35.69, 139.79, "橋", mapOf("bridge" to "yes", "name" to "新大橋", "name:ja-Hira" to "しんおおはし"))
        assertTrue(GuidePrompt.thin(bridge, emptyList(), null, emptyList()))
        val dated = bridge.copy(tags = bridge.tags + ("start_date" to "1912"))
        assertFalse(GuidePrompt.thin(dated, emptyList(), null, emptyList()))
    }

    @Test
    fun `a spot with only its kind, sect and hours has nothing to go on without the land's story`() {
        val temple = Poi("node/5", "架空寺", 35.7, 139.8, "寺院", mapOf("religion" to "buddhist", "denomination" to "soto", "amenity" to "place_of_worship", "opening_hours" to "24/7"))
        assertTrue(GuidePrompt.thin(temple, emptyList(), null, emptyList()))
        assertFalse(GuidePrompt.grounded(temple, emptyList(), null, emptyList(), null))
        assertTrue(GuidePrompt.grounded(temple, emptyList(), null, emptyList(), town))
        assertTrue(GuidePrompt.grounded(temple, listOf(Ground("石段がある。", "架空の会", null, "c", 1, "r")), null, emptyList(), null))
        assertTrue(GuidePrompt.grounded(temple, emptyList(), listOf(mapOf("text" to "手がかり")), emptyList(), null))
    }

    @Test
    fun `the land's story goes in as its own part`() {
        @Suppress("UNCHECKED_CAST")
        val land = GuidePrompt.spotVars(park, null, land = town)["land"] as Map<String, Any?>
        assertEquals("葛西", land["name"])
        assertEquals("町", land["kind"])
        assertEquals("葛西は江戸時代に新田として開かれた。", land["text"])
        assertEquals("Wikipedia", land["source"])
        assertNull(GuidePrompt.spotVars(park, null)["land"])
    }
}
