package io.github.duwenji.yorisoi.core.format.material

import io.github.duwenji.yorisoi.core.format.langTexts
import io.github.duwenji.yorisoi.core.format.readLangs
import io.github.duwenji.yorisoi.core.format.ACCOUNT_ID_PATTERN
import io.github.duwenji.yorisoi.core.format.AppIds
import io.github.duwenji.yorisoi.core.format.ArchiveException
import io.github.duwenji.yorisoi.core.format.Ed25519Verifier
import io.github.duwenji.yorisoi.core.format.ID_PATTERN
import io.github.duwenji.yorisoi.core.format.PackageArchive
import io.github.duwenji.yorisoi.core.format.Reject
import io.github.duwenji.yorisoi.core.format.RejectCode
import io.github.duwenji.yorisoi.core.format.SignedKind
import io.github.duwenji.yorisoi.core.format.StationFiles
import io.github.duwenji.yorisoi.core.format.StationValidator
import io.github.duwenji.yorisoi.core.format.Strictness
import io.github.duwenji.yorisoi.core.format.findUrl
import io.github.duwenji.yorisoi.core.format.bool
import io.github.duwenji.yorisoi.core.format.checkLength
import io.github.duwenji.yorisoi.core.format.int
import io.github.duwenji.yorisoi.core.format.list
import io.github.duwenji.yorisoi.core.format.obj
import io.github.duwenji.yorisoi.core.format.optNullable
import io.github.duwenji.yorisoi.core.format.readJson
import io.github.duwenji.yorisoi.core.format.reject
import io.github.duwenji.yorisoi.core.format.required
import io.github.duwenji.yorisoi.core.format.string
import io.github.duwenji.yorisoi.core.format.strings
import io.github.duwenji.yorisoi.core.format.verifyPackageSignature
import org.json.JSONArray

/**
 * Which publishers may use a collection (API-MATERIALS `grants`, MATERIALS D-9), and in which apps (API-MATERIALS
 * 1.5 I-11). Null means any. [grounding]: whether the AI may take its texts as grounds (API-MATERIALS
 * I-13, AI-ROLES H-4).
 */
data class Grants(val publishers: Set<String>?, val apps: Set<String>? = null, val grounding: Boolean = false) {
    fun allows(publisher: String): Boolean = publishers == null || publisher in publishers

    /** Whether the app [appId] may use the collection at all. */
    fun allowsApp(appId: String): Boolean = apps == null || appId in apps

    companion object {
        val EVERYONE = Grants(null)
    }
}

/** `collection.json` of a third-party collection (API-MATERIALS「素材集の形式」). */
data class CollectionManifest(
    val format: Int,
    val id: String,
    val version: Int,
    val producer: String,
    val name: String,
    val summary: String,
    val lang: String,
    val grants: Grants,
    /** The languages the collection offers (REQ-LANGUAGES F-20), [lang] first. */
    val langs: List<String> = listOf(lang),
    val names: Map<String, String> = mapOf(lang to name),
    val summaries: Map<String, String> = mapOf(lang to summary),
) {
    /** The name in [tag], else in [lang]. */
    fun name(tag: String): String = names[tag] ?: name

    /** The summary in [tag], else in [lang]. */
    fun summary(tag: String): String = summaries[tag] ?: summary
}

/** A collection that passed every check: its settings and its resources. */
data class CollectionPackage(val manifest: CollectionManifest, val resources: Resources)

/**
 * What the approved list says about a collection (API-CHANNEL-LIST `collections[]`); the package must
 * agree. A version signed before the producer moved to a new key names a former id
 * ([formerProducers], from `producerChange`), and is still the listed version (API-MATERIALS D-17).
 */
data class CollectionListedAs(val id: String, val version: Int, val producer: String, val formerProducers: Set<String> = emptySet())

sealed interface CollectionCheck {
    data class Ok(val collection: CollectionPackage) : CollectionCheck
    /** The codes are API-CHANNEL-PACKAGE's ([RejectCode]); API-MATERIALS groups them as `collection_invalid`. */
    data class Rejected(val code: RejectCode, val detail: String) : CollectionCheck
}

/**
 * The checks of a collection package (API-MATERIALS 確かめる手順 1・2), shared by the app and the
 * review tools: the ZIP, the files, the producer's signature, `collection.json` and the resources.
 * Its size and SHA-256 against the list are the caller's, as for channels.
 */
