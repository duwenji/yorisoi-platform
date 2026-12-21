package io.github.duwenji.yorisoi.kit.requests

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What the AI's answer to the user's words (段 2, F-13) came to. */
sealed interface RequestReading {
    /** A request to search for. */
    data class Read(val request: Request) : RequestReading

    /** Nothing a map can answer (a booking, the weather, a chat): the kind is empty (F-14). */
    data class NotAKind(val unsupported: List<String>) : RequestReading

    /** Not the JSON asked for, or a kind not in the list: asked once more, then given up (F-13). */
    data object Unreadable : RequestReading
}

/**
 * Reads the AI's answer to core-prompt `common/request/system` (F-13): `{"kind": …, "conditions": [{"code", "value"}],
 * "within_minutes": …, "unsupported": […]}`. The JSON is taken from the first `{` to the last `}`, as a model sometimes
 * wraps it in a code fence. Values not in the lists are dropped by [Request.parse] (F-1).
 */
object RequestReply {
    fun read(reply: String, mover: Mover): RequestReading {
        val start = reply.indexOf('{')
        val end = reply.lastIndexOf('}')
        if (start < 0 || end <= start) return RequestReading.Unreadable
        val json = try {
            JSONObject(reply.substring(start, end + 1))
        } catch (e: JSONException) {
            return RequestReading.Unreadable
        }
        if (!json.has("kind")) return RequestReading.Unreadable
        val unsupported = strings(json.optJSONArray("unsupported"))
        if (json.isNull("kind")) return RequestReading.NotAKind(unsupported)
        val conditions = json.optJSONArray("conditions")?.let { list ->
            (0 until list.length()).mapNotNull { i ->
                val c = list.optJSONObject(i) ?: return@mapNotNull null
                val code = c.optString("code").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                code to (if (c.isNull("value")) null else c.optString("value"))
            }
        }.orEmpty()
        val within = if (json.isNull("within_minutes")) null else json.optInt("within_minutes", 0).takeIf { it > 0 }
        val request = Request.parse(json.optString("kind"), conditions, within, unsupported, mover) ?: return RequestReading.Unreadable
        return RequestReading.Read(request)
    }

    private fun strings(list: JSONArray?): List<String> =
        if (list == null) emptyList() else (0 until list.length()).mapNotNull { list.opt(it) as? String }
}
