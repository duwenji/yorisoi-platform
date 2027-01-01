package io.github.duwenji.yorisoi.kit.local

import io.github.duwenji.yorisoi.kit.llm.IntegrityTokenProvider
import io.github.duwenji.yorisoi.kit.llm.RelayApp
import io.github.duwenji.yorisoi.kit.llm.RelayClient
import io.github.duwenji.yorisoi.kit.llm.RelaySessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant

/** Without a session of the operator's AI, the studio fails as the studio does, and the walk goes on. */
class RelayTokensTest {
    private lateinit var relay: MockWebServer

    @Before
    fun setUp() {
        relay = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = relay.shutdown()

    private object NoSession : RelaySessionStore {
        override fun installId() = "00000000-0000-4000-8000-000000000000"
        override fun session(): Pair<String, Instant>? = null
        override fun saveSession(token: String, expiresAt: Instant) = Unit
        override fun clearSession() = Unit
    }

    private fun client(integrity: IntegrityTokenProvider? = null) = LocalClient(
        "http://localhost:1/",
        RelayTokens(RelayClient(relay.url("/").toString(), RelayApp("app", 1), NoSession, integrity)),
    )

    private fun codeOf(client: LocalClient): String = runBlocking {
        try {
            client.cells(listOf("xn77h2"), notes = true, studios = emptySet())
            error("no failure")
        } catch (e: LocalException) {
            e.code
        }
    }

    private fun challenge() = relay.enqueue(MockResponse().setBody("""{"nonce":"n"}"""))

    @Test
    fun `a refused session is the studio's failure, with the relay's code`() {
        challenge()
        relay.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"integrity_failed"}"""))
        assertEquals("integrity_failed", codeOf(client()))
    }

    @Test
    fun `an unreachable relay is the studio's network failure`() {
        val client = client()
        relay.shutdown()
        assertEquals("network", codeOf(client))
    }

    @Test
    fun `a failure of Play Integrity itself is the studio's failure`() {
        challenge()
        assertEquals("upstream_error", codeOf(client { throw IllegalStateException("Play services") }))
    }

    @Test
    fun `a cancelled walk stays cancelled`() = runBlocking {
        challenge()
        try {
            client { throw CancellationException("walk ended") }.cells(listOf("xn77h2"), notes = true, studios = emptySet())
            fail()
        } catch (e: CancellationException) {
            assertEquals("walk ended", e.message)
        }
    }
}
