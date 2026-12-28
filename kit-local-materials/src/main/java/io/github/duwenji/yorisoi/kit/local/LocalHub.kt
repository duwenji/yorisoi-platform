package io.github.duwenji.yorisoi.kit.local

import android.content.Context
import io.github.duwenji.yorisoi.kit.geo.Geohash
import io.github.duwenji.yorisoi.kit.llm.RelayClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.Instant

/**
 * The studio in the apps (kit-local-materials): its settings, what the device keeps, the feed of
 * the walk or ride in progress, and what the screens do with notes and placements. Without the operator's
 * relay there is no studio ([available] is false). With [ads] the app also takes the paid studios: it then
 * declares ads on Google Play (REQ-STUDIO D-36). [play] plays a studio's audio again when its card is opened, in
 * its turn among what the app says (kit-voice `Speaker.play`).
 */
class LocalHub(context: Context, relay: RelayClient?, baseUrl: String, private val play: (File) -> Unit, private val ads: Boolean = false) {
    val settings = LocalSettingsStore(context)
    private val memory = LocalMemory(File(context.filesDir, "studio.json"))
    private val client: LocalClient? = relay?.let { LocalClient(baseUrl, RelayTokens(it)) }
    private val clips = ClipCache(File(context.cacheDir, "studio-clips"))
    val recognizer = NoteRecognizer(context)

    private val _feed = MutableStateFlow<LocalFeed?>(null)
    /** The feed of the walk or ride in progress; null outside a walk. */
    val feed: StateFlow<LocalFeed?> = _feed.asStateFlow()

    val available: Boolean get() = client != null

    /** Whether this device can place notes: the studio, and on-device speech recognition (REQ-NOTES F-2). */
    val canPlace: Boolean get() = client != null && recognizer.available

    /** A walk or ride starts: a new feed, which first sends what an earlier one couldn't. */
    fun startOuting(): LocalFeed? {
        val c = client ?: return null
        return LocalFeed(c, memory, clips, { settings.settings.value }, ads = ads).also { _feed.value = it }
    }

    fun endOuting() {
        _feed.value = null
    }

    /** The note terms to agree to before placing a note, or null when the current ones are agreed to. */
    suspend fun termsToAccept(): Terms? {
        val terms = client?.terms() ?: return null
        return terms.takeIf { it.version > settings.settings.value.termsVersion }
    }

    fun acceptTerms(version: Int) = settings.update { it.copy(termsVersion = version) }

    /** Places a note where the user is, rounded to its geohash7 (REQ-NOTES D-4). */
    suspend fun place(text: String, lat: Double, lon: Double, spotName: String?, ttl: NoteTtl): PlacedNote =
        client!!.placeNote(text, Geohash.encode(lat, lon, 7), spotName, ttl, settings.settings.value.termsVersion)

    fun liked(note: Note): Boolean = memory.isLiked(note.id)

    fun like(note: Note) {
        _feed.value?.like(note) ?: memory.like(note.id, Instant.now())
    }

    /** A card was opened: counted, and a studio's audio is played again. */
    fun open(reading: Reading) {
        _feed.value?.opened(reading) ?: memory.markOpened(LocalFeed.refOf(reading), Instant.now())
        (reading as? Reading.OfStudio)?.audio?.let(play)
    }

    suspend fun report(reading: Reading, reason: ReportReason) = client!!.report(LocalFeed.refOf(reading), reason)

    /** Blocks the author of [note]; its text is kept on the device to show which block it is. */
    suspend fun block(note: Note) {
        val block = client!!.block(note.id)
        memory.rememberBlock(block.id, note.text, Instant.now())
        _feed.value?.dropNote(note.id)
    }

    /** The blocks, each with the text of the note it was made from when the device still has it. */
    suspend fun blocks(): List<Pair<Block, String?>> = client!!.blocks().map { it to memory.blockLabel(it.id) }

    suspend fun unblock(id: String) {
        client!!.unblock(id)
        memory.forgetBlock(id, Instant.now())
    }

    suspend fun myNotes(): Pair<List<MyNote>, Int> = client!!.myNotes()

    suspend fun deleteNote(id: String) = client!!.deleteNote(id)
}
