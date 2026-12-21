package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.requests.Place
import io.github.duwenji.yorisoi.kit.requests.Request
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZonedDateTime

/** The requests taken, searched, widened once and said (REQ-REQUESTS F-3, F-17, F-18, F-23). */
class RequestDeskTest {
    private val said = mutableListOf<String>()
    private val records = mutableListOf<Pair<String, Map<String, Any?>>>()
    private val searched = mutableListOf<Int>()
    private var answer: (Request) -> RequestPlaces = { RequestPlaces(emptyList(), SpotSource.TILES) }
    private var here: LatLon? = LatLon(35.0, 139.0)
    private val replies = ArrayDeque<String>()
    private val asked = mutableListOf<String>()
    private var read: (suspend (String) -> String)? = { words -> asked += words; replies.removeFirst() }

    @Before
    fun japanese() {
        Languages.current = AppLanguage.JA
    }

    private fun desk(scope: kotlinx.coroutines.CoroutineScope) = RequestDesk(
        scope,
        search = { r, _ -> searched += r.rangeM; answer(r) },
        here = { here },
        mover = Mover.WALK,
        say = { said += it },
        record = { type, fields -> records += type to fields.toMap() },
        // Monday noon.
        clock = { ZonedDateTime.of(2026, 12, 21, 12, 0, 0, 0, RequestDesk.ZONE) },
        read = read,
        inWords = RequestKind.inWords(RequestKind.WALK),
    )

    @Test
    fun `words read into a request are searched like a button's`() = runBlocking {
        replies += """{"kind": "meal", "conditions": [{"code": "cuisine", "value": "soba"}], "within_minutes": 5, "unsupported": ["静か"]}"""
        answer = { RequestPlaces(listOf(shop("そば処", 200.0).let { it.copy(tags = it.tags + ("cuisine" to "soba")) }), SpotSource.TILES) }
        val d = desk(this)
        d.askWords("  静かなそば屋、5分以内で ", RequestDesk.ENTRY_VOICE).join()
        assertEquals(listOf("静かなそば屋、5分以内で"), asked)
        assertEquals(listOf(400), searched)
        assertTrue(d.state.value is RequestState.Found)
        assertTrue(said.single(), said.single().contains("「静か」かどうかは分かりません"))
        assertEquals(listOf("request_words", "request"), records.map { it.first })
        assertEquals(mapOf("entry" to "voice", "chars" to 12, "tries" to 1, "outcome" to "read"), records.first().second)
        assertEquals("voice", records.last().second["entry"])
    }

    @Test
    fun `words for nothing on a map say what can be asked`() = runBlocking {
        replies += """{"kind": null, "conditions": [], "within_minutes": null, "unsupported": []}"""
        val d = desk(this)
        d.askWords("明日の天気は？", RequestDesk.ENTRY_TEXT).join()
        assertEquals(RequestState.NotAKind(RequestKind.inWords(RequestKind.WALK)), d.state.value)
        assertTrue(said.single(), said.single().startsWith("地図で探せるのは、食事、"))
        assertTrue(searched.isEmpty())
    }

    @Test
    fun `an answer that can't be read is asked for once more, then the buttons are shown`() = runBlocking {
        replies += listOf("ラーメン屋ですね", """{"kind": "toilets", "conditions": [], "within_minutes": null, "unsupported": []}""")
        val d = desk(this)
        d.askWords("トイレどこ", RequestDesk.ENTRY_TEXT).join()
        assertEquals(2, asked.size)
        assertEquals(2, records.first().second["tries"])
        assertTrue(d.state.value !is RequestState.Misread)

        replies += listOf("?", "!")
        records.clear()
        d.askWords("トイレどこ", RequestDesk.ENTRY_TEXT).join()
        assertEquals(RequestState.Misread(usedUp = false), d.state.value)
        assertEquals("unreadable", records.single().second["outcome"])
    }

    @Test
    fun `no AI to call is not asked again`() = runBlocking {
        read = { asked += it; throw IllegalStateException("The daily limit of AI calls is reached") }
        val d = desk(this)
        d.askWords("お腹すいた", RequestDesk.ENTRY_TEXT).join()
        assertEquals(1, asked.size)
        assertEquals(RequestState.Misread(usedUp = true), d.state.value)
        assertEquals("unavailable", records.single().second["outcome"])
        assertTrue(said.isEmpty())
        read = null
        assertEquals(false, desk(this).takesWords)
    }

    private fun shop(id: String, distance: Double) =
        Place(id, id, 35.0, 139.0, distance, 270.0, mapOf("amenity" to "restaurant", "name" to id, "opening_hours" to "24/7"))

    @Test
    fun `found at once, said and recorded`() = runBlocking {
        answer = { RequestPlaces(listOf(shop("そば処", 200.0)), SpotSource.TILES) }
        val d = desk(this)
        d.ask(RequestKind.MEAL).join()
        assertEquals(listOf(800), searched)
        assertTrue(d.state.value is RequestState.Found)
        assertEquals("食事の候補です。1 番、そば処、西へ 200 メートル。地図に出しました。", said.single())
        val (type, fields) = records.single()
        assertEquals("request", type)
        assertEquals("button", fields["entry"])
        assertEquals("meal", fields["kind"])
        assertEquals("TILES", fields["source"])
        assertEquals(1, fields["candidates"])
        assertEquals(false, fields["widened"])
    }

    @Test
    fun `none near, so the range is widened once`() = runBlocking {
        answer = { r -> RequestPlaces(if (r.rangeM > 800) listOf(shop("遠くの食堂", 1200.0)) else emptyList(), SpotSource.TILES) }
        val d = desk(this)
        d.ask(RequestKind.MEAL).join()
        assertEquals(listOf(800, 1600), searched)
        assertEquals(800, (d.state.value as RequestState.Found).widenedFrom)
        assertTrue(said.single(), said.single().startsWith("近くになかったので、1.6 キロまで広げて探しました。"))
        assertEquals(true, records.single().second["widened"])
    }

    @Test
    fun `none even widened`() = runBlocking {
        val d = desk(this)
        d.ask(RequestKind.MEAL).join()
        assertTrue(d.state.value is RequestState.None)
        assertEquals("近くに食事の候補は見つかりませんでした。1.6 キロまで広げて探しました。", said.single())
    }

    @Test
    fun `a failed search, or no location, says so without widening`() = runBlocking {
        answer = { RequestPlaces(emptyList(), null, failed = true) }
        val d = desk(this)
        d.ask(RequestKind.TOILETS).join()
        assertEquals(listOf(800), searched)
        assertTrue(d.state.value is RequestState.Failed)
        assertEquals("トイレの候補を探せませんでした。通信か現在地を確かめてください。", said.single())
        here = null
        d.ask(RequestKind.TOILETS).join()
        assertEquals(listOf(800), searched)
        assertEquals(true, records.last().second["failed"])
    }

    @Test
    fun `clearing takes the candidates off, and a choice is recorded`() = runBlocking {
        answer = { RequestPlaces(listOf(shop("そば処", 200.0)), SpotSource.TILES) }
        val d = desk(this)
        d.ask(RequestKind.MEAL).join()
        d.chose((d.state.value as RequestState.Found).candidates.first())
        assertEquals("request_chosen", records.last().first)
        d.clear()
        assertEquals(RequestState.Idle, d.state.value)
    }
}
