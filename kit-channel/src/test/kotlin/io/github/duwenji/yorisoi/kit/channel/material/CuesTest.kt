package io.github.duwenji.yorisoi.kit.channel.material

import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.core.format.material.CollectionCheck
import io.github.duwenji.yorisoi.core.format.material.CollectionValidator
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.format.material.ProducerDescriptor
import io.github.duwenji.yorisoi.kit.channel.remote.TestChannels
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.StationSource
import io.github.duwenji.yorisoi.core.format.CollectionStatus
import io.github.duwenji.yorisoi.core.format.CueEvent
import io.github.duwenji.yorisoi.core.format.material.Grants
import io.github.duwenji.yorisoi.core.format.ListedCollection
import io.github.duwenji.yorisoi.core.format.PackageArchive
import io.github.duwenji.yorisoi.core.format.PackageRef
import io.github.duwenji.yorisoi.core.format.PresentAs
import io.github.duwenji.yorisoi.core.format.RejectCode
import io.github.duwenji.yorisoi.core.format.StationCheck
import io.github.duwenji.yorisoi.core.format.StationValidator
import io.github.duwenji.yorisoi.core.format.Trigger
import io.github.duwenji.yorisoi.kit.channel.remote.TestPublisher
import io.github.duwenji.yorisoi.kit.channel.remote.TinkEd25519
import io.github.duwenji.yorisoi.kit.channel.remote.sha256
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import io.github.duwenji.yorisoi.kit.channel.ChannelMaterials

/** A third party's cues on the walk: which fire, and what each presentation comes to. */
class CuesTest {
    private val publisher = TestPublisher()
    private val producer = TestPublisher()
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val day1 = java.time.ZonedDateTime.of(2026, 10, 11, 10, 0, 0, 0, tokyo).toInstant().toEpochMilli()
    private val hachimangu = TestSpot("way/123456", "鶴岡八幡宮", 35.3260, 139.5565, "shrine")

    /** The app has found the shrine the cues name. */
    private val found = SpotLocator { osm -> SpotPlace(hachimangu.lat, hachimangu.lon).takeIf { osm == hachimangu.id } }

    private val ownImage = png(1)
    private val gate = png(2)
    private val photo = png(3)

    private class Memory : CueMemory {
        val shown = HashMap<String, Long>()
        override fun lastShown(key: String) = shown[key]
        override fun record(key: String, at: Long) {
            shown[key] = at
        }
    }

    /** A built-in producer that answers [text] (or nothing), standing in for the AI and the fixed lines. */
    private class Fixed(override val descriptor: ProducerDescriptor, val text: String?) : Producer {
        override suspend fun produce(request: MaterialRequest): MaterialResult =
            text?.let { MaterialResult.Ready(Material(MaterialType.TEXT, Content.Text(it), descriptor.id)) } ?: MaterialResult.None
    }

    private fun builtIns(ai: String? = "AI の解説です。") = Producers(
        listOf(Fixed(BuiltInProducers.AI_GUIDE, ai), Fixed(BuiltInProducers.FALLBACK_TEXT, "決まった解説です。")),
        log = { _, _ -> },
    )

    private fun ext(id: String, bytes: ByteArray) = JSONObject().put("id", id).put("type", "image").put("url", "https://cdn.example/$id.png")
        .put("sha256", sha256(bytes)).put("size", bytes.size).put("mime", "image/png").put("alt", "代替テキスト $id")
        .put("credit", JSONObject().put("author", "鎌倉市観光協会").put("license", "permission"))

    private val about = JSONObject().put("type", "spot").put("osm", "way/999").put("name", "鶴岡八幡宮").put("lat", 35.3262).put("lon", 139.5566)

    private fun cue(id: String, trigger: JSONObject, vararg present: JSONObject, repeat: String? = null, narration: String? = null) =
        JSONObject().put("id", id).put("trigger", trigger).put("present", JSONArray(present.toList())).putOpt("repeat", repeat).putOpt("narration", narration)

    private fun speak(vararg source: String) = JSONObject().put("as", "speak").put("source", JSONArray(source.toList()))
    private fun card(vararg source: String) = JSONObject().put("as", "card").put("source", JSONArray(source.toList()))

