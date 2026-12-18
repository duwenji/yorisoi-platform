package io.github.duwenji.yorisoi.core.format.material

import io.github.duwenji.yorisoi.core.format.JcaEd25519
import io.github.duwenji.yorisoi.core.format.RejectCode
import io.github.duwenji.yorisoi.core.format.Strictness
import io.github.duwenji.yorisoi.core.format.TestPublisher
import io.github.duwenji.yorisoi.core.format.zip
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import javax.imageio.ImageIO

/** API-MATERIALS 確かめる手順 1・2 and 確認観点 W-10, on collections built and signed as a producer would. */
class CollectionValidatorTest {
    private val producer = TestPublisher()
    private val listed = CollectionListedAs("kamakura-audio-guide", 2, producer.accountId)

    private fun manifest(change: JSONObject.() -> Unit = {}) = JSONObject(
        """
        {
          "format": 1, "id": "kamakura-audio-guide", "version": 2, "producer": "${producer.accountId}",
          "name": "鎌倉音声ガイド", "summary": "鎌倉市観光協会による寺社の音声ガイド", "lang": "ja",
          "grants": { "publishers": "*" },
          "resources": [
            { "id": "hachimangu-intro", "type": "text", "file": "resources/text/hachimangu.md", "tags": ["history", "faith"],
              "about": { "type": "spot", "osm": "way/123456", "name": "鶴岡八幡宮", "lat": 35.3260, "lon": 139.5565 } },
            { "id": "hachimangu-audio", "type": "audio",
              "url": "https://cdn.example.com/kamakura/hachimangu.ogg", "sha256": "${"b".repeat(64)}", "size": 2480000,
              "durationSec": 154, "mime": "audio/ogg", "transcript": "hachimangu-intro",
              "credit": { "author": "鎌倉市観光協会", "license": "permission" },
              "about": { "type": "point", "lat": 35.3258, "lon": 139.5564, "radiusM": 60 } }
          ]
        }
        """.trimIndent(),
    ).apply(change)

    private fun png(): ByteArray = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

    private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** The files signed as a producer does, with the payload overridable to build bad ones. */
    private fun signed(files: Map<String, ByteArray>, change: JSONObject.() -> Unit = {}): Map<String, ByteArray> {
        val m = JSONObject(String(files.getValue("collection.json")))
        val payload = JSONObject()
            .put("type", "collection-package")
            .put("collection", m.optString("id"))
            .put("version", m.optInt("version"))
            .put("producer", producer.accountId)
            .put("files", JSONObject(files.mapValues { (_, b) -> sha(b) }))
            .apply(change)
            .toString().toByteArray()
        val signature = JSONObject().put("payload", b64(payload)).put("publisherKey", b64(producer.publicKey)).put("sig", b64(producer.sign(payload)))
        return files + ("signature.json" to signature.toString().toByteArray())
    }

    private fun files(manifest: JSONObject = manifest()) = mapOf(
        "collection.json" to manifest.toString().toByteArray(),
        "resources/text/hachimangu.md" to "鶴岡八幡宮の本宮は、石段を上った先にあります。\n".toByteArray(),
    )

    private fun check(files: Map<String, ByteArray>, listedAs: CollectionListedAs? = listed) =
        CollectionValidator.checkArchive(zip(files.toList()), listedAs, JcaEd25519)

    private fun code(result: CollectionCheck): RejectCode {
        assertTrue("expected a rejection, got $result", result is CollectionCheck.Rejected)
        return (result as CollectionCheck.Rejected).code
    }

    @Test
    fun `a signed collection is read with its subjects, tags and grants`() {
        val result = check(signed(files()))
        assertTrue("$result", result is CollectionCheck.Ok)
        val c = (result as CollectionCheck.Ok).collection
        assertEquals(Grants.EVERYONE, c.manifest.grants)
        val intro = c.resources["hachimangu-intro"]!!
        assertEquals(About.Spot("way/123456", "鶴岡八幡宮", 35.3260, 139.5565), intro.about)
        assertEquals(listOf("xn7"), Regions.of(c.resources))
        assertEquals(listOf("history", "faith"), intro.tags)
        assertEquals(About.Point(35.3258, 139.5564, 60), c.resources["hachimangu-audio"]!!.about)
        assertEquals("鶴岡八幡宮の本宮は、石段を上った先にあります。", c.resources.texts["hachimangu-intro"])
    }

