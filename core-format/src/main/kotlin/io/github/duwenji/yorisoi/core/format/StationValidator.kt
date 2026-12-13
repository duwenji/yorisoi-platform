package io.github.duwenji.yorisoi.core.format

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.format.material.ResourceReader
import org.json.JSONException
import org.json.JSONObject

/** A channel that passed every check: its settings, the text of the slots it fills, and its material. */
data class StationPackage(val manifest: StationManifest, val slots: Map<Slot, String>, val media: StationMedia = StationMedia.NONE)

/** Why a package was turned away; the codes are the ones in API-CHANNEL-PACKAGE's error table. */
enum class RejectCode(val json: String) {
    BAD_ARCHIVE("bad_archive"),
    UNEXPECTED_FILE("unexpected_file"),
    BAD_SIGNATURE("bad_signature"),
    PUBLISHER_MISMATCH("publisher_mismatch"),
    UNSUPPORTED_FORMAT("unsupported_format"),
    BAD_MANIFEST("bad_manifest"),
    BAD_VALUE("bad_value"),
    SLOT_TOO_LONG("slot_too_long"),
    FORBIDDEN_TEXT("forbidden_text"),
    RENDER_FAILED("render_failed"),
    BAD_RESOURCE("bad_resource"),
    BAD_CUE("bad_cue"),
    UNSUPPORTED_RESOURCE("unsupported_resource"),
    RESOURCE_MISMATCH("resource_mismatch"),
    /** API-CHANNEL-PACKAGE / API-MATERIALS: a reference that names nothing (an undeclared alias, an unknown producer, a missing resource). */
    UNRESOLVED_REFERENCE("unresolved_reference"),
    /** API-CHANNEL-PACKAGE: a collection's grants leave out this channel's publisher. */
    NOT_GRANTED("not_granted"),
    /** API-CHANNEL-PACKAGE: a declared collection isn't on the provider's list, or is older than `minVersion`. */
    COLLECTION_NOT_LISTED("collection_not_listed"),
}

sealed interface StationCheck {
    data class Ok(val station: StationPackage) : StationCheck
    data class Rejected(val code: RejectCode, val detail: String) : StationCheck
}

enum class StationOrigin { BUILT_IN, THIRD_PARTY }

/**
 * What the approved channel list says about a package; the package must agree. [activities],
 * [genres] and [requires] are the list's values as written (API-CHANNEL-LIST P-19); null skips the check
 * (a caller that doesn't have them).
 */
data class ListedAs(
    val id: String,
    val version: Int,
    val publisher: String,
    val activities: List<String>? = null,
    val genres: List<String>? = null,
    val requires: List<String>? = null,
)

/**
 * The checks of API-CHANNEL-PACKAGE ("確認の手順"), shared by the app and the review tools.
 *
 * Covers unpacking the ZIP ([checkArchive]), the files, the publisher's signature, `channel.json`,
 * the prompt slots, and the material (resources, collections, selectors and cues; 手順 8・9 and the
 * part of 9a inside the package). Not here: the package's size and SHA-256 against the list (the
 * caller has the list), rendering the prompts ([io.github.duwenji.yorisoi.sanpoguide.prompt.StationPrompts]),
 * and checking the collections a channel uses against the list (API-MATERIALS 手順 3・4).
 *
 * `mediaStage` is the app stage the caller can show (API-CHANNEL-PACKAGE M-1, [MediaStage]); a channel needing
 * more is turned away as [RejectCode.UNSUPPORTED_RESOURCE]. At 0 (the app today) any material at all
 * is turned away without reading it. The review tools pass [ALL_STAGES] to check everything.
 */
object StationValidator {
    /** The package format this core-format reads (API-CHANNEL-PACKAGE). */
    const val FORMAT = 1
    /** Files in a package, a channel's or a collection's (API-CHANNEL-PACKAGE 確認の手順 2). */
    const val MAX_FILES = 2_100
    /** A channel's package, packed and unpacked (API-CHANNEL-LIST). A collection's is [io.github.duwenji.yorisoi.core.format.material.CollectionValidator.MAX_TOTAL_BYTES]. */
    const val MAX_TOTAL_BYTES = 2 * 1024 * 1024
    /** Every stage of API-CHANNEL-PACKAGE M-1; what the review tools check with. */
    const val ALL_STAGES = 3
    private const val MANIFEST = "channel.json"
    private const val SIGNATURE = "signature.json"
    private const val PROMPTS_DIR = "prompts/"
    private val MEDIA_FIELDS = listOf("resources", "collections", "selectors", "cues")
    /** `spots.skip` objects (REQ-CHANNEL-CONTROLS F-4). */
    const val MAX_SKIP_SPOTS = 50
    private val OSM_ELEMENT = Regex("(node|way|relation)/[1-9][0-9]*")