    private val spotTrigger = JSONObject().put("type", "spot").put("osm", "way/123456").put("name", "鶴岡八幡宮")
    private val pointTrigger = JSONObject().put("type", "point").put("lat", 35.3251).put("lon", 139.5562).put("radiusM", 40)

    private fun station(
        cues: JSONArray, stored: Map<String, ByteArray> = mapOf(sha256(photo) to photo, sha256(gate) to gate), usable: Boolean = true,
    ): Station {
        val manifest = JSONObject()
            .put("resources", JSONArray()
                .put(JSONObject().put("id", "intro").put("type", "text").put("file", "resources/text/intro.md"))
                .put(JSONObject().put("id", "old-photo").put("type", "image").put("file", "resources/img/old.png").put("alt", "明治時代の本宮")
                    .put("credit", JSONObject().put("author", "不明").put("license", "PD")))
                .put(ext("gate", gate)))
            .put("cues", cues)
        // A collection no cue uses is turned away (bad_cue), so it's declared only when used.
        if ("kamakura" in cues.toString()) manifest.put("collections", JSONArray().put(JSONObject().put("as", "kamakura").put("id", "kamakura-guide").put("minVersion", 1)))
        val zip = publisher.packageZip(
            "kamakura-history", 1, manifest,
            mapOf("resources/text/intro.md" to "源頼朝が今の場所に移しました。\n".toByteArray(), "resources/img/old.png" to ownImage),
        )
        val pkg = (StationValidator.checkArchive(zip, null, TinkEd25519, mediaStage = 1) as StationCheck.Ok).station
        val col = producer.collectionZip(
            "kamakura-guide", 1,
            JSONArray()
                .put(JSONObject().put("id", "long").put("type", "text").put("file", "resources/text/long.md").put("about", about))
                .put(JSONObject().put("id", "short").put("type", "text").put("file", "resources/text/short.md").put("about", about))
                .put(ext("photo", photo).put("about", about)),
            mapOf("resources/text/long.md" to "長".repeat(300).plus("\n").toByteArray(), "resources/text/short.md" to "本宮は石段の上にあります。\n".toByteArray()),
        )
        val colPkg = (CollectionValidator.checkArchive(col, null, TinkEd25519) as CollectionCheck.Ok).collection
        val listed = ListedCollection(
            "kamakura-guide", 1, producer.accountId, "鎌倉市観光協会", null, "鎌倉音声ガイド", "寺社の解説と写真",
            listOf("text", "image"), photo.size.toLong(), listOf("history"), listOf("xn7"), Grants.EVERYONE,
            PackageRef("https://x/col.zip", sha256(col), col.size, 1), java.time.Instant.EPOCH, mapOf("sanpoguide" to 1),
        )
        val status = if (usable) CollectionStatus.Usable(listed, colPkg) else CollectionStatus.Unusable(RejectCode.COLLECTION_NOT_LISTED, "revoked")
        val materials = ChannelMaterials(
            pkg.media, mapOf("kamakura" to status), PackageArchive.open(zip),
            if (usable) mapOf("kamakura" to PackageArchive.open(col)) else emptyMap(), stored::get,
        )
        return Station(pkg, TestChannels.standard(), "p/kamakura-history@1", id = "p/kamakura-history",
            source = StationSource("p", "提供元", "鎌倉歴史散歩の会"), materials = materials)
    }

    private fun present(station: Station, fire: CueFire, ai: String? = "AI の解説です。") = runBlocking {
        CuePresenter(builtIns(ai), stage = 1, log = { _, _ -> }).present(fire, station, MaterialContext(station))
    }

    private fun text(m: Material) = (m.content as Content.Text).text

