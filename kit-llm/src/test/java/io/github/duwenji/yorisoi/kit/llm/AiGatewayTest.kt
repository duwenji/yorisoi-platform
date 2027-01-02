package io.github.duwenji.yorisoi.kit.llm

import io.github.duwenji.yorisoi.core.text.AppLanguage
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The AI however it is reached: set up or not, within the day's limit, replies cleaned (AI-ROLES H-6, H-9). */
class AiGatewayTest {
    private val server = MockWebServer().apply { start() }
    private val usage = AiUsage(object : UsageStore {
        var saved: Pair<String, Int>? = null
        override fun read() = saved
        override fun write(day: String, count: Int) {
            saved = day to count
        }
    })
    private var connection = AiConnection(AiRoute.OWN_KEY, Provider.CUSTOM, "key", "model", server.url("/v1").toString(), dailyLimit = 2)
    private val calls = mutableListOf<AiCall>()
    private val gateway = AiGateway({ connection }, usage, relay = null).apply { onCall = { calls += it } }

    @After
    fun stop() = server.shutdown()

    private fun reply(text: String) = server.enqueue(
        MockResponse().setBody(JSONObject().put("choices", listOf(JSONObject().put("message", JSONObject().put("content", text)))).toString()),
    )

    private fun unavailable(block: suspend () -> Unit) = runBlocking {
        try {
            block()
            fail("no call should have been made")
        } catch (e: AiUnavailableException) {
            // As meant.
        }
    }

    @Test
    fun `a reply comes back without the stage directions, and the call is recorded`() = runBlocking {
        reply("（明るい声で）いい風ですね。")
        assertEquals("いい風ですね。", gateway.generate(Purpose.CHAT, "system", "user"))
        assertEquals(1, calls.size)
        assertEquals("（明るい声で）いい風ですね。", calls.single().reply)
        assertEquals("model", calls.single().model)
    }

    @Test
    fun `a simplified character in a Japanese reply is put to its Japanese form, a Chinese reply keeps it`() = runBlocking {
        reply("ちょっと不思議な博物馆が近づいてきますよ。")
        assertEquals("ちょっと不思議な博物館が近づいてきますよ。", gateway.generate(Purpose.CHAT, "system", "user"))
        assertEquals("ちょっと不思議な博物馆が近づいてきますよ。", calls.single().reply)
        gateway.language = { AppLanguage.ZH_HANS }
        reply("前面就是博物馆。")
        assertEquals("前面就是博物馆。", gateway.generate(Purpose.CHAT, "system", "user"))
    }

    @Test
    fun `a reply with contact details is recorded as such, the caller decides`() = runBlocking {
        reply("詳しくは https://example.com で")
        gateway.generate(Purpose.GUIDE, "system", "user")
        assertEquals("a URL", calls.single().violation)
        assertEquals("guide", calls.single().kind)
    }

    @Test
    fun `in another app language the instruction is added at the end, and a Japanese reply is unusable`() = runBlocking {
        gateway.language = { AppLanguage.EN }
        reply("ここは浅草寺です。とても古いお寺で、多くの人が訪れます。")
        gateway.generate(Purpose.GUIDE, "system", "user")
        assertTrue(calls.single().system.startsWith("system\n\n答えはすべて英語で話す。"))
        assertEquals("user\n\n（答えは英語だけで話す。印や番号は付けない）", calls.single().user)
        assertEquals(OutputCheck.OTHER_LANGUAGE, calls.single().violation)
        // The preparer's hints stay as the pages are.
        reply("- 浅草寺は628年に建てられた")
        gateway.generate(Purpose.HINTS, "system", "user")
        assertEquals("system", calls.last().system)
        assertEquals("user", calls.last().user)
    }

