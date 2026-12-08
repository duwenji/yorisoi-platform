package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.core.walk.prompts.WalkPrompts
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.kit.geo.AreaRef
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
        val area = WalkSession.KeptArea("way/3", "隅田川", emptyList())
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
        val areas = listOf("way/1", "way/2").map { AreaRef(it, it, AreaRef.Kind.TOWN, listOf(ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.HISTORY, "文。"))) }
        val talks = AreaTalks(file)
        assertEquals("way/1", talks.choose(areas, emptySet())?.id)
        talks.said("way/1", "一つ目の話。", 10)
        talks.said("way/2", "二つ目の話。", 20)
        val again = AreaTalks(file)
        assertEquals("way/1", again.choose(areas, emptySet())?.id)
        assertEquals("一つ目の話。", again.before("way/1"))
        assertNull(again.choose(areas, setOf("way/1", "way/2")))
    }
}
