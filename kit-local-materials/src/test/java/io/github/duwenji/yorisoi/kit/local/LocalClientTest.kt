package io.github.duwenji.yorisoi.kit.local

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant

class LocalClientTest {
    private lateinit var server: MockWebServer
    private var tokens = mutableListOf("t1", "t2")
    private var forgotten = 0
    private lateinit var client: LocalClient

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        tokens = mutableListOf("t1", "t2")
        forgotten = 0
        client = LocalClient(server.url("/api/").toString(), object : LocalTokens {
            override suspend fun token() = tokens.first()
            override fun forget() {
                forgotten++
                tokens.removeAt(0)
            }
        })
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setBody(body)

    @Test
    fun `lists the cells it asks for, with the relay's token`() = runBlocking {
        server.enqueue(
            json(
                200,
                """{"notes":[{"id":"N1","text":"夕日がきれい","cell":"xn77h2b","spotName":"夕やけだんだん","expiresAt":"2026-11-01T03:00:00Z","mine":false}],
                   "studios":[{"id":"P1","providerName":"谷中銀座商店会","category":"event","text":"豆まき","audio":{"url":"https://a/p.m4a","durationSec":24,"bytes":196000,"contentType":"audio/mp4","sha256":"ab"},
                   "cells":["xn77h2"],"startsAt":"2026-10-31T00:00:00Z","endsAt":"2026-11-02T00:00:00Z","hours":{"from":"10:00","to":"18:00"}}],
                   "fetchedAt":"2026-10-31T05:00:00Z","refetchAfterSec":300}""",
            ),
        )
        val list = client.cells(listOf("xn77h2", "xn77h3"), notes = true, studios = emptySet())
        val request = server.takeRequest()
        assertEquals("/api/v1/local/cells?cells=xn77h2%2Cxn77h3&kinds=note", request.path)
        assertEquals("Bearer t1", request.getHeader("Authorization"))
        assertEquals(Note("N1", "夕日がきれい", "xn77h2b", "夕やけだんだん", Instant.parse("2026-11-01T03:00:00Z"), false), list.notes.single())
        assertEquals(Hours("10:00", "18:00"), list.studios.single().hours)
        assertEquals(24.0, list.studios.single().audio!!.durationSec, 0.0)
        assertNull(list.studios.single().publishers)
        assertFalse(list.studios.single().ad)
    }

    @Test
    fun `asks for the new kinds without saying the channel, and reads who may read a studio out`() = runBlocking {
        fun studio(id: String, more: String) = """{"id":"$id","providerName":"谷中銀座商店会","category":"event","text":"豆まき",
            "cells":["xn77h2"],"startsAt":"2026-10-31T00:00:00Z","endsAt":"2026-11-02T00:00:00Z",$more}"""
        val list = listOf(studio("P1", """"publishers":["sg1a"]"""), studio("P2", """"publishers":["sg1a"],"ad":true"""), studio("P3", """"publishers":"*","ad":"yes""""))
        server.enqueue(json(200, """{"notes":[],"studios":[${list.joinToString(",")}],"fetchedAt":"2026-10-31T05:00:00Z"}"""))
        val studios = client.cells(listOf("xn77h2"), notes = true, studios = StudioKind.entries.toSet()).studios
        assertEquals("/api/v1/local/cells?cells=xn77h2&kinds=note%2Cstudio%2Cstudio-designated%2Cstudio-ad", server.takeRequest().path!!.replace(",", "%2C"))
        assertEquals(listOf(setOf("sg1a"), setOf("sg1a"), emptySet()), studios.map { it.publishers })
        assertEquals(listOf(false, true, true), studios.map { it.ad })
    }

    @Test
    fun `opens a new session once when the token is unknown`() = runBlocking {
        server.enqueue(json(401, """{"code":"token_invalid"}"""))
        server.enqueue(json(201, """{"id":"N1","expiresAt":"2026-11-01T03:00:00Z","remainingToday":9}"""))
        val placed = client.placeNote("夕日", "xn77h2b", null, NoteTtl.DAY, 1)
        assertEquals(9, placed.remainingToday)
        assertEquals(1, forgotten)
        server.takeRequest()
        val retry = server.takeRequest()
        assertEquals("Bearer t2", retry.getHeader("Authorization"))
        val body = JSONObject(retry.body.readUtf8())
        assertEquals("24h", body.getString("ttl"))
        assertFalse(body.has("spotName"))
    }

    @Test
    fun `reports the studio's code, with until and resetsAt`() = runBlocking {
        server.enqueue(json(403, """{"code":"author_banned","until":"2026-12-01T00:00:00Z"}"""))
        try {
            client.placeNote("x", "xn77h2b", null, NoteTtl.HOUR, 1)
            fail()
        } catch (e: LocalException) {
            assertEquals("author_banned", e.code)
            assertEquals(Instant.parse("2026-12-01T00:00:00Z"), e.until)
            assertEquals("この端末からは一言を置けません", e.message)
        }
        // WAF's 429 has no problem body.
        server.enqueue(MockResponse().setResponseCode(429).setBody("Too Many Requests"))
        try {
            client.cells(listOf("xn77h2"), notes = true, studios = setOf(StudioKind.OPEN))
            fail()
        } catch (e: LocalException) {
            assertEquals("too_many_requests", e.code)
        }
    }

    @Test
    fun `sends reactions and reads my notes with their approximate counts`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(202))
        client.reactions(listOf(Ref.note("N1"), Ref.studio("P1", "sc1x/tokyo-guide")), listOf(Ref.studio("P1")), listOf("N1"))
        val sent = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("studio", sent.getJSONArray("heard").getJSONObject(1).getString("type"))
        assertEquals("N1", sent.getJSONArray("liked").getString(0))
        // The channel goes with a studio heard, and nothing in its place without one (REQ-STUDIO D-26).
        assertEquals("sc1x/tokyo-guide", sent.getJSONArray("heard").getJSONObject(1).getString("channel"))
        assertFalse(sent.getJSONArray("heard").getJSONObject(0).has("channel"))
        assertFalse(sent.getJSONArray("opened").getJSONObject(0).has("channel"))

        server.enqueue(
            json(200, """{"notes":[{"id":"N1","text":"x","cell":"xn77h2b","expiresAt":"2026-11-01T03:00:00Z","state":"active","heard":{"atLeast":3},"likes":null}],"remainingToday":7}"""),
        )
        val (mine, left) = client.myNotes()
        assertEquals(Approx(3), mine.single().heard)
        assertNull(mine.single().likes)
        assertEquals(7, left)
    }

    @Test
    fun `reads the terms without a token`() = runBlocking {
        server.enqueue(json(200, """{"version":1,"url":"https://example.org/terms","updatedAt":""}"""))
        assertEquals(Terms(1, "https://example.org/terms"), client.terms())
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `cuts spoken notes at 60 characters`() {
        assertEquals(60, NoteRecognizer.fit("あ".repeat(80)).length)
        assertTrue(NoteRecognizer.fit("短い").length == 2)
    }
}