    @Test
    fun `the readings given are of the names in the request, not of an example in the instructions`() = runBlocking {
        gateway.language = { AppLanguage.EN }
        gateway.readings = mapOf("台東" to "たいとう", "亀戸" to "かめいど")
        reply("This is Kameido, on the east side of the river.")
        gateway.generate(Purpose.CHAT, "情報源の名前（台東区の文化財一覧など）を添える", "いまいる町: 亀戸")
        assertTrue(calls.single().user, calls.single().user.startsWith("いまいる町: 亀戸\n\n（名前の読み: 亀戸=かめいど）\n\n"))
    }

    @Test
    fun `the user's words go to the request prompt as they are, counted, and the JSON comes back untouched`() = runBlocking {
        gateway.language = { AppLanguage.KO }
        val json = "```json\n{\"kind\": \"meal\", \"conditions\": [], \"within_minutes\": null, \"unsupported\": []}\n```"
        reply(json)
        assertEquals(json, gateway.readRequest("배고파"))
        val call = calls.single()
        assertEquals("request", call.kind)
        assertTrue(call.system.contains("JSON だけを出します"))
        assertFalse(call.system.contains("{{"))
        assertEquals("배고파", call.user)
        assertEquals(null, call.violation)
        // Counted like any call (D-11), and cut at 500 characters.
        reply(json)
        gateway.readRequest("あ".repeat(600))
        assertEquals(500, calls.last().user.length)
        unavailable { gateway.readRequest("お腹すいた") }
    }

    @Test
    fun `the reminder keeps the marks only when the system prompt or the request asks for them`() = runBlocking {
        gateway.language = { AppLanguage.EN }
        reply("Here is Sensō-ji.")
        gateway.generate(Purpose.GUIDE, "続きは「続き：」の後に書く", "user")
        assertEquals("user\n\n（答えは英語だけで話す。印は指示にある形のまま日本語で書く）", calls.single().user)
    }

    @Test
    fun `a reply written before the app's language changed is not returned, but the call is recorded`() = runBlocking {
        var language = AppLanguage.JA
        gateway.language = { language }
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                // The user picks English while the AI is writing.
                language = AppLanguage.EN
                return MockResponse().setBody(
                    JSONObject().put("choices", listOf(JSONObject().put("message", JSONObject().put("content", "ここは浅草寺です。")))).toString(),
                )
            }
        }
        try {
            gateway.generate(Purpose.CHAT, "system", "user")
            fail("the reply in Japanese should not be returned")
        } catch (e: LanguageChangedException) {
            assertEquals(AppLanguage.JA, e.askedIn)
            assertEquals(AppLanguage.EN, e.now)
        }
        assertEquals("ここは浅草寺です。", calls.single().reply)
        assertTrue(calls.single().error!!.contains("changed"))
        // Hints are in Japanese whatever the app's language, so they come back though it changes again.
        language = AppLanguage.JA
        assertEquals("ここは浅草寺です。", gateway.generate(Purpose.HINTS, "system", "user"))
    }

    @Test
    fun `the user's key is called up to the day's limit`() {
        reply("一")
        reply("二")
        runBlocking {
            gateway.generate(Purpose.CHAT, "s", "u")
            gateway.generate(Purpose.CHAT, "s", "u")
        }
        assertTrue(gateway.limitReached())
        unavailable { gateway.generate(Purpose.CHAT, "s", "u") }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `nothing is called without an AI set up`() {
        connection = connection.copy(apiKey = "")
        assertFalse(gateway.isConfigured)
        unavailable { gateway.generate(Purpose.CHAT, "s", "u") }
        // The operator's AI needs a relay in the build.
        connection = AiConnection(AiRoute.OPERATOR)
        assertFalse(gateway.isConfigured)
        unavailable { gateway.generate(Purpose.CHAT, "s", "u") }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `the operator's AI is named as such`() {
        assertEquals(AiConnection.operatorAiName, AiConnection(AiRoute.OPERATOR).name)
        assertEquals("deepseek-chat", AiConnection(AiRoute.OWN_KEY, Provider.DEEPSEEK).name)
    }
}