    /**
     * Checks a channel's files. A third-party package also needs [verifier] for its publisher's
     * signature; built-in channels have none.
     */
    fun check(
        files: StationFiles, origin: StationOrigin, listedAs: ListedAs? = null, verifier: Ed25519Verifier? = null, mediaStage: Int = 0,
        strictness: Strictness = Strictness.REVIEW,
    ): StationCheck = try {
        StationCheck.Ok(validate(files, origin, listedAs, verifier, mediaStage, strictness))
    } catch (e: Reject) {
        StationCheck.Rejected(e.code, e.message.orEmpty())
    }

    /** Unpacks a third-party package (API-CHANNEL-PACKAGE 確認の手順 2) and checks it like [check]. */
    fun checkArchive(
        zip: ByteArray, listedAs: ListedAs? = null, verifier: Ed25519Verifier, mediaStage: Int = 0, strictness: Strictness = Strictness.REVIEW,
    ): StationCheck {
        val files = try {
            PackageArchive.open(zip)
        } catch (e: ArchiveException) {
            return StationCheck.Rejected(RejectCode.BAD_ARCHIVE, e.message.orEmpty())
        }
        return check(files, StationOrigin.THIRD_PARTY, listedAs, verifier, mediaStage, strictness)
    }

    private fun validate(
        files: StationFiles, origin: StationOrigin, listedAs: ListedAs?, verifier: Ed25519Verifier?, mediaStage: Int, strictness: Strictness,
    ): StationPackage {
        val paths = files.list()
        if (paths.size > MAX_FILES) reject(RejectCode.BAD_ARCHIVE, "${paths.size} files (max $MAX_FILES)")
        val totalBytes = paths.sumOf { files.size(it) ?: 0L }
        if (totalBytes > MAX_TOTAL_BYTES) reject(RejectCode.BAD_ARCHIVE, "$totalBytes bytes (max $MAX_TOTAL_BYTES)")

        val json = readJson(files, MANIFEST, RejectCode.BAD_MANIFEST)
        val format = json.int("format")
        if (format != FORMAT) reject(RejectCode.UNSUPPORTED_FORMAT, "format $format")
        // API-CHANNEL-PACKAGE G-3: an app reads a package expecting values newer than it knows.
        val lenient = strictness == Strictness.APP
        val allowed = buildSet {
            add(MANIFEST)
            Slot.entries.forEach { add(it.path) }
            if (origin == StationOrigin.THIRD_PARTY) add(SIGNATURE)
        }
        // Files under resources/ are allowed when a resource points at them; checked with the material below.
        // A slot this app doesn't have is left unused (API-CHANNEL-PACKAGE); any other unknown file is not allowed.
        paths.firstOrNull { it !in allowed && !it.startsWith(ResourceReader.RESOURCES_DIR) && !(lenient && it.startsWith(PROMPTS_DIR)) }
            ?.let { reject(RejectCode.UNEXPECTED_FILE, it) }
        if (origin == StationOrigin.THIRD_PARTY && SIGNATURE !in paths) reject(RejectCode.BAD_SIGNATURE, "no $SIGNATURE")
        val signed = if (origin == StationOrigin.THIRD_PARTY) {
            requireNotNull(verifier) { "a third-party package needs a signature verifier" }
            verifyPackageSignature(files, paths, verifier, SignedKind.CHANNEL)
        } else {
            null
        }

        val manifest = readManifest(json, origin, format, lenient)
        if (signed != null) {
            if (signed.subject != manifest.id || signed.version != manifest.version) {
                reject(RejectCode.BAD_SIGNATURE, "signed for ${signed.subject}@${signed.version}, not ${manifest.id}@${manifest.version}")
            }
            // The key that signed must be the publisher the package and the list name (API-CHANNEL-PACKAGE F-6).
            if (signed.accountId != signed.owner || signed.accountId != manifest.publisher) {
                reject(RejectCode.PUBLISHER_MISMATCH, "signed by ${signed.accountId}, package says ${manifest.publisher}")
            }
        }
        if (listedAs != null) {
            if (manifest.id != listedAs.id || manifest.version != listedAs.version) {
                reject(RejectCode.BAD_MANIFEST, "${manifest.id}@${manifest.version} is listed as ${listedAs.id}@${listedAs.version}")
            }
            if (manifest.publisher != listedAs.publisher) reject(RejectCode.PUBLISHER_MISMATCH, "publisher ${manifest.publisher}")
            // API-CHANNEL-LIST P-19: the list's values are copied from the package, as written.
            val written = writtenEcosystemValues(json)
            listOf("activities" to listedAs.activities, "genres" to listedAs.genres, "requires" to listedAs.requires).forEach { (field, listed) ->
                if (listed != null && listed.toSet() != written.getValue(field).toSet()) {
                    reject(RejectCode.BAD_MANIFEST, "$field ${written.getValue(field)} is listed as $listed")
                }
            }
        }
        val media = readMedia(json, files, paths, mediaStage, lenient, manifest.langs)
        if (!lenient) checkControls(manifest, media)
        return StationPackage(manifest, readSlots(files, paths), media)
    }

