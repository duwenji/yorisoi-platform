package io.github.duwenji.yorisoi.kit.local

import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.llm.RelayClient
import io.github.duwenji.yorisoi.kit.llm.RelayException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** A note as the studio lists it (API-LOCAL-MATERIALS「一言の項目」). */
data class Note(
    val id: String,
    val text: String,
    /** geohash7 */
    val cell: String,
    val spotName: String?,
    val expiresAt: Instant,
    val mine: Boolean,
)

data class StudioAudio(val url: String, val durationSec: Double, val bytes: Long, val contentType: String, val sha256: String)

/** Reading hours in Japan, `HH:mm` to `HH:mm`. */
data class Hours(val from: String, val to: String)

/** A studio as the studio lists it (API-LOCAL-MATERIALS「スタジオの項目」). */
data class Studio(
    val id: String,
    val providerName: String,
    /** One of the studio categories (API-MATERIALS「スタジオの分類」, core-format `StudioCategory`). */
    val category: String,
    val text: String,
    val audio: StudioAudio?,
    /** geohash6 */
    val cells: List<String>,
    val startsAt: Instant,
    val endsAt: Instant,
    val hours: Hours?,
    /** The publishers whose channels alone may read it out (account ids, REQ-STUDIO D-27); null: any channel. */
    val publishers: Set<String>? = null,
    /** Paid for: said and shown to be an advertisement (REQ-STUDIO D-29). */
    val ad: Boolean = false,
)

/** The kinds of studio asked for (API-LOCAL-MATERIALS「指定のあるスタジオ」). */
enum class StudioKind(val wire: String) {
    /** For any channel. */
    OPEN("studio"),
    /** For the channels of the publishers it names, unpaid. */
    DESIGNATED("studio-designated"),
    /** Paid for, and so for the publishers it names (REQ-STUDIO D-28). */
    AD("studio-ad"),
}

data class CellList(val notes: List<Note>, val studios: List<Studio>, val fetchedAt: Instant, val refetchAfterSec: Int)

data class PlacedNote(val id: String, val expiresAt: Instant, val remainingToday: Int)

/** API-LOCAL-MATERIALS「概数」: null below 3. */
data class Approx(val atLeast: Int)

data class MyNote(
    val id: String,
    val text: String,
    val cell: String,
    val spotName: String?,
    val expiresAt: Instant,
    /** `active`, `hidden` (by reports) or `removed`. */
    val state: String,
    val heard: Approx?,
    val likes: Approx?,
)

data class Block(val id: String, val createdAt: Instant, val expiresAt: Instant)

data class Terms(val version: Int, val url: String)

enum class NoteTtl(val wire: String) { HOUR("1h"), DAY("24h"), WEEK("7d") }

enum class ReportReason(val wire: String) { DANGER("danger"), HARASSMENT("harassment"), AD("ad"), RIGHTS("rights"), INAPPROPRIATE("inappropriate"), OTHER("other") }

/**
 * One heard or opened note or studio (API-LOCAL-MATERIALS `reactions`). [channel] is the one that read a studio
 * out: [BUILTIN], or `{list id}/{channel id}`; null when it isn't sent (REQ-STUDIO D-26).
 */
data class Ref(val type: String, val id: String, val channel: String? = null) {
    companion object {
        const val BUILTIN = "builtin"
        fun note(id: String) = Ref("note", id)
        fun studio(id: String, channel: String? = null) = Ref("studio", id, channel)
    }
}

/**
 * A studio failure: [code] is API-LOCAL-MATERIALS's, or `network` when the studio couldn't be reached.
 * [until] (a ban) and [resetsAt] (today's notes) come with some codes.
 */
class LocalException(
    val code: String,
    message: String,
    val until: Instant? = null,
    val resetsAt: Instant? = null,
    cause: Throwable? = null,
) : IOException(message, cause)

/** Where the studio's bearer token comes from: the operator's AI relay (API-LOCAL-MATERIALS ST-2). */
interface LocalTokens {
    suspend fun token(): String
    fun forget()
}

/** What [LocalFeed] needs of the studio; [LocalClient] in the app, a fake in tests. */
interface LocalApi {
    /** What is in [cells]: notes when [notes], and the [studios] kinds. Never says which channel is in use (ST-9). */
    suspend fun cells(cells: List<String>, notes: Boolean, studios: Set<StudioKind>): CellList
    suspend fun reactions(heard: List<Ref>, opened: List<Ref>, liked: List<String>)
}

