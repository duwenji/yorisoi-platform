package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.kit.requests.Mover
import io.github.duwenji.yorisoi.kit.requests.Request
import io.github.duwenji.yorisoi.kit.requests.RequestKind
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.URLDecoder

/** The places for a request, from the tiles' errand and base layers, and Overpass when they can't be had (REQ-REQUESTS F-5). */
class RequestPlacesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val from = LatLon(35.0, 139.0)
    private val here = Geohash.encode(35.0, 139.0, 5)

    /** How the fake tile server answers each layer: 200, 404 or 500. */
    private val status = mutableMapOf("base" to 200, "errands" to 200)
    private val tileRequests = mutableListOf<String>()
    private val overpassQueries = mutableListOf<String>()
    private var overpassFails = false

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
        if ("overpass" in request.url.host || "mail.ru" in request.url.host) {
            val body = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            overpassQueries += URLDecoder.decode(body.removePrefix("data="), "UTF-8")
            if (overpassFails) return@addInterceptor builder.code(504).message("Timeout").body("".toResponseBody(null)).build()
            val answer = """{"elements":[
                {"type":"node","id":31,"lat":35.002,"lon":139.0,"tags":{"name":"Overpass のそば","amenity":"restaurant","cuisine":"soba"}},
                {"type":"way","id":32,"center":{"lat":35.001,"lon":139.0},"tags":{"name":"牛丼チェーン","amenity":"fast_food","brand":"牛丼"}},
                {"type":"node","id":33,"lat":35.001,"lon":139.0,"tags":{"amenity":"toilets"}},
                {"type":"node","id":34,"lat":35.001,"lon":139.0,"tags":{"amenity":"restaurant"}}
            ]}"""
            return@addInterceptor builder.code(200).message("OK").body(answer.toResponseBody("application/json".toMediaType())).build()
        }
        val path = request.url.encodedPath
        tileRequests += path
        val (layer, file) = path.removePrefix("/v1/").split('/')
        val hash = file.removeSuffix(".json")
        when (status.getValue(layer)) {
            404 -> builder.code(404).message("Not Found").body("".toResponseBody(null)).build()
            500 -> builder.code(500).message("Error").body("".toResponseBody(null)).build()
            else -> builder.code(200).message("OK").header("ETag", "\"1\"").body(tile(layer, hash).toResponseBody("application/json".toMediaType())).build()
        }
    }.build()

    private fun tile(layer: String, hash: String): String {
        val head = """"format":"yorisoi-spot-tile","version":1,"layer":"$layer","tile":"$hash","osmTimestamp":"2026-12-16T00:00:00Z","generatedAt":"2026-12-17T00:00:00Z","license":"ODbL-1.0","attribution":"© OpenStreetMap contributors""""
        val mine = hash == here
        return if (layer == "base") {
            val facilities = if (!mine) "" else listOf(
                """{"id":"node/10","kind":"TOILETS","lat":35.003,"lon":139.0}""",
                """{"id":"node/11","kind":"BENCH","lat":35.0005,"lon":139.0}""",
                """{"id":"node/12","kind":"CONVENIENCE_STORE","lat":35.002,"lon":139.0,"name":"コンビニ"}""",
            ).joinToString(",")
            """{$head,"spots":[],"facilities":[$facilities],"signals":[]}"""
        } else {
            val errands = if (!mine) "" else listOf(
                """{"id":"node/20","lat":35.002,"lon":139.0,"tags":{"name":"喫茶","amenity":"cafe","opening_hours":"24/7"}}""",
                """{"id":"node/21","lat":35.001,"lon":139.0,"tags":{"name":"牛丼チェーン","amenity":"fast_food","brand":"牛丼"},"wikidata":{"id":"Q1","inception":"1899","founders":["松田栄吉"]}}""",
                """{"id":"node/22","lat":35.0,"lon":139.001,"tags":{"name":"駅","railway":"station"}}""",
                // About 1.1km north: out of a walker's 800m.
                """{"id":"node/23","lat":35.010,"lon":139.0,"tags":{"name":"遠くの食堂","amenity":"restaurant"}}""",
            ).joinToString(",")
            """{$head,"errands":[$errands]}"""
        }
    }

    private val cache by lazy { SpotCache(folder.newFolder("spots")) }

    private fun repository(tiles: Boolean = true) = SpotRepository(
        OverpassClient(http), cache = cache,
        tiles = if (tiles) SpotTiles("https://tiles.example/", "test/1", http) else null,
    )

    private fun ids(r: RequestPlaces) = r.places.map { it.id }

    @Test
    fun `a meal comes from the errand layer, chains too, nearest first and within the range`() = runBlocking {
        val found = repository().placesFor(Request.of(RequestKind.MEAL, Mover.WALK), from)
        assertEquals(listOf("node/21"), ids(found))
        assertEquals(SpotSource.TILES, found.source)
        // Only the errand layer: a meal needs no facilities.
        assertTrue(tileRequests.isNotEmpty() && tileRequests.all { it.startsWith("/v1/errands/") })
        assertTrue(overpassQueries.isEmpty())
        val chain = found.places.single()
        assertEquals("牛丼チェーン", chain.name)
        assertEquals(0.0, chain.bearingDeg!!, 1.0)
        assertEquals(111.0, chain.distanceM, 2.0)
    }

    /** REQ-WIKIDATA F-31: the errand layer's Wikidata values, for the introduction of the place the user heads for. */
    @Test
    fun `a place found keeps the errand layer's Wikidata values by its id`() = runBlocking {
        val spots = repository()
        assertNull(spots.wikidataOf("node/21"))
        spots.placesFor(Request.of(RequestKind.MEAL, Mover.WALK), from)
        assertEquals(listOf("松田栄吉"), spots.wikidataOf("node/21")!!.founders)
        assertNull(spots.wikidataOf("node/20"))
    }

    @Test
    fun `the range widened reaches farther`() = runBlocking {
        val found = repository().placesFor(Request.of(RequestKind.MEAL, Mover.WALK).widened(), from)
        assertEquals(listOf("node/21", "node/23"), ids(found))
    }

    @Test
    fun `a toilet comes from the base layer only, said by its kind`() = runBlocking {
        val found = repository().placesFor(Request.of(RequestKind.TOILETS, Mover.WALK), from)
        assertEquals(listOf("node/10"), ids(found))
        assertTrue(tileRequests.all { it.startsWith("/v1/base/") })
        val toilet = found.places.single()
        assertNull(toilet.name)
        assertEquals("トイレ", toilet.label!!.ja)
        assertTrue(toilet.tags.isEmpty())
    }

    @Test
    fun `a rest takes the benches and the cafes from both layers`() = runBlocking {
        val found = repository().placesFor(Request.of(RequestKind.REST, Mover.WALK), from)
        assertEquals(listOf("node/11", "node/20"), ids(found))
    }

    @Test
    fun `when the errand layer isn't served, Overpass is asked for the kind only`() = runBlocking {
        // Production's tiles before the errand layer is made: 404.
        status["errands"] = 404
        val found = repository().placesFor(Request.parse("meal", listOf("cuisine" to "soba"), null, emptyList(), Mover.WALK)!!, from)
        assertEquals(SpotSource.NETWORK, found.source)
        assertEquals(listOf("node/31"), ids(found).filter { it == "node/31" })
        val query = overpassQueries.single()
        assertTrue(query, "[\"amenity\"~\"^(fast_food|food_court|restaurant)$\"]" in query)
        assertTrue(query, "cuisine" in query && "soba" in query)
        // With a condition, no facilities are asked for.
        assertFalse(query, "toilets" in query)
    }

    @Test
    fun `Overpass's answer keeps the kind's places and facilities, and drops the unnamed`() = runBlocking {
        val found = repository(tiles = false).placesFor(Request.of(RequestKind.MEAL, Mover.WALK), from)
        assertEquals(listOf("way/32", "node/31"), ids(found))
        val toilets = repository(tiles = false).placesFor(Request.of(RequestKind.TOILETS, Mover.WALK), from)
        assertEquals(listOf("node/33"), ids(toilets))
    }

    @Test
    fun `when neither can be had, the search failed`() = runBlocking {
        status["errands"] = 500
        overpassFails = true
        val found = repository().placesFor(Request.of(RequestKind.MEAL, Mover.WALK), from)
        assertTrue(found.failed)
        assertTrue(found.places.isEmpty())
    }

    @Test
    fun `the spots' search never asks for the errand layer`() = runBlocking {
        repository().search(35.0, 139.0)
        assertTrue(tileRequests.isNotEmpty() && tileRequests.none { it.startsWith("/v1/errands/") })
    }

    @Test
    fun `every facility a request names is one of kit-geo's kinds`() {
        for (kind in RequestKind.entries) {
            assertEquals(kind.name, kind.facilities, RequestSearch.facilityKinds(kind).map { it.name }.toSet())
        }
    }

    @Test
    fun `a range wider than a tile reaches every tile around`() {
        val cells = Geohash.cells(35.0, 139.0, 4000.0, 5).toSet()
        // A geohash of 5 characters is about 4km wide here: the circle reaches the tiles around on every side.
        for ((dLat, dLon) in listOf(0.0 to 0.0, 0.035 to 0.0, -0.035 to 0.0, 0.0 to 0.043, 0.0 to -0.043, 0.035 to 0.043)) {
            assertTrue("$dLat,$dLon", Geohash.encode(35.0 + dLat, 139.0 + dLon, 5) in cells)
        }
        assertEquals(Geohash.covering(35.0, 139.0, 600.0, 5).toSet(), Geohash.cells(35.0, 139.0, 600.0, 5).toSet())
    }
}