object CollectionValidator {
    const val FORMAT = 1
    /** A collection's package, packed and unpacked (API-CHANNEL-LIST 大きさの上限, REQ-LARGE-COLLECTIONS D-2). */
    const val MAX_TOTAL_BYTES = 20 * 1024 * 1024
    private const val MANIFEST = "collection.json"
    private const val SIGNATURE = "signature.json"

    fun check(
        files: StationFiles, listedAs: CollectionListedAs?, verifier: Ed25519Verifier, strictness: Strictness = Strictness.REVIEW,
    ): CollectionCheck = try {
        CollectionCheck.Ok(validate(files, listedAs, verifier, strictness))
    } catch (e: Reject) {
        CollectionCheck.Rejected(e.code, e.message.orEmpty())
    }

    fun checkArchive(
        zip: ByteArray, listedAs: CollectionListedAs?, verifier: Ed25519Verifier, strictness: Strictness = Strictness.REVIEW,
    ): CollectionCheck {
        val files = try {
            PackageArchive.open(zip, MAX_TOTAL_BYTES)
        } catch (e: ArchiveException) {
            return CollectionCheck.Rejected(RejectCode.BAD_ARCHIVE, e.message.orEmpty())
        }
        return check(files, listedAs, verifier, strictness)
    }

    /**
     * Checks a package kept as a file without unpacking it into memory (REQ-LARGE-COLLECTIONS D-7).
     * On [CollectionCheck.Ok] the files stay open for reading and the caller closes them; otherwise they're closed.
     */
    fun checkFile(
        file: java.io.File, listedAs: CollectionListedAs?, verifier: Ed25519Verifier, strictness: Strictness = Strictness.REVIEW,
    ): Pair<CollectionCheck, io.github.duwenji.yorisoi.core.format.ZipStationFiles?> {
        val files = try {
            PackageArchive.openFile(file, MAX_TOTAL_BYTES.toLong())
        } catch (e: ArchiveException) {
            return CollectionCheck.Rejected(RejectCode.BAD_ARCHIVE, e.message.orEmpty()) to null
        }
        val result = try {
            check(files, listedAs, verifier, strictness)
        } catch (e: ArchiveException) {
            CollectionCheck.Rejected(RejectCode.BAD_ARCHIVE, e.message.orEmpty())
        }
        if (result !is CollectionCheck.Ok) {
            files.close()
            return result to null
        }
        return result to files
    }

    private fun validate(files: StationFiles, listedAs: CollectionListedAs?, verifier: Ed25519Verifier, strictness: Strictness): CollectionPackage {
        val paths = files.list()
        if (paths.size > StationValidator.MAX_FILES) reject(RejectCode.BAD_ARCHIVE, "${paths.size} files (max ${StationValidator.MAX_FILES})")
        val totalBytes = paths.sumOf { files.size(it) ?: 0L }
        if (totalBytes > MAX_TOTAL_BYTES) reject(RejectCode.BAD_ARCHIVE, "$totalBytes bytes (max $MAX_TOTAL_BYTES)")
        val json = readJson(files, MANIFEST, RejectCode.BAD_MANIFEST)
        paths.firstOrNull { it != MANIFEST && it != SIGNATURE && !it.startsWith(ResourceReader.RESOURCES_DIR) }
            ?.let { reject(RejectCode.UNEXPECTED_FILE, it) }
        if (SIGNATURE !in paths) reject(RejectCode.BAD_SIGNATURE, "no $SIGNATURE")
        val signed = verifyPackageSignature(files, paths, verifier, SignedKind.COLLECTION)

        val manifest = readManifest(json, strictness)
        if (signed.subject != manifest.id || signed.version != manifest.version) {
            reject(RejectCode.BAD_SIGNATURE, "signed for ${signed.subject}@${signed.version}, not ${manifest.id}@${manifest.version}")
        }
        // The key that signed must be the producer the package and the list name (as API-CHANNEL-PACKAGE F-6).
        if (signed.accountId != signed.owner || signed.accountId != manifest.producer) {
            reject(RejectCode.PUBLISHER_MISMATCH, "signed by ${signed.accountId}, package says ${manifest.producer}")
        }
        if (listedAs != null) {
            if (manifest.id != listedAs.id || manifest.version != listedAs.version) {
                reject(RejectCode.BAD_MANIFEST, "${manifest.id}@${manifest.version} is listed as ${listedAs.id}@${listedAs.version}")
            }
            if (manifest.producer != listedAs.producer && manifest.producer !in listedAs.formerProducers) {
                reject(RejectCode.PUBLISHER_MISMATCH, "producer ${manifest.producer}")
            }
        }

        val resources = ResourceReader.read(json, files, inCollection = true, langs = manifest.langs)
        if (resources.items.isEmpty()) reject(RejectCode.BAD_RESOURCE, "a collection has no resources")
        if (manifest.grants.grounding) checkGroundingTexts(resources)
        val pointed = ResourceReader.files(resources)
        paths.firstOrNull { it.startsWith(ResourceReader.RESOURCES_DIR) && it !in pointed }?.let { reject(RejectCode.UNEXPECTED_FILE, it) }
        return CollectionPackage(manifest, resources)
    }