    @Test
    fun `a spot of the cue's name fires it only near the spot of its id (API-CHANNEL-PACKAGE spot name)`() {
        val station = station(JSONArray().put(cue("walk", spotTrigger, speak("self#intro"))))
        val media = station.materials!!.media
        // Another place of that name 400m off (a station named after the shrine) is not the one meant.
        val station400 = hachimangu.copy(id = "node/42", lat = hachimangu.lat + 0.0036)
        assertNull(CueFinder(Memory(), found).spot(station.id, media, station400, mutableSetOf(), day1))
        // Within 200m it is (the area and the node of one place).
        val node = hachimangu.copy(id = "node/43", lat = hachimangu.lat + 0.0009)
        assertEquals("walk", CueFinder(Memory(), found).spot(station.id, media, node, mutableSetOf(), day1)?.cue?.id)
        // Where the app hasn't found the spot of the cue's id, a spot of its name isn't matched; its id still is.
        val unknown = SpotLocator { null }
        assertNull(CueFinder(Memory(), unknown).spot(station.id, media, node, mutableSetOf(), day1))
        assertEquals("walk", CueFinder(Memory(), unknown).spot(station.id, media, hachimangu, mutableSetOf(), day1)?.cue?.id)
    }

    @Test
    fun `a spot cue fires by the spot's id or name, as often as its repeat allows`() {
        val station = station(JSONArray()
            .put(cue("walk", spotTrigger, speak("self#intro")))
            .put(cue("day", JSONObject().put("type", "spot").put("osm", "node/1").put("name", "高徳院"), speak("self#intro"), repeat = "oncePerDay"))
            .put(cue("ever", pointTrigger, speak("self#intro"), repeat = "once")))
        val media = station.materials!!.media
        val memory = Memory()
        val finder = CueFinder(memory, found) { tokyo }
        val walk = mutableSetOf<String>()

        val fire = finder.spot(station.id, media, hachimangu, walk, day1)!!
        assertEquals("walk", fire.cue.id)
        // The area and the node of one place have different ids; the name finds it.
        assertEquals("walk", finder.spot(station.id, media, hachimangu.copy(id = "node/42"), walk, day1)?.cue?.id)
        assertNull(finder.spot(station.id, media, hachimangu.copy(id = "node/42", name = "白旗神社"), walk, day1))
        finder.record(fire, walk, day1)
        assertNull(finder.spot(station.id, media, hachimangu, walk, day1))
        assertNotNull(finder.spot(station.id, media, hachimangu, mutableSetOf(), day1))
        assertTrue(memory.shown.isEmpty())

        val kotokuin = TestSpot("node/1", "高徳院", 35.3167, 139.5359, "temple")
        val daily = finder.spot(station.id, media, kotokuin, walk, day1)!!
        finder.record(daily, walk, day1)
        assertNull(finder.spot(station.id, media, kotokuin, mutableSetOf(), day1 + 3_600_000))
        assertNotNull(finder.spot(station.id, media, kotokuin, mutableSetOf(), day1 + 86_400_000))

        // A point fires inside its radius, and once means once on this device.
        assertNull(finder.point(station.id, media, 35.3260, 139.5565, walk, day1))
        val inside = finder.point(station.id, media, 35.3252, 139.5562, walk, day1)!!
        finder.record(inside, walk, day1)
        assertNull(finder.point(station.id, media, 35.3252, 139.5562, mutableSetOf(), day1 + 30 * 86_400_000L))
    }

    @Test
    fun `event cues fire on their event`() {
        val station = station(JSONArray()
            .put(cue("hello", JSONObject().put("type", "event").put("event", "start"), speak("self#intro")))
            .put(cue("bye", JSONObject().put("type", "event").put("event", "finish"), speak("self#intro"))))
        val finder = CueFinder(Memory(), found) { tokyo }
        val fires = finder.events(station.id, station.materials!!.media, CueEvent.START, Subject.None, emptySet(), day1)
        assertEquals(listOf("hello"), fires.map { it.cue.id })
    }

    @Test
    fun `each presentation takes the first candidate that gives what it can show`() {
        val station = station(JSONArray().put(cue(
            "hachimangu", spotTrigger,
            speak("self#intro"),
            card("kamakura#photo", "self#old-photo"),
            JSONObject().put("as", "sheet").put("sources", JSONArray().put("self#gate").put("kamakura")),
        )))
        val fire = CueFinder(Memory(), found).spot(station.id, station.materials!!.media, hachimangu, emptySet(), day1)!!
        val shown = present(station, fire)

        assertEquals(listOf(PresentAs.SPEAK, PresentAs.CARD, PresentAs.SHEET), shown.map { it.presentAs })
        assertEquals("源頼朝が今の場所に移しました。", text(shown[0].items.single()))
        val card = shown[1].items.single()
        assertArrayEquals(photo, (card.content as Content.EncodedImage).bytes)
        assertEquals("鎌倉市観光協会", card.credit?.via)
        assertEquals("代替テキスト photo", card.alt)
        // By subject: the collection's first resource about this spot (matched by name nearby) that a sheet can show.
        assertArrayEquals(gate, (shown[2].items[0].content as Content.EncodedImage).bytes)
        assertEquals("長".repeat(300), text(shown[2].items[1]))
    }

