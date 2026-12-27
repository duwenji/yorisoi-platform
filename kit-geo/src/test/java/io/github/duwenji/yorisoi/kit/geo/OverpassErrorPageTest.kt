package io.github.duwenji.yorisoi.kit.geo

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** A server that answers 200 with an error page instead of JSON is a failed server, not an answer. */
class OverpassErrorPageTest {
    private val asked = mutableListOf<String>()

    private fun client(jsonFrom: Set<String>) = OverpassClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            val host = chain.request().url.host
            asked += host
            val (body, type) = if (host in jsonFrom) JSON to "application/json" else PAGE to "text/html; charset=utf-8"
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody(type.toMediaType())).build()
        }.build(),
    )

    @Test
    fun `an error page with 200 falls through to the next server`() = runBlocking {
        val found = client(jsonFrom = setOf("overpass.private.coffee")).search(35.0, 139.0)
        assertEquals(listOf("浅草寺"), found.spots.map { it.name })
        assertEquals(2, asked.size)
    }

    @Test
    fun `error pages from every server are an IOException that tells the error`() = runBlocking {
        try {
            client(jsonFrom = emptySet()).search(35.0, 139.0)
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message, e.message!!.contains("not JSON (Error: runtime error: open64: 2 No such file or directory"))
        }
    }

    private companion object {
        const val JSON = """{"elements":[{"type":"node","id":1,"lat":35.0,"lon":139.0,"tags":{"name":"浅草寺","historic":"yes"}}]}"""

        val PAGE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Strict//EN"
                "http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd">
            <html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en" lang="en">
            <head><title>OSM3S Response</title></head>
            <body>
            <p>The data included in this document is from www.openstreetmap.org. The data is made available under ODbL.</p>
            <p><strong style="color:#FF0000">Error</strong>: runtime error: open64: 2 No such file or directory /opt/osm/db//osm3s_osm_base Unix_Socket::7 </p>
            </body>
            </html>
        """.trimIndent()
    }
}