    /**
     * What the review turns away across the manifest and the cues (REQ-CHANNEL-CONTROLS): a cue on a spot `spots.skip`
     * names (D-6), a cue for a way of going the channel isn't for (D-12). Material about a skipped spot is in the
     * collections (a channel's own resources have no `about`): [ChannelControls.aboutSkipped] checks those.
     */
    private fun checkControls(manifest: StationManifest, media: StationMedia) {
        for (cue in media.cues) {
            val t = cue.trigger
            if (t is Trigger.Spot) manifest.skipSpots.firstOrNull { it.matches(t.osm, t.name) }
                ?.let { reject(RejectCode.BAD_VALUE, "${cue.id}: on ${t.osm}, which spots.skip leaves out") }
            cue.activities?.firstOrNull { it !in manifest.activities }
                ?.let { reject(RejectCode.BAD_CUE, "${cue.id}: activities ${it.json} is not the channel's") }
        }
    }

    /** The material (手順 8・9・10). Without any stage, a channel that has some can't be shown and isn't read. */
    private fun readMedia(json: JSONObject, files: StationFiles, paths: List<String>, mediaStage: Int, lenient: Boolean, langs: List<String>): StationMedia {
        if (mediaStage <= 0) {
            MEDIA_FIELDS.firstOrNull { json.optList(it).isNotEmpty() }?.let { reject(RejectCode.UNSUPPORTED_RESOURCE, "$it are not supported yet") }
            paths.firstOrNull { it.startsWith(ResourceReader.RESOURCES_DIR) }?.let { reject(RejectCode.UNEXPECTED_FILE, it) }
            // Turning shorthand cues off needs no material stage: those producers are the app's own.
            return StationMedia.NONE.copy(shorthandsOff = CueReader.readShorthands(json, lenient))
        }
        val resources = ResourceReader.read(json, files, inCollection = false, langs = langs)
        val pointed = ResourceReader.files(resources)
        paths.firstOrNull { it.startsWith(ResourceReader.RESOURCES_DIR) && it !in pointed }?.let { reject(RejectCode.UNEXPECTED_FILE, it) }
        val media = CueReader.read(json, resources, lenient)
        // Collections are known only from the list, so what they bring is counted when they are (API-MATERIALS 手順 3・4).
        val needed = MediaStage.required(media)
        if (needed > mediaStage) reject(RejectCode.UNSUPPORTED_RESOURCE, "needs app stage $needed (this one shows up to $mediaStage)")
        return media
    }

