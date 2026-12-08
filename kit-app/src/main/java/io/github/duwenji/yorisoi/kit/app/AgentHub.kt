package io.github.duwenji.yorisoi.kit.app

import android.content.SharedPreferences
import io.github.duwenji.yorisoi.core.agent.AgentTools
import io.github.duwenji.yorisoi.core.web.ExclusionList
import io.github.duwenji.yorisoi.core.web.Ledger
import io.github.duwenji.yorisoi.kit.agent.DayCount
import io.github.duwenji.yorisoi.kit.agent.Preparer
import io.github.duwenji.yorisoi.kit.agent.PrepRecord
import io.github.duwenji.yorisoi.kit.agent.ThreadStore
import io.github.duwenji.yorisoi.kit.calendar.SeasonObsFile
import io.github.duwenji.yorisoi.kit.geo.Municipalities
import io.github.duwenji.yorisoi.kit.geo.Municipality
import io.github.duwenji.yorisoi.kit.llm.AiGateway
import io.github.duwenji.yorisoi.kit.web.DeliveredFiles
import io.github.duwenji.yorisoi.kit.web.FileStore
import io.github.duwenji.yorisoi.kit.web.HintCache
import io.github.duwenji.yorisoi.kit.web.PageFetcher
import io.github.duwenji.yorisoi.kit.web.WebHttp
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.GZIPInputStream

/**
 * What the preparer needs on this device, shared by the walks and rides (platform AGENT A-14・A-26・A-28・A-34):
 * the operator's delivered files (the municipalities' points, the ledger, the exclusion list, the season's
 * observations) from where the spot tiles are served, the page and hint caches, and the preparer with its
 * kept threads and the day's count of calls.
 *
 * @param baseUrl where the spot tiles are served (with a trailing slash)
 * @param gateway the AI, for the preparer (its model on today's route) and the hint maker
 */
class AgentHub(
    dir: File,
    baseUrl: String,
    userAgent: String,
    val gateway: AiGateway,
    prefs: SharedPreferences,
    dailyLimit: () -> Int,
    onRecord: (PrepRecord) -> Unit,
) {
    private val base = baseUrl.trimEnd('/') + "/"
    private val http = WebHttp(userAgent)
    private val delivered = DeliveredFiles(http, FileStore(File(dir, "delivered"), 4_000_000))
    val fetcher = PageFetcher(http, FileStore(File(dir, "pages"), 14_000_000))
    val hints = HintCache(FileStore(File(dir, "hints"), 2_000_000))
    val tools: AgentTools = AgentTools.load()
    val threads = ThreadStore(File(dir, "threads"))
    val preparer = Preparer(tools, { gateway.preparer(tools) }, threads, dailyLimit, PrefsDayCount(prefs), onRecord = onRecord)

    private var points: Pair<Set<String>, Municipalities>? = null

    /** What the preparer looked up of the spots ahead on this walk or ride, by spot id (A-41); the narration takes them. */
    private val spotHints = java.util.concurrent.ConcurrentHashMap<String, SpotHint>()

    fun spotHint(spotId: String): SpotHint? = spotHints[spotId]

    fun putSpotHint(spotId: String, hint: SpotHint) {
        spotHints[spotId] = hint
    }

    /** A walk's or ride's end: the spots' hints go (their threads stay kept 7 days, A-34). */
    fun endOuting() = spotHints.clear()

    /** Which municipality ([lat], [lon]) is in, worked out on the device (A-14); null at sea or before the files come. */
    suspend fun municipalityAt(lat: Double, lon: Double): Municipality? {
        val index = text("municipality-points/index.json", WEEK) ?: return null
        val prefs = Municipalities.prefecturesAt(index, lat, lon).toSet()
        if (prefs.isEmpty()) return null
        val kept = points
        val m = if (kept != null && kept.first == prefs) kept.second else {
            val csv = prefs.mapNotNull { pp -> text("municipality-points/$pp.csv", WEEK) }
            if (csv.isEmpty()) return null
            // Each file has its header; the parser drops the first line, so the rest are joined without theirs.
            Municipalities.parse(csv.first() + csv.drop(1).joinToString("") { it.substringAfter('\n') }).also { points = prefs to it }
        }
        return m.at(lat, lon)
    }

    /** The ledger rows for [prefecture] and the nation (A-26), as fetched within a week; none before they come. */
    suspend fun ledgers(prefecture: String): List<Ledger> = listOf("00", prefecture).mapNotNull { pp ->
        text("web-sources/$pp.json", WEEK)?.let { runCatching { Ledger.parse(it) }.getOrNull() }
    }

    /** The exclusion list (A-26), fetched again after 6 hours; null when it was never fetched. */
    suspend fun exclusion(): ExclusionList? = text("web-exclusion.json", Duration.ofHours(6))?.let { runCatching { ExclusionList.parse(it) }.getOrNull() }

    /** The season's observations of the cold season [today] is in (A-28), fetched again after an hour. */
    suspend fun seasonObs(today: LocalDate): SeasonObsFile? {
        val season = if (today.monthValue >= 8) today.year + 1 else today.year
        return text("season-obs/$season.json", Duration.ofHours(1))?.let { runCatching { SeasonObsFile.parse(it) }.getOrNull() }
    }

    /** The settings'「キャッシュを消す」 and clearing the history (A-34・A-48). */
    fun clear() {
        threads.clear()
    }

    private suspend fun text(path: String, maxAge: Duration): String? {
        val bytes = delivered.get(base + path, maxAge).bytes ?: return null
        // The files are put gzipped; OkHttp undoes it unless the server's header was lost on the way.
        val plain = if (bytes.size > 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) GZIPInputStream(bytes.inputStream()).readBytes() else bytes
        return plain.toString(Charsets.UTF_8)
    }

    private class PrefsDayCount(private val prefs: SharedPreferences) : DayCount {
        override fun today(): Int {
            // The day is Japan's, as the relay's and the threads' are, whatever the device's zone.
            val day = LocalDate.now(ZoneId.of("Asia/Tokyo")).toString()
            if (prefs.getString(KEY_DAY, null) != day) prefs.edit().putString(KEY_DAY, day).putInt(KEY_CALLS, 0).apply()
            return prefs.getInt(KEY_CALLS, 0)
        }

        override fun add(n: Int) {
            prefs.edit().putInt(KEY_CALLS, today() + n).apply()
        }
    }

    private companion object {
        val WEEK: Duration = Duration.ofDays(7)
        const val KEY_DAY = "agent_day"
        const val KEY_CALLS = "agent_day_calls"
    }
}
