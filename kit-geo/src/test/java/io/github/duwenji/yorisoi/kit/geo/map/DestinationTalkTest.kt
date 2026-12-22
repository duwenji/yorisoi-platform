package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.geo.SpotWikidata
import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.requests.Place
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

class DestinationTalkTest {
    private val job = Job()
    private val scope = CoroutineScope(Dispatchers.Unconfined + job)
    private val said = mutableListOf<String>()
    private val asked = mutableListOf<DestinationSubject>()
    private var reply = CompletableDeferred<String?>()

    private val ramen = Place(
        "node/9", "麺屋さくら", 35.0, 139.0, 500.0,
        tags = mapOf("amenity" to "restaurant", "name" to "麺屋さくら", "cuisine" to "ramen", "opening_hours" to "Mo-Su 11:00-21:30", "payment:cash" to "only"),
    )
    private val target = RouteTarget(ramen.id, "麺屋さくら", ramen.lat, ramen.lon, picked = true)
    private val toilet = RouteTarget.of(Facility("node/1", FacilityKind.TOILETS, 35.0, 139.0, null))

    private val talk = DestinationTalk(
        scope, Mover.WALK,
        placeOf = { if (it.id == ramen.id) ramen else null },
        introByAi = { asked += it; reply.await() },
        say = { said += it },
        now = { LocalDateTime.of(2026, 12, 22, 21, 0) },
        wikidataOf = { if (it == ramen.id) SpotWikidata("Q1", founders = listOf("佐藤一郎")) else null },
    )

    private var language = Languages.current

    @Before
    fun japanese() {
        language = Languages.current
        Languages.current = AppLanguage.JA
    }

    @After
    fun stop() {
        job.cancel()
        Languages.current = language
    }

    // AC-9・AC-10: four turns, the introduction at halfway, and on arriving what helps without what the introduction said.
    @Test
    fun `the introduction is said at halfway and the arrival tells what helps`() {
        talk.on(DestinationEvent.Started(target, 600.0, 0.0, true))
        reply.complete("ラーメンの店で、店の前に暖簾が出ています。")
        assertEquals(1, said.size)
        talk.on(DestinationEvent.Halfway(target, 290.0, 0.0))
        talk.on(DestinationEvent.Near(target, 90.0, 0.0))
        talk.on(DestinationEvent.Arrived(target, 300_000))
        assertEquals(
            listOf(
                "麺屋さくらへ道を出しました。北へ 600 メートル、歩いて 8 分ほどです。",
                "ラーメンの店で、店の前に暖簾が出ています。",
                "麺屋さくらまで、あと 90 メートルです。北の方向です。",
                "麺屋さくらに着きました。閉まるのは 21 時 30 分です。支払いは現金だけです。",
            ),
            said,
        )
        // The AI isn't given what is said on arriving.
        assertEquals(setOf("amenity", "name", "cuisine"), asked.single().poi.tags.keys)
        assertEquals("飲食店", asked.single().poi.category)
        // The errand layer's Wikidata values go with it (REQ-WIKIDATA F-31).
        assertEquals(listOf("佐藤一郎"), asked.single().poi.wikidata!!.founders)
    }

    // F-28・F-30: on a short way, the map's introduction as soon as it is made.
    @Test
    fun `a short way is introduced as soon as it can be, from the map when the AI can't`() {
        talk.on(DestinationEvent.Started(target, 250.0, 0.0, true))
        reply.complete(null)
        assertEquals("麺屋さくらは、ラーメンの店です。", said.last())
        talk.on(DestinationEvent.Near(target, 90.0, 0.0))
        assertEquals(3, said.size)
    }

    // F-31: near before halfway (riding): the introduction first.
    @Test
    fun `the introduction goes before the near turn`() {
        talk.on(DestinationEvent.Started(target, 900.0, 0.0, true))
        reply.complete("紹介")
        talk.on(DestinationEvent.Near(target, 480.0, 0.0))
        talk.on(DestinationEvent.Halfway(target, 440.0, 0.0))
        assertEquals(listOf("紹介", "麺屋さくらまで、あと 500 メートルです。北の方向です。"), said.drop(1))
    }

    // F-30・R-g: not made by arriving, it isn't said.
    @Test
    fun `an introduction not made by arriving is not said`() {
        talk.on(DestinationEvent.Started(target, 600.0, 0.0, true))
        talk.on(DestinationEvent.Halfway(target, 290.0, 0.0))
        talk.on(DestinationEvent.Arrived(target, 300_000))
        reply.complete("遅れた紹介")
        assertFalse(said.any { it == "遅れた紹介" })
        assertEquals(2, said.size)
    }

    // F-35: taken off, nothing is said and the introduction is dropped.
    @Test
    fun `taking the way off drops the introduction`() {
        talk.on(DestinationEvent.Started(target, 250.0, 0.0, true))
        talk.on(DestinationEvent.Ended(target, DestinationEvent.EndReason.CLEARED))
        reply.complete("紹介")
        assertEquals(1, said.size)
    }

    // A facility picked on the map has no tags: no introduction, and arriving is said alone.
    @Test
    fun `a facility has no introduction`() {
        talk.on(DestinationEvent.Started(toilet, 250.0, 0.0, true))
        talk.on(DestinationEvent.Arrived(toilet, 60_000))
        assertEquals(listOf("トイレへ道を出しました。北へ 250 メートル、歩いて 4 分ほどです。", "トイレに着きました。"), said)
        assertEquals(0, asked.size)
    }
}