/** The studio's API for the apps (platform API-LOCAL-MATERIALS). */
class LocalClient(
    baseUrl: String,
    private val tokens: LocalTokens,
    private val http: OkHttpClient = defaultHttp,
) : LocalApi {
    private val base = baseUrl.trimEnd('/')

    override suspend fun cells(cells: List<String>, notes: Boolean, studios: Set<StudioKind>): CellList {
        val kinds = (listOfNotNull("note".takeIf { notes }) + studios.sorted().map { it.wire }).joinToString(",")
        val url = "$base/v1/local/cells".toHttpUrl().newBuilder()
            .addQueryParameter("cells", cells.joinToString(","))
            .addQueryParameter("kinds", kinds)
            .build().toString()
        val out = authorized { token -> call("GET", url, null, token) }!!
        return CellList(
            notes = out.getJSONArray("notes").objects().map(::note),
            studios = out.getJSONArray("studios").objects().map(::studio),
            fetchedAt = Instant.parse(out.getString("fetchedAt")),
            refetchAfterSec = out.optInt("refetchAfterSec", 300),
        )
    }

    suspend fun placeNote(text: String, cell: String, spotName: String?, ttl: NoteTtl, termsVersion: Int): PlacedNote {
        val body = JSONObject().put("text", text).put("cell", cell).put("ttl", ttl.wire).put("termsVersion", termsVersion)
        spotName?.let { body.put("spotName", it) }
        val out = authorized { token -> call("POST", "$base/v1/local/notes", body, token) }!!
        return PlacedNote(out.getString("id"), Instant.parse(out.getString("expiresAt")), out.getInt("remainingToday"))
    }

    /** My notes still up, and today's notes left. */
    suspend fun myNotes(): Pair<List<MyNote>, Int> {
        val out = authorized { token -> call("GET", "$base/v1/local/notes/mine", null, token) }!!
        val notes = out.getJSONArray("notes").objects().map {
            MyNote(
                it.getString("id"), it.getString("text"), it.getString("cell"), it.optStringOrNull("spotName"),
                Instant.parse(it.getString("expiresAt")), it.getString("state"), approx(it.opt("heard")), approx(it.opt("likes")),
            )
        }
        return notes to out.getInt("remainingToday")
    }

    suspend fun deleteNote(id: String) {
        authorized { token -> call("DELETE", "$base/v1/local/notes/$id", null, token) }
    }

    override suspend fun reactions(heard: List<Ref>, opened: List<Ref>, liked: List<String>) {
        val refs = { list: List<Ref> -> JSONArray(list.map { JSONObject().put("type", it.type).put("id", it.id).putOpt("channel", it.channel) }) }
        val body = JSONObject().put("heard", refs(heard)).put("opened", refs(opened)).put("liked", JSONArray(liked))
        authorized { token -> call("POST", "$base/v1/local/reactions", body, token) }
    }

    suspend fun report(ref: Ref, reason: ReportReason) {
        val body = JSONObject().put("type", ref.type).put("id", ref.id).put("reason", reason.wire)
        authorized { token -> call("POST", "$base/v1/local/reports", body, token) }
    }

    suspend fun block(noteId: String): Block {
        val out = authorized { token -> call("POST", "$base/v1/local/blocks", JSONObject().put("noteId", noteId), token) }!!
        return Block(out.getString("id"), Instant.parse(out.getString("createdAt")), Instant.parse(out.getString("createdAt")).plusSeconds(365L * 24 * 3600))
    }

    suspend fun blocks(): List<Block> {
        val out = authorized { token -> call("GET", "$base/v1/local/blocks", null, token) }!!
        return out.getJSONArray("blocks").objects().map { Block(it.getString("id"), Instant.parse(it.getString("createdAt")), Instant.parse(it.getString("expiresAt"))) }
    }

    suspend fun unblock(id: String) {
        authorized { token -> call("DELETE", "$base/v1/local/blocks/$id", null, token) }
    }

    suspend fun terms(): Terms {
        val out = withContext(Dispatchers.IO) { call("GET", "$base/v1/local/terms", null, null)!! }
        return Terms(out.getInt("version"), out.getString("url"))
    }

    /** Runs [block] with the relay's token, once more with a new session if the token was unknown. */
    private suspend fun authorized(block: (String) -> JSONObject?): JSONObject? = withContext(Dispatchers.IO) {
        try {
            block(tokens.token())
        } catch (e: LocalException) {
            if (e.code != "token_invalid") throw e
            tokens.forget()
            block(tokens.token())
        }
    }

    private fun call(method: String, url: String, body: JSONObject?, token: String?): JSONObject? {
        val request = Request.Builder()
            .url(url)
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .method(method, body?.toString()?.toRequestBody(JSON))
            .build()
        try {
            http.newCall(request).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (res.isSuccessful) return if (text.isBlank()) null else JSONObject(text)
                val problem = try {
                    JSONObject(text)
                } catch (e: JSONException) {
                    JSONObject()
                }
                // WAF answers 429 without a problem body (API-LOCAL-MATERIALS エラー表).
                val code = problem.optString("code").ifEmpty {
                    when {
                        res.code == 429 -> "too_many_requests"
                        res.code >= 500 -> "upstream_error"
                        else -> "invalid_request"
                    }
                }
                throw LocalException(
                    code, messageFor(code),
                    until = problem.optStringOrNull("until")?.let(Instant::parse),
                    resetsAt = problem.optStringOrNull("resetsAt")?.let(Instant::parse),
                )
            }
        } catch (e: LocalException) {
            throw e
        } catch (e: IOException) {
            throw LocalException("network", messageFor("network"), cause = e)
        } catch (e: JSONException) {
            throw LocalException("invalid_response", messageFor("invalid_response"), cause = e)
        }
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        internal val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            // A note's check calls the operator's AI before answering.
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .build()

        /** What the user is told about a note that wasn't placed, or another failure. */
        fun messageFor(code: String): String = when (code) {
            "network" -> localized("スタジオに接続できませんでした", "Could not connect to the studio", "无法连接到工作室", "스튜디오에 연결할 수 없었습니다")
            "invalid_response" -> localized(
                "スタジオの応答を解釈できませんでした", "Could not read the studio's reply", "无法解析工作室的回复", "스튜디오의 응답을 해석할 수 없었습니다",
            )
            "note_rejected" -> localized("置けませんでした", "It could not be placed", "无法放置", "남길 수 없었습니다")
            "daily_note_limit" -> localized(
                "今日置ける一言（10 件）を使い切りました", "Today's words (10) are used up", "今天可以留下的话（10 条）已用完", "오늘 남길 수 있는 한마디(10개)를 모두 사용했습니다",
            )
            "author_banned" -> localized("この端末からは一言を置けません", "Words can't be placed from this device", "此设备无法留下话语", "이 기기에서는 한마디를 남길 수 없습니다")
            "area_closed" -> localized("この辺りには置けません", "Words can't be placed around here", "这一带无法留下话语", "이 근처에는 남길 수 없습니다")
            "terms_not_accepted" -> localized(
                "利用規約に同意してから置いてください", "Agree to the terms of use first", "请先同意使用条款再留下", "이용약관에 동의한 뒤 남겨 주세요",
            )
            "text_too_long" -> localized("60 文字までです", "Up to 60 characters", "最多 60 个字", "60자까지입니다")
            "relay_paused", "upstream_error" -> localized(
                "今は置けません。少し待ってからお試しください", "Words can't be placed now. Try again in a while", "现在无法留下，请稍后再试", "지금은 남길 수 없습니다. 잠시 후 다시 시도해 주세요",
            )
            "local_paused" -> localized("スタジオは今止まっています", "The studio is paused now", "工作室目前已暂停", "스튜디오는 지금 멈춰 있습니다")
            "too_many_requests" -> localized(
                "混み合っています。少し待ってからお試しください", "It's busy. Try again in a while", "目前繁忙，请稍后再试", "혼잡합니다. 잠시 후 다시 시도해 주세요",
            )
            else -> localized("スタジオでエラーが発生しました", "The studio had an error", "工作室出现错误", "스튜디오에서 오류가 발생했습니다")
        }

        internal fun note(o: JSONObject) = Note(
            o.getString("id"), o.getString("text"), o.getString("cell"), o.optStringOrNull("spotName"),
            Instant.parse(o.getString("expiresAt")), o.optBoolean("mine", false),
        )

        internal fun studio(o: JSONObject) = Studio(
            id = o.getString("id"),
            providerName = o.getString("providerName"),
            category = o.getString("category"),
            text = o.getString("text"),
            audio = o.optJSONObject("audio")?.let {
                StudioAudio(it.getString("url"), it.getDouble("durationSec"), it.getLong("bytes"), it.getString("contentType"), it.getString("sha256"))
            },
            cells = o.getJSONArray("cells").let { a -> (0 until a.length()).map(a::getString) },
            startsAt = Instant.parse(o.getString("startsAt")),
            endsAt = Instant.parse(o.getString("endsAt")),
            hours = o.optJSONObject("hours")?.let { Hours(it.getString("from"), it.getString("to")) },
            // Named but unreadable, it is nobody's: a restriction never loosens by being misread.
            publishers = if (o.has("publishers")) {
                o.optJSONArray("publishers")?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? String }.toSet() }.orEmpty()
            } else {
                null
            },
            ad = o.has("ad") && o.opt("ad") != false,
        )

        private fun approx(value: Any?): Approx? = (value as? JSONObject)?.let { Approx(it.getInt("atLeast")) }
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)

internal fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null

/**
 * The relay's session as the studio's tokens (API-LOCAL-MATERIALS ST-2). Without one (the relay refuses this
 * device, it can't be reached, Play Integrity fails) the studio fails as it does for any other reason: a walk
 * catches only [LocalException], and any other exception would stop the app.
 */
class RelayTokens(private val relay: RelayClient) : LocalTokens {
    override suspend fun token(): String = try {
        relay.token()
    } catch (e: CancellationException) {
        throw e
    } catch (e: RelayException) {
        throw LocalException(e.code, e.message ?: LocalClient.messageFor(e.code), cause = e)
    } catch (e: Exception) {
        throw LocalException("upstream_error", LocalClient.messageFor("upstream_error"), cause = e)
    }

    override fun forget() = relay.forgetToken()
}
