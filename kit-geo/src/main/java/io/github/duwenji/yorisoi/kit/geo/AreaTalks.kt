package io.github.duwenji.yorisoi.kit.geo

import org.json.JSONObject
import java.io.File

/**
 * What was said of the towns, rivers and roads (the topic 地名と土地の話, platform REQ-RICH-TALK F-16), kept on
 * the phone across walks and rides: one not talked of yet is chosen first, then the one talked of longest ago, with what was
 * said then, so that it is told another way. Only the [MAX] latest are kept.
 */
class AreaTalks(private val file: File) {
    private data class Talk(val at: Long, val text: String)

    private val talks: MutableMap<String, Talk> = read()

    /** The area to talk of next among [areas] (in their order), leaving out [skip] (those talked of on this walk or ride). */
    @Synchronized
    fun choose(areas: List<AreaRef>, skip: Set<String>): AreaRef? {
        val left = areas.filter { it.id !in skip }
        return left.firstOrNull { it.id !in talks } ?: left.minByOrNull { talks.getValue(it.id).at }
    }

    /** What was said of [id] last time, or null. */
    @Synchronized
    fun before(id: String): String? = talks[id]?.text

    @Synchronized
    fun said(id: String, text: String, at: Long) {
        talks[id] = Talk(at, text)
        if (talks.size > MAX) talks.entries.sortedBy { it.value.at }.take(talks.size - MAX).forEach { talks.remove(it.key) }
        write()
    }

    private fun read(): MutableMap<String, Talk> {
        val o = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return mutableMapOf()
        return o.keys().asSequence().mapNotNull { id ->
            o.optJSONObject(id)?.let { t -> id to Talk(t.optLong("at"), t.optString("text")) }
        }.toMap(mutableMapOf())
    }

    private fun write() {
        val o = JSONObject()
        for ((id, t) in talks) o.put(id, JSONObject().put("at", t.at).put("text", t.text))
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(o.toString())
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }

    companion object {
        const val MAX = 500
    }
}