    @Test
    fun `material not on the device, an unusable collection or too long a text falls to the next candidate`() {
        val cues = JSONArray().put(cue("hachimangu", spotTrigger, card("kamakura#photo", "self#old-photo"), card("kamakura", "builtin:ai-guide", "builtin:fallback-text")))
        // The photo wasn't fetched (a metered network): the channel's own photo stands in.
        val notFetched = station(cues, stored = emptyMap())
        val fire = CueFinder(Memory(), found).spot(notFetched.id, notFetched.materials!!.media, hachimangu, emptySet(), day1)!!
        val shown = present(notFetched, fire)
        assertArrayEquals(ownImage, (shown[0].items.single().content as Content.EncodedImage).bytes)
        // A card takes 200 characters: the long text is passed over for the short one.
        assertEquals("本宮は石段の上にあります。", text(shown[1].items.single()))

        // The collection was revoked, and the AI writes too long for a card: the fixed line.
        val revoked = station(cues, usable = false)
        val again = present(revoked, fire, ai = "長".repeat(250))
        assertArrayEquals(ownImage, (again[0].items.single().content as Content.EncodedImage).bytes)
        assertEquals("決まった解説です。", text(again[1].items.single()))
    }

    @Test
    fun `narration add puts the AI first, and what this app can't show yet is left out`() {
        val station = station(JSONArray().put(cue(
            "hachimangu", spotTrigger, speak("self#intro"),
            JSONObject().put("as", "notify").put("source", JSONArray(listOf("kamakura#long"))),
            narration = "add",
        )))
        val fire = CueFinder(Memory(), found).spot(station.id, station.materials!!.media, hachimangu, emptySet(), day1)!!
        val shown = present(station, fire)
        assertEquals(listOf("AI の解説です。", "源頼朝が今の場所に移しました。"), shown.map { text(it.items.single()) })
    }

    /** platform TALK-QUALITY P-4: the AI has nothing to go on, so the candidates after it speak as they always do. */
    @Test
    fun `where the AI has nothing to go on, the channel's own words come first, then the fixed line, else nothing`() = runBlocking {
        val ungrounded = object : Producer {
            override val descriptor = BuiltInProducers.AI_GUIDE
            override suspend fun produce(request: MaterialRequest) = MaterialResult.Unavailable(MaterialResult.Reason.UNGROUNDED)
        }
        val fixed = object : Producer {
            override val descriptor = BuiltInProducers.FALLBACK_TEXT
            override suspend fun produce(request: MaterialRequest) =
                MaterialResult.Ready(Material(MaterialType.TEXT, Content.Text("理由: ${request.context.after?.reason}"), descriptor.id))
        }
        suspend fun said(vararg present: JSONObject, narration: String? = null): List<String> {
            val st = station(JSONArray().put(cue("hachimangu", spotTrigger, *present, narration = narration)))
            val fire = CueFinder(Memory(), found).spot(st.id, st.materials!!.media, hachimangu, emptySet(), day1)!!
            return CuePresenter(Producers(listOf(ungrounded, fixed), log = { _, _ -> }), stage = 1).present(fire, st, MaterialContext(st))
                .map { text(it.items.single()) }
        }
        val own = "源頼朝が今の場所に移しました。"
        assertEquals(listOf(own), said(speak("builtin:ai-guide", "self#intro", "builtin:fallback-text")))
        assertEquals(listOf("理由: UNGROUNDED"), said(speak("builtin:ai-guide", "builtin:fallback-text")))
        assertEquals(listOf(own), said(speak("builtin:ai-guide"), card("self#intro")))
        assertEquals(listOf("理由: UNGROUNDED", own), said(speak("self#intro"), narration = "add"))
    }

