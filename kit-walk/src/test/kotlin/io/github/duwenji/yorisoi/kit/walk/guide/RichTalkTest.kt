package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.kit.geo.AreaRef
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.walk.companion.LineSource
import io.github.duwenji.yorisoi.kit.walk.companion.TalkEvent
import io.github.duwenji.yorisoi.kit.walk.companion.WalkCompanion
import io.github.duwenji.yorisoi.kit.walk.companion.WalkSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import io.github.duwenji.yorisoi.kit.companion.ChatTopic
import io.github.duwenji.yorisoi.kit.geo.AreaTalks

/** The 参考の文章 in SanpoGuide's talk (platform REQ-SPOT-REFERENCES F-16・F-21, REQ-RICH-TALK F-15〜F-17・F-25). */
class RichTalkTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun ref(source: SpotRef.Source, part: SpotRef.Part, text: String, title: String = "高木神社 (墨田区)", publisher: String = "Wikipedia") =
        SpotRef(source, part, text, title, publisher, "https://ja.wikipedia.org/wiki/x", if (source == SpotRef.Source.WIKIPEDIA) "CC-BY-SA-4.0" else "CC-BY-4.0", "2026-12-13")

    private val poi = Poi("node/1", "高木神社", 35.0, 139.0, "神社", mapOf("name" to "高木神社"), fromTile = true)

    @Test
    fun `the guide is given the reference texts and the legends apart`() {
        val refs = listOf(
            ref(SpotRef.Source.MUNICIPAL_HERITAGE, SpotRef.Part.SUMMARY, "応仁2年に創建されたと伝わる。", "文化財一覧", "東京都墨田区"),
            ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, "高木神社は、東京都墨田区押上にある神社。"),
            ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.LEGEND, "境内の銀杏には言い伝えがある。"),
        )
        val vars = GuidePrompt.spotVars(poi, 30, refs = refs)
        @Suppress("UNCHECKED_CAST")
        val items = { key: String -> (vars[key] as Map<String, Any?>)["items"] as List<Map<String, Any?>> }
        assertEquals(listOf("東京都墨田区 文化財一覧", "Wikipedia"), items("refs").map { it["source"] })
        assertEquals(listOf("境内の銀杏には言い伝えがある。"), items("legends").map { it["text"] })
        assertNull(GuidePrompt.spotVars(poi, 30)["refs"])
    }

    @Test
    fun `a line from a Wikipedia article says the AI reworded it, a municipality's names its list`() {
        assertEquals("Wikipedia『高木神社 (墨田区)』をもとに AI が言い換え（CC BY-SA 4.0）", LineSource.of(ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, "文。")).label)
        val m = LineSource.of(ref(SpotRef.Source.MUNICIPAL_TOURISM, SpotRef.Part.SUMMARY, "文。", "観光施設一覧", "東京都墨田区"))
        assertEquals("東京都墨田区『観光施設一覧』（CC BY 4.0）", m.label)
    }

    @Test
    fun `a place comes before the weather in turn and among the chats made ahead`() {
        assertEquals(ChatTopic.PLACE, ChatTopic.next(listOf(ChatTopic.ROUTE), 0, nearbyKnown = true, placeKnown = true))
        assertEquals(ChatTopic.PLACE, ChatTopic.batch(null, emptyList(), 0, nearbyKnown = false, placeKnown = true).first())
        assertTrue(ChatTopic.PLACE !in ChatTopic.batch(null, emptyList(), 0, nearbyKnown = false))
        val place = mapOf("name" to "曳舟川")
        assertEquals(place, WalkCompanion.chatsVars(TalkEvent.Chats(listOf(ChatTopic.PLACE, ChatTopic.ROUTE), 0, place))["place"])
        assertNull(WalkCompanion.chatsVars(TalkEvent.Chats(listOf(ChatTopic.ROUTE), 0, place))["place"])
    }

    /** platform REQ-RICH-TALK F-26 ①: a place kept short may be told at length on a break instead. */
    @Test
    fun `a place kept short is dropped when told at length`() {
        val s = WalkSession(startedAt = 0)
        val area = WalkSession.KeptArea("way/3", "隅田川", emptyList(), emptyList())
        s.keepChats(listOf(WalkSession.KeptChat("天気の話。", ChatTopic.SEASON_WEATHER, null, 0), WalkSession.KeptChat("川の話。", ChatTopic.PLACE, null, 0, area = area)))
        assertEquals(setOf("way/3"), s.keptAreaIds())
        s.dropKeptArea("way/3")
        assertTrue(s.keptAreaIds().isEmpty())
        assertEquals(ChatTopic.SEASON_WEATHER, s.takeChat(1, stopped = true)?.topic)
        assertNull(s.takeChat(1))
        assertEquals(listOf(150, 300, 450), GuideLength.entries.map(WalkPrompts::lengthMaxChars))
    }

    @Test
    fun `standing still, a place's chat is said first`() {
        val s = WalkSession(startedAt = 0)
        s.keepChats(
            listOf(
                WalkSession.KeptChat("天気の話。", ChatTopic.SEASON_WEATHER, null, 0),
                WalkSession.KeptChat("川の話。", ChatTopic.PLACE, null, 0),
            ),
        )
        assertEquals(ChatTopic.PLACE, s.takeChat(1, stopped = true)?.topic)
        s.keepChats(listOf(WalkSession.KeptChat("川の話。", ChatTopic.PLACE, null, 0)))
        assertEquals(ChatTopic.SEASON_WEATHER, s.takeChat(1)?.topic)
    }

    @Test
    fun `a place not told of yet is chosen first, then the one told of longest ago, with what was said`() {
        val file = folder.root.resolve("area-talks.json")
        val areas = listOf("一", "二").map { AreaRef("way/$it", it, AreaRef.Kind.TOWN, listOf(ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.HISTORY, "文。"))) }
        val talks = AreaTalks(file)
        assertEquals("一", talks.choose(areas, emptySet())?.name)
        talks.said(areas[0].key, "一つ目の話。", emptyList(), 10)
        talks.said(areas[1].key, "二つ目の話。", emptyList(), 20)
        val again = AreaTalks(file)
        assertEquals("一", again.choose(areas, emptySet())?.name)
        assertEquals("一つ目の話。", again.before("town:一", emptyList()))
        assertNull(again.choose(areas, setOf("town:一", "town:二")))
    }

    @Test
    fun `of those not told of yet, one the channel wrote of comes first (REQ-AREA-MATERIALS D-5)`() {
        val areas = listOf("一", "二", "三").map { AreaRef("way/$it", it, AreaRef.Kind.RIVER, listOf(ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.HISTORY, "文。"))) }
        val talks = AreaTalks(folder.root.resolve("area-talks.json"))
        val texts = { a: AreaRef -> if (a.name == "三") listOf("三の素材。") else emptyList() }
        assertEquals("三", talks.choose(areas, emptySet(), texts)?.name)
        // Once told of, the others not told of yet come before it.
        talks.said(areas[2].key, "三の話。", listOf("三の素材。"), 10)
        assertEquals("一", talks.choose(areas, emptySet(), texts)?.name)
    }

    @Test
    fun `the stretches of one river near are one, with all their ids and points (REQ-AREA-MATERIALS D-6)`() {
        fun river(id: String, name: String, lat: Double, text: String) =
            AreaRef(id, name, AreaRef.Kind.RIVER, listOf(ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.HISTORY, text)), listOf(LatLon(lat, 139.77)))
        val refs = SpotReferences(
            emptyMap(),
            listOf(river("way/2", "神田川", 35.7010, "神田川の文。"), river("way/1", "神田川", 35.7001, "神田川の文。"), river("way/3", "日本橋川", 35.7003, "日本橋川の文。")),
        )
        val near = refs.near(35.7000, 139.77).areas
        assertEquals(listOf("神田川", "日本橋川"), near.map { it.name })
        val kanda = near[0]
        assertEquals("way/1", kanda.id)
        assertEquals(setOf("way/1", "way/2"), kanda.ids)
        assertEquals(2, kanda.points.size)
        assertEquals(1, kanda.refs.size)
        assertEquals("river:神田川", kanda.key)
    }
}
