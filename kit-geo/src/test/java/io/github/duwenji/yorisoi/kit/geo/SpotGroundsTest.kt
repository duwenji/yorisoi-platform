package io.github.duwenji.yorisoi.kit.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a spot's narration has to go on (platform TALK-QUALITY P-4・P-15). */
class SpotGroundsTest {
    private fun poi(vararg tags: Pair<String, String>, wikidata: SpotWikidata? = null) =
        Poi("node/1", "架空寺", 35.0, 139.0, "寺院", mapOf(*tags), wikidata = wikidata)

    @Test
    fun `tags and values of the place itself tell, its kind, sect, hours and reading don't`() {
        assertFalse(SpotGrounds.mapTells(poi("religion" to "buddhist", "denomination" to "soto", "opening_hours" to "24/7", "fee" to "no", "operator" to "架空会", "name:ja-Hira" to "かくうじ", "name:en" to "Kaku-ji", "amenity" to "place_of_worship")))
        for (t in SpotGrounds.TELLING_TAGS) assertTrue(t, SpotGrounds.mapTells(poi(t to "1900")))
        assertFalse(SpotGrounds.mapTells(poi("start_date" to " ")))
    }

    @Test
    fun `a description tells unless it says only the place and the kind`() {
        assertFalse(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", description = "葛飾区柴又にある神社", kinds = listOf("神社")))))
        assertTrue(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", description = "東京都北区にある日光御成道の一里塚"))))
        assertTrue(SpotGrounds.mapTells(poi("description" to "A small shrine rebuilt in 1923")))
        assertTrue(SpotGrounds.mapTells(poi(wikidata = SpotWikidata("Q1", founders = listOf("架空上人")))))
    }

    @Test
    fun `the nearest land whose text tells is taken, its history when the summary is bare`() {
        val bare = "架空町は、東京都足立区の町名。"
        val told = "江戸時代に新田として開かれ、明治まで水田が広がっていた。"
        fun town(name: String, lat: Double, vararg texts: String) = AreaRef(
            "relation/$name", name, AreaRef.Kind.TOWN,
            texts.map { SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, it, name, "Wikipedia", "https://ja.wikipedia.org/wiki/x", "CC-BY-SA-4.0", "2026-12-20") },
            listOf(LatLon(lat, 139.0)),
        )
        assertEquals("乙町", SpotGrounds.landAt(listOf(town("甲町", 35.0, bare), town("乙町", 35.005, told)), 35.0, 139.0)?.name)
        assertEquals(told, SpotGrounds.landAt(listOf(town("甲町", 35.0, bare, told)), 35.0, 139.0)?.refs?.single()?.text)
        assertNull(SpotGrounds.landAt(listOf(town("甲町", 35.0, bare)), 35.0, 139.0))
        // 1 km より遠い町は見ない
        assertNull(SpotGrounds.landAt(listOf(town("丙町", 35.02, told)), 35.0, 139.0))
    }

    @Test
    fun `why a spot has nothing to go on is told for the record`() {
        val bare = SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, "架空町は、東京都足立区の町名。", "架空町", "Wikipedia", "https://ja.wikipedia.org/wiki/x", "CC-BY-SA-4.0", "2026-12-20")
        val around = SpotReferences(emptyMap(), listOf(AreaRef("relation/1", "架空町", AreaRef.Kind.TOWN, listOf(bare), listOf(LatLon(35.0, 139.0)))))
        val far = SpotReferences(emptyMap(), listOf(AreaRef("relation/1", "架空町", AreaRef.Kind.TOWN, listOf(bare), listOf(LatLon(36.0, 139.0)))))
        assertEquals(mapOf("weakMap" to true, "bareLand" to true, "refs" to "none"), SpotGrounds.lack(poi("religion" to "buddhist"), around, true))
        assertEquals(mapOf("weakMap" to false, "bareLand" to false, "refs" to "none"), SpotGrounds.lack(poi(), far, true))
        assertEquals("unread", SpotGrounds.lack(poi(), SpotReferences.NONE, true)["refs"])
        // The channel doesn't use them: neither the texts nor the land's.
        assertEquals(mapOf("weakMap" to false, "bareLand" to false, "refs" to "off"), SpotGrounds.lack(poi(), around, false))
    }
}