    /** platform REQ-NEARBY-TALK F-38: a spot's and a point's narration alike. */
    @Test
    fun `a cue's narration brings the lines to say after it, and a card's are not said`() {
        class Guide : Producer {
            override val descriptor = BuiltInProducers.AI_GUIDE
            override suspend fun produce(request: MaterialRequest) =
                MaterialResult.Ready(Material(MaterialType.TEXT, Content.Text("像の解説です。"), descriptor.id, more = listOf("刀良と佐久良の話です。")))
        }
        for (trigger in listOf(spotTrigger, JSONObject(pointTrigger.toString()).put("name", "舞殿の前"))) {
            val station = station(JSONArray().put(cue("guide", trigger, speak("builtin:ai-guide"))))
            val finder = CueFinder(Memory(), found)
            val media = station.materials!!.media
            val fire = finder.spot(station.id, media, hachimangu, emptySet(), day1) ?: finder.point(station.id, media, 35.3251, 139.5562, emptySet(), day1)!!
            val shown = runBlocking { CuePresenter(Producers(listOf(Guide())), stage = 1).present(fire, station, MaterialContext(station)) }
            assertEquals(listOf("刀良と佐久良の話です。"), shown.withMore()?.more)
            assertNull(shown.map { it.copy(presentAs = PresentAs.CARD) }.withMore())
        }
        assertNull(emptyList<Shown>().withMore())
    }

    @Test
    fun `an app that only speaks makes no material for the other presentations`() {
        val station = station(JSONArray().put(cue("both", spotTrigger, speak("self#intro"), card("builtin:ai-guide"))))
        val asked = mutableListOf<String>()
        class Counting(override val descriptor: ProducerDescriptor) : Producer {
            override suspend fun produce(request: MaterialRequest): MaterialResult {
                asked += descriptor.id
                return MaterialResult.Ready(Material(MaterialType.TEXT, Content.Text("AI"), descriptor.id))
            }
        }
        val fire = CueFinder(Memory(), found).spot(station.id, station.materials!!.media, hachimangu, emptySet(), day1)!!
        val speakOnly = CuePresenter(Producers(listOf(Counting(BuiltInProducers.AI_GUIDE))), stage = 1, shows = setOf(PresentAs.SPEAK))
        val shown = runBlocking { speakOnly.present(fire, station, MaterialContext(station)) }
        assertEquals(listOf(PresentAs.SPEAK), shown.map { it.presentAs })
        assertEquals("源頼朝が今の場所に移しました。", text(shown.single().items.single()))
        org.junit.Assert.assertTrue("the card's AI is never asked", asked.isEmpty())
    }

    @Test
    fun `material about a point is chosen by where it is`() {
        val station = station(JSONArray().put(cue("near", JSONObject().put("type", "point").put("lat", 35.3263).put("lon", 139.5566).put("radiusM", 50), card("kamakura"))))
        val fire = CueFinder(Memory(), found).point(station.id, station.materials!!.media, 35.3263, 139.5566, emptySet(), day1)!!
        assertEquals("本宮は石段の上にあります。", text(present(station, fire).single().items.single()))
        assertTrue(SubjectMatch.distance(35.3263, 139.5566, 35.3262, 139.5566) < 50)
    }

    /** Stands in for builtin:studio: answers with the categories and prelude it was asked for. */
    private class Asked : Producer {
        override val descriptor = BuiltInProducers.STUDIO
        override suspend fun produce(request: MaterialRequest): MaterialResult = MaterialResult.Ready(
            Material(MaterialType.TEXT, Content.Text("${request.params.prelude?.spoken.orEmpty()}${request.params.categories}"), descriptor.id),
        )
    }

