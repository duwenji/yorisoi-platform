package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Words
import org.junit.Assert.assertEquals
import org.junit.Test

class RequestLinesTest {
    private fun place(name: String?, distance: Double, bearing: Double?, vararg tags: Pair<String, String>) =
        Place(name ?: "x", name, 0.0, 0.0, distance, bearing, mapOf(*tags))

    private val meal = Request.of(RequestKind.MEAL, Mover.WALK)
    private val candidates = listOf(
        Candidate(1, place("麺屋さくら", 203.0, 270.0, "amenity" to "restaurant", "cuisine" to "ramen"), OpenState.OPEN),
        Candidate(2, place("食堂みどり", 480.0, 10.0, "amenity" to "restaurant"), OpenState.UNKNOWN),
        Candidate(3, place("そば処", 1240.0, null, "amenity" to "restaurant", "cuisine" to "soba"), OpenState.OPEN),
        Candidate(4, place("四番目", 1300.0, null, "amenity" to "restaurant"), OpenState.OPEN),
    )

    @Test
    fun `a place of several cuisines is said by the one asked for`() {
        val shop = Candidate(1, place("牛門", 300.0, 45.0, "amenity" to "restaurant", "cuisine" to "japanese;ramen"), OpenState.OPEN)
        val asked = Request(RequestKind.MEAL, listOf(RequestCondition.Cuisine(CuisineKind.RAMEN)), rangeM = 400)
        assertEquals("食事の候補です。1 番、牛門、ラーメン、北東へ 300 メートル。地図に出しました。", RequestLines.found(asked, listOf(shop), language = AppLanguage.JA))
        assertEquals("食事の候補です。1 番、牛門、和食、北東へ 300 メートル。地図に出しました。", RequestLines.found(Request.of(RequestKind.MEAL, Mover.WALK), listOf(shop), language = AppLanguage.JA))
    }

    @Test
    fun `a station is said as one, without hours`() {
        val station = Request.of(RequestKind.STATION, Mover.WALK)
        val chosen = Candidates.choose(
            listOf(
                place("浅草", 350.0, 135.0, "name" to "浅草", "railway" to "station"),
                place("浅草二天門", 400.0, 90.0, "name" to "浅草二天門", "public_transport" to "station"),
            ),
            station, java.time.LocalDateTime.of(2026, 12, 21, 12, 0),
        )
        assertEquals(listOf(null, null), chosen.map { it.open })
        assertEquals(
            "駅の候補です。1 番、浅草駅、南東へ 350 メートル。2 番、浅草二天門、東へ 400 メートル。地図に出しました。",
            RequestLines.found(station, chosen, language = AppLanguage.JA),
        )
        assertEquals(
            "Here are stations nearby. Number 1, 浅草, 350 meters to the southeast. Number 2, 浅草二天門, 400 meters to the east. They're on the map.",
            RequestLines.found(station, chosen, language = AppLanguage.EN),
        )
    }

    @Test
    fun `AC-5 the found line in Japanese`() {
        assertEquals(
            "食事の候補です。1 番、麺屋さくら、ラーメン、西へ 200 メートル。2 番、食堂みどり、北へ 500 メートル、営業時間は分かりません。" +
                "3 番、そば処、そば、1.2 キロ。地図に出しました。",
            RequestLines.found(meal, candidates, language = AppLanguage.JA),
        )
    }

    @Test
    fun `the found line in English, with the words it can't tell`() {
        val quiet = meal.copy(unsupported = listOf("quiet"))
        assertEquals(
            "Here are meals nearby. Number 1, 麺屋さくら, ramen, 200 meters to the west. " +
                "I can't tell whether they're \"quiet\". They're on the map.",
            RequestLines.found(quiet, candidates.take(1), language = AppLanguage.EN),
        )
    }

    @Test
    fun `a facility with no name is said by its kind, and the way can be the caller's`() {
        val toilets = Request.of(RequestKind.TOILETS, Mover.WALK)
        val c = Candidate(1, Place("t", null, 0.0, 0.0, 42.0, label = Words("トイレ", "toilets", "厕所", "화장실")), null)
        assertEquals(
            "トイレの候補です。1 番、トイレ、右手 40 メートル。地図に出しました。",
            RequestLines.found(toilets, listOf(c), direction = { Words("右手", "on the right", "右边", "오른쪽") }, language = AppLanguage.JA),
        )
    }

    @Test
    fun `the widened search and nothing found`() {
        val wide = meal.widened()
        assertEquals(
            "近くになかったので、1.6 キロまで広げて探しました。食事の候補です。1 番、麺屋さくら、ラーメン、西へ 200 メートル。地図に出しました。",
            RequestLines.found(wide, candidates.take(1), widenedFrom = meal.rangeM, language = AppLanguage.JA),
        )
        assertEquals("近くに食事の候補は見つかりませんでした。1.6 キロまで広げて探しました。", RequestLines.none(wide, AppLanguage.JA))
        assertEquals("No meals found nearby, even within 1.6 kilometers.", RequestLines.none(wide, AppLanguage.EN))
        assertEquals("食事の候補を探せませんでした。通信か現在地を確かめてください。", RequestLines.failed(meal, AppLanguage.JA))
    }

    @Test
    fun `distances are rounded as they are said`() {
        assertEquals("10 メートル", RequestLines.distance(3.0, AppLanguage.JA))
        assertEquals("70 メートル", RequestLines.distance(68.0, AppLanguage.JA))
        assertEquals("100 メートル", RequestLines.distance(96.0, AppLanguage.JA))
        assertEquals("950 メートル", RequestLines.distance(960.0, AppLanguage.JA))
        assertEquals("1 キロ", RequestLines.distance(990.0, AppLanguage.JA))
        assertEquals("2 kilometers", RequestLines.distance(2000.0, AppLanguage.EN))
    }

    @Test
    fun `the compass splits into eight`() {
        assertEquals("北へ", RequestLines.compass(350.0).ja)
        assertEquals("北東へ", RequestLines.compass(44.0).ja)
        assertEquals("西へ", RequestLines.compass(-90.0).ja)
    }
}