    private fun readManifest(json: JSONObject, origin: StationOrigin, format: Int, lenient: Boolean): StationManifest {
        // API-CHANNEL-PACKAGE「アプリでの知らない値」: restricting values the app doesn't know are noted, and the
        // channel isn't used (Compatibility); other unknown values are left out. Without leniency they're rejected.
        val unknownRestrictions = mutableListOf<String>()
        fun unknown(field: String, value: String, restricts: Boolean): Nothing? {
            if (!lenient) reject(RejectCode.BAD_VALUE, "$field \"$value\"")
            if (restricts) unknownRestrictions += "$field \"$value\""
            return null
        }
        val id = json.string("id")
        if (!ID_PATTERN.matches(id)) reject(RejectCode.BAD_VALUE, "id \"$id\"")
        val version = json.int("version")
        if (version < 1) reject(RejectCode.BAD_VALUE, "version $version")
        val publisher = json.optNullable("publisher")?.let { it as? String ?: reject(RejectCode.BAD_MANIFEST, "publisher is not a string") }
        when (origin) {
            StationOrigin.BUILT_IN -> if (publisher != null) reject(RejectCode.BAD_MANIFEST, "a built-in channel has no publisher")
            StationOrigin.THIRD_PARTY -> if (publisher == null || !ACCOUNT_ID_PATTERN.matches(publisher)) {
                reject(RejectCode.BAD_MANIFEST, "publisher \"$publisher\"")
            }
        }
        val lang = json.string("lang")
        if (lang != "ja") reject(RejectCode.BAD_VALUE, "lang \"$lang\"")
        val langs = json.readLangs(lang)

        val talk = json.obj("talk")
        val events = talk.obj("events")
        val spots = json.obj("spots")
        val prefer = spots.kinds("prefer") { unknown("spots.prefer", it, restricts = false) }
        val skipWritten = spots.list("skip")
        val skip = skipWritten.filterIsInstance<String>().distinctOrReject("skip")
            .mapNotNull { value -> parseEnum<SpotKind>(value) ?: unknown("spots.skip", value, restricts = true) }
        val skipSpots = readSkipSpots(skipWritten)
        if (prefer.size > 8) reject(RejectCode.BAD_VALUE, "spots.prefer has ${prefer.size} kinds (max 8)")
        (prefer intersect skip.toSet()).firstOrNull()?.let { reject(RejectCode.BAD_VALUE, "${it.json} is both preferred and skipped") }
        val mood = json.obj("mood")
        val written = json.list("activities").strings("activities", RejectCode.BAD_MANIFEST)
        if (written.size !in 1..4) reject(RejectCode.BAD_VALUE, "activities has ${written.size} values (1..4)")
        val activities = written.distinctOrReject("activities").mapNotNull { parseEnum<Activity>(it) ?: unknown("activities", it, restricts = false) }.toSet()
        val g = json.optList("genres").strings("genres", RejectCode.BAD_MANIFEST)
        if (g.size > 3) reject(RejectCode.BAD_VALUE, "genres has ${g.size} values (max 3)")
        val genres = g.distinctOrReject("genres").mapNotNull { parseEnum<Genre>(it) ?: unknown("genres", it, restricts = false) }.toSet()
        val f = (json.optNullable("requires")?.let { json.obj("requires").optList("features") } ?: emptyList()).strings("requires.features", RejectCode.BAD_MANIFEST)
        if (f.size > 20) reject(RejectCode.BAD_VALUE, "requires.features has ${f.size} values (max 20)")
        val requires = f.distinctOrReject("requires.features").mapNotNull { parseEnum<Feature>(it) ?: unknown("requires.features", it, restricts = true) }.toSet()
        val talkLevel = talk.string("level").let { parseEnum<TalkLevel>(it) ?: unknown("talk.level", it, restricts = true) ?: TalkLevel.QUIET }
        val guideLength = json.obj("guide").string("length").let { parseEnum<GuideLength>(it) ?: unknown("guide.length", it, restricts = true) ?: GuideLength.SHORT }
        val guideRefs = json.obj("guide").let { g -> if (g.optNullable("refs") != null) g.bool("refs") else true }
        // narrator.styles (REQ-NARRATOR-STYLE F-3・F-4): optional; an id the app doesn't know only drops out.
        val narrator = json.optNullable("narrator")?.let { it as? JSONObject ?: reject(RejectCode.BAD_MANIFEST, "narrator is not an object") }
        val narratorStyles = narrator?.optNullable("styles")?.let {
            val written = narrator.list("styles").strings("narrator.styles", RejectCode.BAD_MANIFEST).distinctOrReject("narrator.styles")
            written.mapNotNull { s -> parseEnum<NarratorStyle>(s)?.takeIf { it != NarratorStyle.DEFAULT } ?: unknown("narrator.styles", s, restricts = false) }.toSet()
        }
        val sound = mood.string("sound").let { parseEnum<SoundChoice>(it) ?: unknown("mood.sound", it, restricts = false) ?: SoundChoice.AUTO }
        // calendar (REQ-KOYOMI F-21〜F-23): optional; a kind the app doesn't know only drops out, as an
        // app that doesn't know it never tells it, so leaving it out loosens nothing (G-5).
        val calendar = json.optNullable("calendar")?.let { it as? JSONObject ?: reject(RejectCode.BAD_MANIFEST, "calendar is not an object") }
        fun calendarKinds(key: String): List<CalendarKind> {
            val written = (calendar?.optList(key) ?: emptyList()).strings("calendar.$key", RejectCode.BAD_MANIFEST).distinctOrReject("calendar.$key")
            if (written.size > 10) reject(RejectCode.BAD_VALUE, "calendar.$key has ${written.size} kinds (max 10)")
            return written.mapNotNull { parseEnum<CalendarKind>(it) ?: unknown("calendar.$key", it, restricts = false) }
        }
        val calendarPrefer = calendarKinds("prefer")
        val calendarSkip = calendarKinds("skip")
        (calendarPrefer intersect calendarSkip.toSet()).firstOrNull()?.let { reject(RejectCode.BAD_VALUE, "calendar ${it.json} is both preferred and skipped") }

        val names = json.langTexts("name", langs, 20)
        val summaries = json.langTexts("summary", langs, 60)
        val greetings = json.langTexts("greeting", langs, 60)

        return StationManifest(
            format = format,
            id = id,
            version = version,
            publisher = publisher,
            name = names.getValue(lang),
            summary = summaries.getValue(lang),
            lang = lang,
            greeting = greetings.getValue(lang),
            talkLevel = talkLevel,
            events = TalkEventKind.entries.filter { if (it.required || events.optNullable(it.json) != null) events.bool(it.json) else true }
                .let { if (TalkEventKind.CHAT in it) it else it - TalkEventKind.SONG - TalkEventKind.CALENDAR }.toSet(),
            prefer = prefer,
            skip = skip,
            skipSpots = skipSpots,
            guideLength = guideLength,
            guideRefs = guideRefs,
            narratorStyles = narratorStyles,
            moodTone = mood.bool("tone"),
            sound = sound,
            calendarPrefer = calendarPrefer,
            calendarSkip = calendarSkip,
            activities = activities,
            genres = genres,
            requires = requires,
            agent = ChannelAgent.read(json, lenient),
            unknownRestrictions = unknownRestrictions,
            langs = langs,
            names = names,
            summaries = summaries,
            greetings = greetings,
        )
    }