    @Test
    fun `a channel without material still shows the shorthand cues between the companion's lines`() {
        val standard = TestChannels.load().first { it.id == "standard" }
        assertNull(standard.materials)
        val tick = standard.cueMedia.cues.filter { it.trigger == Trigger.Event(CueEvent.TICK) }
        assertEquals(listOf("shorthand-studio", "shorthand-note"), tick.map { it.id })

        // Tick cues of area producers aren't counted by repeat: they fire every time there's room.
        val finder = CueFinder(Memory(), found) { tokyo }
        val shown = mutableSetOf<String>()
        repeat(3) {
            val fires = finder.events(standard.id, standard.cueMedia, CueEvent.TICK, Subject.None, shown, day1)
            assertEquals(2, fires.size)
            fires.forEach { finder.record(it, shown, day1) }
        }
        val studioFire = finder.events(standard.id, standard.cueMedia, CueEvent.TICK, Subject.None, shown, day1)[0]
        val shownNow = runBlocking {
            CuePresenter(Producers(listOf(Asked())), stage = 1).present(studioFire, standard, MaterialContext(standard))
        }
        assertEquals("null", text(shownNow.single().items.single()))
    }

    @Test
    fun `people's words are asked for apart from the narration, as asking counts them as heard`() {
        val station = station(JSONArray().put(cue("hachimangu", spotTrigger, speak("builtin:studio"), speak("self#intro"))))
        val asked = mutableListOf<String>()
        val studio = object : Producer {
            override val descriptor = BuiltInProducers.STUDIO
            override suspend fun produce(request: MaterialRequest): MaterialResult {
                asked += descriptor.id
                return MaterialResult.Ready(Material(MaterialType.TEXT, Content.Text("お知らせ"), descriptor.id))
            }
        }
        val fire = CueFinder(Memory(), found).spot(station.id, station.materials!!.media, hachimangu, emptySet(), day1)!!
        fun texts(part: CuePart) = runBlocking { CuePresenter(Producers(listOf(studio)), stage = 1).present(fire, station, MaterialContext(station), part) }
            .map { text(it.items.single()) }
        assertEquals(listOf("源頼朝が今の場所に移しました。"), texts(CuePart.NARRATION))
        assertEquals(emptyList<String>(), asked)
        assertEquals(listOf("お知らせ"), texts(CuePart.WORDS))
        assertEquals(listOf("お知らせ", "源頼朝が今の場所に移しました。"), texts(CuePart.ALL))
    }

    @Test
    fun `a tick cue of the channel's own material counts by repeat and waits its gap`() {
        val station = station(JSONArray().put(
            cue("chime", JSONObject().put("type", "event").put("event", "tick"), speak("builtin:ai-guide")).put("gapMin", 10),
        ))
        val finder = CueFinder(Memory(), found) { tokyo }
        val shown = mutableSetOf<String>()
        fun chime(sinceSpokeMs: Long?) = finder.events(station.id, station.cueMedia, CueEvent.TICK, Subject.None, shown, day1, sinceSpokeMs)
            .filter { it.cue.id == "chime" }
        assertEquals(0, chime(9 * 60_000L).size)
        val fire = chime(10 * 60_000L).single()
        finder.record(fire, shown, day1)
        // Once a walk by default.
        assertEquals(0, chime(60 * 60_000L).size)
    }

    @Test
    fun `a channel naming a producer or turning it off gets no shorthand for it, and its params reach the producer`() {
        val station = station(JSONArray().put(cue(
            "temple-news", JSONObject().put("type", "event").put("event", "idle"),
            speak("builtin:studio").put("params", JSONObject().put("categories", JSONArray().put("shrine-temple")).put("prelude", "by-the-way")),
        )))
        assertEquals(listOf("temple-news", "shorthand-note"), station.cueMedia.cues.map { it.id })
        val fire = CueFinder(Memory(), found) { tokyo }.events(station.id, station.cueMedia, CueEvent.TICK, Subject.None, emptySet(), day1)[0]
        val shown = runBlocking { CuePresenter(Producers(listOf(Asked())), stage = 1).present(fire, station, MaterialContext(station)) }
        assertEquals("ところで、[SHRINE_TEMPLE]", text(shown.single().items.single()))

        val off = io.github.duwenji.yorisoi.core.format.StationMedia.NONE.copy(shorthandsOff = setOf("builtin:note"))
        assertEquals(listOf("shorthand-studio"), Shorthands.expand(off).cues.map { it.id })
    }
}

private fun png(seed: Int): ByteArray {
    fun be32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    return byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10) +
        be32(13) + "IHDR".toByteArray() + be32(640) + be32(480) + byteArrayOf(8, 6, 0, 0, 0, seed.toByte(), 0, 0, 0)
}
