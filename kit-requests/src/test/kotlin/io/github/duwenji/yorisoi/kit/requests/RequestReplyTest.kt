package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The AI's answer to the user's words read into a request, or not (REQ-REQUESTS F-13, F-14, AC-1). */
class RequestReplyTest {
    private fun read(reply: String, mover: Mover = Mover.WALK) = RequestReply.read(reply, mover)

    @Test
    fun `a ramen within five minutes on foot`() {
        val r = read("""{"kind": "meal", "conditions": [{"code": "cuisine", "value": "ramen"}], "within_minutes": 5, "unsupported": []}""")
        val request = (r as RequestReading.Read).request
        assertEquals(RequestKind.MEAL, request.kind)
        assertEquals(listOf(RequestCondition.Cuisine(CuisineKind.RAMEN)), request.conditions)
        assertEquals(400, request.rangeM)
        assertEquals(emptyList<String>(), request.unsupported)
    }

    @Test
    fun `minutes by bicycle, and words the map can't tell`() {
        val r = read("""{"kind": "cafe", "conditions": [], "within_minutes": 4, "unsupported": ["静か"]}""", Mover.CYCLE)
        val request = (r as RequestReading.Read).request
        assertEquals(1000, request.rangeM)
        assertEquals(listOf("静か"), request.unsupported)
    }

    @Test
    fun `no minutes keeps the default range, and unknown conditions are dropped`() {
        val r = read("""{"kind": "toilets", "conditions": [{"code": "clean"}, {"code": "wheelchair", "value": null}], "within_minutes": null, "unsupported": []}""")
        val request = (r as RequestReading.Read).request
        assertEquals(800, request.rangeM)
        assertEquals(listOf(RequestCondition.Wheelchair), request.conditions)
    }

    @Test
    fun `wrapped in a code fence, as a model sometimes does`() {
        val r = read("```json\n{\"kind\": \"station\", \"conditions\": [], \"within_minutes\": null, \"unsupported\": []}\n```")
        assertEquals(RequestKind.STATION, (r as RequestReading.Read).request.kind)
    }

    @Test
    fun `no kind is something the map can't answer`() {
        val r = read("""{"kind": null, "conditions": [], "within_minutes": null, "unsupported": []}""")
        assertEquals(RequestReading.NotAKind(emptyList()), r)
    }

    @Test
    fun `not JSON, no kind field or a kind not in the list can't be read`() {
        assertEquals(RequestReading.Unreadable, read("ラーメン屋を探します"))
        assertEquals(RequestReading.Unreadable, read("""{"kind": "meal""""))
        assertEquals(RequestReading.Unreadable, read("""{"conditions": []}"""))
        assertEquals(RequestReading.Unreadable, read("""{"kind": "hotel", "conditions": []}"""))
    }

    @Test
    fun `what can be asked for in words`() {
        val kinds = RequestKind.inWords(RequestKind.CYCLE)
        assertEquals(RequestKind.CYCLE + listOf(RequestKind.GROCERIES, RequestKind.SHOPPING), kinds)
        val line = RequestLines.canDo(RequestKind.inWords(RequestKind.WALK), AppLanguage.JA)
        assertEquals("地図で探せるのは、食事、カフェ・甘味、コンビニ、トイレ、飲み物、休憩、駅、食料品・日用品、買い物です。", line)
        assertTrue(RequestLines.canDo(kinds, AppLanguage.EN).startsWith("I can look on the map for meals, "))
    }
}