    private fun readSlots(files: StationFiles, paths: List<String>): Map<Slot, String> {
        val slots = Slot.entries.filter { it.path in paths }.associateWith { slot ->
            val text = decodeUtf8(files.read(slot.path)!!, slot.path, RejectCode.FORBIDDEN_TEXT)
            if (text.startsWith('﻿')) reject(RejectCode.FORBIDDEN_TEXT, "${slot.path}: byte order mark")
            if ('\r' in text) reject(RejectCode.FORBIDDEN_TEXT, "${slot.path}: CR line breaks")
            if ("{{" in text) reject(RejectCode.FORBIDDEN_TEXT, "${slot.path}: \"{{\"")
            findUrl(text)?.let { reject(RejectCode.FORBIDDEN_TEXT, "${slot.path}: URL \"$it\"") }
            if (HEADING_PATTERN.containsMatchIn(text)) reject(RejectCode.FORBIDDEN_TEXT, "${slot.path}: heading")
            val trimmed = text.trim()
            if (trimmed.isEmpty()) reject(RejectCode.BAD_VALUE, "${slot.path} is empty")
            val chars = trimmed.charCount()
            if (chars > slot.maxChars) reject(RejectCode.SLOT_TOO_LONG, "${slot.path}: $chars chars (max ${slot.maxChars})")
            trimmed
        }
        val total = slots.values.sumOf { it.charCount() }
        if (total > Slot.MAX_TOTAL_CHARS) reject(RejectCode.SLOT_TOO_LONG, "slots total $total chars (max ${Slot.MAX_TOTAL_CHARS})")
        return slots
    }

    /** The OSM spots in `spots.skip` (REQ-CHANNEL-CONTROLS D-3・D-5, F-4): `{ "osm", "name"? }`, up to [MAX_SKIP_SPOTS]. */
    private fun readSkipSpots(written: List<Any>): List<SpotRef> {
        written.firstOrNull { it !is String && it !is JSONObject }?.let { reject(RejectCode.BAD_MANIFEST, "spots.skip holds $it") }
        val spots = written.filterIsInstance<JSONObject>().map { o ->
            o.keySet().firstOrNull { it != "osm" && it != "name" }?.let { reject(RejectCode.BAD_VALUE, "spots.skip: \"$it\"") }
            val osm = o.string("osm", RejectCode.BAD_VALUE)
            if (!OSM_ELEMENT.matches(osm)) reject(RejectCode.BAD_VALUE, "spots.skip: osm \"$osm\"")
            SpotRef(osm, o.optString("name", RejectCode.BAD_VALUE)?.also { checkLength("spots.skip $osm name", it, 1, 60) })
        }
        if (spots.size > MAX_SKIP_SPOTS) reject(RejectCode.BAD_VALUE, "spots.skip has ${spots.size} spots (max $MAX_SKIP_SPOTS)")
        spots.groupBy { it.osm }.values.firstOrNull { it.size > 1 }?.let { reject(RejectCode.BAD_VALUE, "spots.skip: ${it[0].osm} twice") }
        return spots
    }