    private fun readManifest(json: org.json.JSONObject, strictness: Strictness): CollectionManifest {
        val format = json.int("format")
        if (format != FORMAT) reject(RejectCode.UNSUPPORTED_FORMAT, "format $format")
        val id = json.string("id")
        if (!ID_PATTERN.matches(id)) reject(RejectCode.BAD_VALUE, "id \"$id\"")
        val version = json.int("version")
        if (version < 1) reject(RejectCode.BAD_VALUE, "version $version")
        val producer = json.string("producer")
        if (!ACCOUNT_ID_PATTERN.matches(producer)) reject(RejectCode.BAD_MANIFEST, "producer \"$producer\"")
        val lang = json.string("lang")
        if (lang != "ja") reject(RejectCode.BAD_VALUE, "lang \"$lang\"")
        val langs = json.readLangs(lang)
        val names = json.langTexts("name", langs, 20)
        val summaries = json.langTexts("summary", langs, 60)
        return CollectionManifest(
            format, id, version, producer,
            name = names.getValue(lang),
            summary = summaries.getValue(lang),
            lang = lang,
            grants = readGrants(json.obj("grants"), strictness),
            langs = langs,
            names = names,
            summaries = summaries,
        )
    }

    /** `"*"` for anyone, or 1–50 publishers' account ids; and optionally 1–20 app ids (API-MATERIALS I-11). */
    private fun readGrants(g: org.json.JSONObject, strictness: Strictness): Grants {
        val publishers = when (val publishers = g.required("publishers")) {
            "*" -> null
            is JSONArray -> {
                val ids = (0 until publishers.length()).map { publishers.opt(it) as? String ?: reject(RejectCode.BAD_MANIFEST, "grants.publishers has a non-string item") }
                if (ids.size !in 1..50) reject(RejectCode.BAD_VALUE, "grants.publishers has ${ids.size} ids (1..50)")
                ids.firstOrNull { !ACCOUNT_ID_PATTERN.matches(it) }?.let { reject(RejectCode.BAD_VALUE, "grants.publishers \"$it\"") }
                ids.toSet()
            }
            else -> reject(RejectCode.BAD_MANIFEST, "grants.publishers is neither \"*\" nor a list")
        }
        val apps = g.optNullable("apps")?.let {
            val ids = g.list("apps").strings("grants.apps", RejectCode.BAD_MANIFEST)
            if (ids.size !in 1..20) reject(RejectCode.BAD_VALUE, "grants.apps has ${ids.size} ids (1..20)")
            // Review knows every app; an app needn't know the ones that came after it.
            if (strictness == Strictness.REVIEW) ids.firstOrNull { it !in AppIds.KNOWN }?.let { reject(RejectCode.BAD_VALUE, "grants.apps \"$it\"") }
            ids.toSet()
        }
        val grounding = g.optNullable("grounding")?.let { g.bool("grounding") } ?: false
        return Grants(publishers, apps, grounding)
    }

    /**
     * The texts a grounding collection gives the AI (API-MATERIALS I-15) follow the slots' rules
     * (API-CHANNEL-PACKAGE F-2), so they can't reach into the app's prompt templates or point elsewhere.
     */
    private fun checkGroundingTexts(resources: Resources) {
        val texts = resources.texts.map { (id, text) -> id to text } +
            resources.items.mapNotNull { r -> r.alt?.let { "${r.id} alt" to it } }
        for ((where, text) in texts) {
            if ("{{" in text) reject(RejectCode.FORBIDDEN_TEXT, "$where: \"{{\"")
            findUrl(text)?.let { reject(RejectCode.FORBIDDEN_TEXT, "$where: URL \"$it\"") }
        }
    }
}