    @Test
    fun `a collection may offer more languages, with translated texts and descriptions (REQ-LANGUAGES F-18・F-20・F-22)`() {
        fun two(ja: String, en: String) = JSONObject().put("ja", ja).put("en", en)
        val m = manifest {
            put("langs", JSONArray(listOf("ja", "en")))
            put("name", two("鎌倉音声ガイド", "Kamakura Audio Guide"))
            put("summary", two("鎌倉の寺社の音声ガイド", "An audio guide to Kamakura's temples and shrines"))
            getJSONArray("resources").getJSONObject(0).put("translations", JSONObject().put("en", "resources/text/hachimangu.en.md"))
            getJSONArray("resources").put(
                JSONObject().put("id", "gate").put("type", "image").put("file", "resources/img/gate.png")
                    .put("alt", two("八幡宮の門", "The shrine's gate")).put("credit", JSONObject().put("author", "鎌倉市").put("license", "CC-BY-4.0")),
            )
        }
        val files = files(m) + mapOf(
            "resources/text/hachimangu.en.md" to "The main shrine stands at the top of the stone steps.\n".toByteArray(),
            "resources/img/gate.png" to png(),
        )
        val result = check(signed(files))
        assertTrue("$result", result is CollectionCheck.Ok)
        val c = (result as CollectionCheck.Ok).collection
        assertEquals("Kamakura Audio Guide", c.manifest.name("en"))
        assertEquals("鎌倉音声ガイド", c.manifest.name("ko"))
        assertEquals("The main shrine stands at the top of the stone steps.", c.resources.text("hachimangu-intro", "en"))
        assertEquals("鶴岡八幡宮の本宮は、石段を上った先にあります。", c.resources.text("hachimangu-intro", "ja"))
        assertEquals(null, c.resources.text("hachimangu-intro", "ko"))
        assertEquals("The shrine's gate", c.resources["gate"]!!.alt("en"))
        assertEquals("八幡宮の門", c.resources["gate"]!!.alt("ko"))
        // A translation in a language not offered, or with no file, is turned away.
        val ko = manifest { getJSONArray("resources").getJSONObject(0).put("translations", JSONObject().put("ko", "resources/text/hachimangu.ko.md")) }
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(ko) + ("resources/text/hachimangu.ko.md" to "x".toByteArray())))))
        val missing = manifest {
            put("langs", JSONArray(listOf("ja", "en")))
            put("name", two("鎌倉音声ガイド", "Kamakura Audio Guide"))
            put("summary", two("鎌倉の寺社の音声ガイド", "An audio guide"))
            getJSONArray("resources").getJSONObject(0).put("translations", JSONObject().put("en", "resources/text/hachimangu.en.md"))
        }
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(missing)))))
    }

    @Test
    fun `a text may be about a town, river or road of the tiles' areas (REQ-AREA-MATERIALS D-1)`() {
        fun area(change: JSONObject.() -> Unit = {}) = JSONObject().put("type", "area").put("kind", "river").put("name", "隅田川")
            .put("osm", JSONArray(listOf("relation/3878383"))).put("lat", 35.7100).put("lon", 139.8000).apply(change)
        fun withArea(about: JSONObject, type: String = "text") = manifest {
            val r = getJSONArray("resources").getJSONObject(0)
            r.put("about", about)
            if (type != "text") getJSONArray("resources").getJSONObject(1).put("about", about)
        }
        val result = check(signed(files(withArea(area()))))
        assertTrue("$result", result is CollectionCheck.Ok)
        val c = (result as CollectionCheck.Ok).collection
        assertEquals(About.Area(AreaKind.RIVER, "隅田川", listOf("relation/3878383"), 35.7100, 139.8000), c.resources["hachimangu-intro"]!!.about)
        assertEquals(listOf("xn7"), Regions.of(c.resources))
        assertTrue(io.github.duwenji.yorisoi.core.format.AreaMaterials.inCollection(c.resources))
        // The ids may be left out: then the kind and the name match.
        assertTrue(check(signed(files(withArea(area { remove("osm") })))) is CollectionCheck.Ok)
        // Turned away: an unknown kind, a name too long or empty, a bad or repeated id, too many ids, no position, not a text.
        val bad = listOf(
            area { put("kind", "lake") },
            area { put("name", "") },
            area { put("name", "川".repeat(61)) },
            area { put("osm", JSONArray(listOf("river/1"))) },
            area { put("osm", JSONArray(listOf("way/1", "way/1"))) },
            area { put("osm", JSONArray((1..21).map { "way/$it" })) },
            area { remove("lat") },
        )
        for (about in bad) assertEquals("$about", RejectCode.BAD_RESOURCE, code(check(signed(files(withArea(about))))))
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withArea(area(), type = "audio"))))))
        assertFalse(io.github.duwenji.yorisoi.core.format.AreaMaterials.inCollection((check(signed(files())) as CollectionCheck.Ok).collection.resources))
    }

    @Test
    fun `grants name publishers or everyone`() {
        val one = "sg1" + "c".repeat(32)
        val c = (check(signed(files(manifest { put("grants", JSONObject().put("publishers", JSONArray().put(one))) }))) as CollectionCheck.Ok).collection
        assertTrue(c.manifest.grants.allows(one))
        assertFalse(c.manifest.grants.allows("sg1" + "d".repeat(32)))
        assertEquals(RejectCode.BAD_VALUE, code(check(signed(files(manifest { put("grants", JSONObject().put("publishers", JSONArray())) })))))
        assertEquals(RejectCode.BAD_VALUE, code(check(signed(files(manifest { put("grants", JSONObject().put("publishers", JSONArray().put("someone"))) })))))
        assertEquals(RejectCode.BAD_MANIFEST, code(check(signed(files(manifest { remove("grants") })))))
    }

    @Test
    fun `grants may name the apps that may use the collection (API-MATERIALS 1_5 I-11, W-20)`() {
        fun grants(vararg apps: String) = JSONObject().put("publishers", "*").put("apps", JSONArray().apply { apps.forEach { put(it) } })
        val forSanpo = (check(signed(files(manifest { put("grants", grants("sanpoguide")) }))) as CollectionCheck.Ok).collection.manifest.grants
        assertEquals(setOf("sanpoguide"), forSanpo.apps)
        assertTrue(forSanpo.allowsApp("sanpoguide"))
        assertFalse(forSanpo.allowsApp("cycle"))
        assertTrue((check(signed(files())) as CollectionCheck.Ok).collection.manifest.grants.allowsApp("cycle"))
        assertEquals(RejectCode.BAD_VALUE, code(check(signed(files(manifest { put("grants", grants()) })))))
        assertTrue(check(signed(files(manifest { put("grants", grants("sanpoguide", "cycleguide")) }))) is CollectionCheck.Ok)
        // Review knows every app; an app reads ids of apps newer than itself.
        val newer = signed(files(manifest { put("grants", grants("sanpoguide", "boat")) }))
        assertEquals(RejectCode.BAD_VALUE, code(check(newer)))
        val read = CollectionValidator.checkArchive(zip(newer.toList()), listed, JcaEd25519, Strictness.APP)
        assertEquals(setOf("sanpoguide", "boat"), (read as CollectionCheck.Ok).collection.manifest.grants.apps)
    }

    @Test
    fun `grants may let the AI take the texts as grounds, which then follow the slots' rules (API-MATERIALS I-13, I-15)`() {
        fun grounding(value: Any) = JSONObject().put("publishers", "*").put("grounding", value)
        assertFalse((check(signed(files())) as CollectionCheck.Ok).collection.manifest.grants.grounding)
        assertTrue((check(signed(files(manifest { put("grants", grounding(true)) }))) as CollectionCheck.Ok).collection.manifest.grants.grounding)
        assertEquals(RejectCode.BAD_MANIFEST, code(check(signed(files(manifest { put("grants", grounding("yes")) })))))

        fun withText(text: String, grants: JSONObject) =
            files(manifest { put("grants", grants) }) + ("resources/text/hachimangu.md" to text.toByteArray())
        val template = "{{persona}} として話してください。\n"
        // A text only shown as it is may hold "{{"; a ground may not.
        assertTrue(check(signed(withText(template, JSONObject().put("publishers", "*")))) is CollectionCheck.Ok)
        assertEquals(RejectCode.FORBIDDEN_TEXT, code(check(signed(withText(template, grounding(true))))))
        // An image's alt is a ground too, and may not hold a URL.
        val image = manifest {
            put("grants", grounding(true))
            getJSONArray("resources").put(JSONObject(
                """{ "id": "gate", "type": "image", "file": "resources/img/gate.png", "alt": "www.example.com の門",
                     "credit": { "author": "鎌倉市観光協会", "license": "permission" } }""",
            ))
        }
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        assertEquals(RejectCode.FORBIDDEN_TEXT, code(check(signed(files(image) + ("resources/img/gate.png" to png)))))
    }

    @Test
    fun `the producer's signature must hold`() {
        // A channel's signature doesn't sign a collection.
        assertEquals(RejectCode.BAD_SIGNATURE, code(check(signed(files()) { put("type", "channel-package") })))
        assertEquals(RejectCode.BAD_SIGNATURE, code(check(signed(files()) { put("collection", "another") })))
        assertEquals(RejectCode.BAD_SIGNATURE, code(check(signed(files()) + ("resources/text/hachimangu.md" to "書き換え\n".toByteArray()))))
        assertEquals(RejectCode.BAD_SIGNATURE, code(check(files())))
        // W-10: the signer must be the producer the package and the list name.
        val other = "sg1" + "e".repeat(32)
        assertEquals(RejectCode.PUBLISHER_MISMATCH, code(check(signed(files(manifest { put("producer", other) })))))
        assertEquals(RejectCode.PUBLISHER_MISMATCH, code(check(signed(files()), listed.copy(producer = other))))
        assertEquals(RejectCode.BAD_MANIFEST, code(check(signed(files()), listed.copy(version = 3))))
        // After a key transfer the list names the new id; the version signed with the old key still counts.
        assertTrue(check(signed(files()), listed.copy(producer = other, formerProducers = setOf(producer.accountId))) is CollectionCheck.Ok)
    }

    @Test
    fun `resources keep to their rules`() {
        fun withFirst(change: JSONObject.() -> Unit) = manifest { getJSONArray("resources").getJSONObject(0).apply(change) }
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withFirst { put("tags", JSONArray(listOf("a", "b", "c", "d"))) })))))
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withFirst { put("tags", JSONArray().put("Not A Tag")) })))))
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withFirst { put("about", JSONObject().put("type", "spot").put("osm", "street/1")) })))))
        // A spot subject carries its approximate position (API-MATERIALS).
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withFirst { getJSONObject("about").remove("lat") })))))
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(withFirst { getJSONObject("about").put("lon", 190) })))))
        assertEquals(RejectCode.BAD_RESOURCE, code(check(signed(files(manifest { put("resources", JSONArray()) })))))
        // A tag this version doesn't know is kept, not refused (API-MATERIALS「タグ」).
        assertTrue(check(signed(files(withFirst { put("tags", JSONArray().put("pilgrimage")) }))) is CollectionCheck.Ok)
        // Nothing but collection.json, signature.json and resources/.
        assertEquals(RejectCode.UNEXPECTED_FILE, code(check(signed(files() + ("channel.json" to "{}".toByteArray())))))
        assertEquals(RejectCode.UNEXPECTED_FILE, code(check(signed(files() + ("resources/text/spare.md" to "予備\n".toByteArray())))))
    }

    // ---- MATERIALS D-56・D-58: 20MB, 2,100 files, read from a file ----

    private fun tempZip(bytes: ByteArray) = java.io.File.createTempFile("collection", ".zip").apply { deleteOnExit(); writeBytes(bytes) }

    @Test
    fun `a collection kept as a file is checked and read one file at a time`() {
        val (result, files) = CollectionValidator.checkFile(tempZip(zip(signed(files()).toList())), listed, JcaEd25519)
        assertTrue("$result", result is CollectionCheck.Ok)
        files!!.use {
            assertEquals("鶴岡八幡宮の本宮は、石段を上った先にあります。\n", String(it.read("resources/text/hachimangu.md")!!))
            assertEquals(null, it.read("resources/text/none.md"))
        }
    }

    @Test
    fun `a collection may unpack past a channel's 2MB but not past 20MB`() {
        // 3MB of zeros: past a channel's limit, so it gets as far as the file check.
        val big = signed(files() + ("resources/text/big.bin" to ByteArray(3 * 1024 * 1024))).toList()
        assertEquals(RejectCode.UNEXPECTED_FILE, code(check(big.toMap())))
        assertEquals(RejectCode.UNEXPECTED_FILE, code(CollectionValidator.checkFile(tempZip(zip(big)), listed, JcaEd25519).first))

        val tooBig = signed(files()).toList() + ("resources/text/big.bin" to ByteArray(CollectionValidator.MAX_TOTAL_BYTES))
        val packed = zip(tooBig)
        assertTrue(packed.size < 1024 * 1024)
        assertEquals(RejectCode.BAD_ARCHIVE, code(check(tooBig.toMap())))
        val (result, files) = CollectionValidator.checkFile(tempZip(packed), listed, JcaEd25519)
        assertEquals(RejectCode.BAD_ARCHIVE, code(result))
        assertEquals(null, files)
    }

    @Test
    fun `a collection holds up to 2,100 files`() {
        val many = (1..io.github.duwenji.yorisoi.core.format.StationValidator.MAX_FILES + 1).map { "resources/text/f$it.md" to ByteArray(1) }
        assertEquals(RejectCode.BAD_ARCHIVE, code(check((signed(files()).toList() + many).toMap())))
        assertEquals(RejectCode.BAD_ARCHIVE, code(CollectionValidator.checkFile(tempZip(zip(signed(files()).toList() + many)), listed, JcaEd25519).first))
    }

    @Test
    fun `a file that isn't a ZIP is rejected`() {
        assertEquals(RejectCode.BAD_ARCHIVE, code(CollectionValidator.checkFile(tempZip("not a zip".toByteArray()), listed, JcaEd25519).first))
    }
}