    private fun JSONObject.kinds(key: String, unknown: (String) -> Nothing?): List<SpotKind> {
        val written = list(key).strings(key, RejectCode.BAD_MANIFEST).distinctOrReject(key)
        return written.mapNotNull { value -> parseEnum<SpotKind>(value) ?: unknown(value) }
    }


    /** `activities`, `genres` and `requires.features` as written. */
    private fun writtenEcosystemValues(json: JSONObject): Map<String, List<String>> = mapOf(
        "activities" to json.list("activities").strings("activities", RejectCode.BAD_MANIFEST),
        "genres" to json.optList("genres").strings("genres", RejectCode.BAD_MANIFEST),
        "requires" to (json.optNullable("requires")?.let { json.obj("requires").optList("features") } ?: emptyList())
            .strings("requires.features", RejectCode.BAD_MANIFEST),
    )
}

/** Which kind of package a `signature.json` signs: its payload `type`, and the fields naming it and its owner. */
internal enum class SignedKind(val type: String, val subjectKey: String, val ownerKey: String) {
    CHANNEL("channel-package", "channel", "publisher"),
    COLLECTION("collection-package", "collection", "producer"),
}

/**
 * `signature.json` (API-CHANNEL-PACKAGE F-6; for collections, API-MATERIALS): the owner's Ed25519 signature over the
 * SHA-256 of every other file. Every file must be listed and match, and nothing else may be listed.
 */
internal fun verifyPackageSignature(files: StationFiles, paths: List<String>, verifier: Ed25519Verifier, kind: SignedKind): SignedFiles {
    val name = "signature.json"
    val doc = try {
        JSONObject(decodeUtf8(files.read(name)!!, name, RejectCode.BAD_SIGNATURE))
    } catch (e: JSONException) {
        reject(RejectCode.BAD_SIGNATURE, "$name: ${e.message}")
    }
    fun bytes(key: String): ByteArray =
        decodeBase64Url(doc.optString(key, "")) ?: reject(RejectCode.BAD_SIGNATURE, "$name: $key is not base64url")
    val payloadBytes = bytes("payload")
    val publicKey = bytes("publisherKey")
    if (publicKey.size != 32) reject(RejectCode.BAD_SIGNATURE, "publisherKey is not 32 bytes")
    if (!verifier.verify(publicKey, payloadBytes, bytes("sig"))) reject(RejectCode.BAD_SIGNATURE, "the signature does not verify")

    val payload = try {
        JSONObject(decodeUtf8(payloadBytes, "$name payload", RejectCode.BAD_SIGNATURE))
    } catch (e: JSONException) {
        reject(RejectCode.BAD_SIGNATURE, "payload: ${e.message}")
    }
    if (payload.optString("type") != kind.type) reject(RejectCode.BAD_SIGNATURE, "payload type ${payload.optString("type")}")
    val listed = payload.optJSONObject("files") ?: reject(RejectCode.BAD_SIGNATURE, "payload has no files")
    val signedPaths = listed.keys().asSequence().toSet() // keys(): Android's org.json has no keySet()
    val present = paths.filter { it != name }.toSet()
    (present - signedPaths).firstOrNull()?.let { reject(RejectCode.BAD_SIGNATURE, "$it is not signed") }
    (signedPaths - present).firstOrNull()?.let { reject(RejectCode.BAD_SIGNATURE, "$it is signed but missing") }
    for (path in present) {
        if (sha256(files.read(path)!!).hex() != listed.optString(path)) reject(RejectCode.BAD_SIGNATURE, "$path differs from what was signed")
    }
    val version = payload.opt("version")
    return SignedFiles(
        subject = payload.optString(kind.subjectKey),
        version = if (version is Int) version else reject(RejectCode.BAD_SIGNATURE, "payload version is not an integer"),
        owner = payload.optString(kind.ownerKey),
        accountId = AccountIds.of(publicKey),
    )
}
