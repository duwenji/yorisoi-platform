package io.github.duwenji.yorisoi.kit.geo

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** The tiles' time limits let a tile come over a weak mobile link (API-SPOT-TILES; TabiGuide 1.7.0, 2026-12-23). */
class SpotTilesHttpTest {
    private val server = MockWebServer().apply { start() }

    @After
    fun stop() = server.shutdown()

    @Test
    fun `a tile that takes longer than ten seconds to come is still had`() {
        // 110 KB at 10 KB a second: about 11 seconds, past the 10-second limit that cut such tiles short.
        val body = Buffer().write(ByteArray(110 * 1024) { 'a'.code.toByte() })
        server.enqueue(MockResponse().setBody(body).throttleBody(10 * 1024L, 1, TimeUnit.SECONDS))
        val started = System.nanoTime()
        spotTilesHttp().build().newCall(Request.Builder().url(server.url("/v1/base/xn77h.json")).build()).execute().use { res ->
            assertEquals(110 * 1024, res.body!!.bytes().size)
        }
        val seconds = (System.nanoTime() - started) / 1_000_000_000.0
        assertTrue("came in $seconds s, too quickly to show anything", seconds > 10)
    }
}
