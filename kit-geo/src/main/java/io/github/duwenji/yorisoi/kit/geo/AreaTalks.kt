package io.github.duwenji.yorisoi.kit.geo

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * What was said of the towns, rivers and roads (the topic 地名と土地の話, platform REQ-RICH-TALK F-16), kept on
 * the phone across walks and rides: one not talked of yet is chosen first, then the one talked of longest ago, with what was
 * said then, so that it is told another way. Kept with each are marks of the channel's texts it was told from: with a text not
 * told of yet, a place is new, as what was said then may gainsay it. Only the [MAX] latest are kept. They are kept by [AreaRef.key], so a river is
 * one whichever stretch is near (platform REQ-AREA-MATERIALS D-6).
 */
class AreaTalks(private val file: File) {
    private data class Talk(val at: Long, val text: String, val marks: Set<String>)

    private val talks: MutableMap<String, Talk> = read()

    /**
     * The area to talk of next among [areas] (in their order), leaving out [skip] (the keys of those talked of on this walk
     * or ride): of those not talked of yet, one the channel wrote of (with [grounds], its texts about it now) before the
     * others (REQ-AREA-MATERIALS D-5).
     */
    @Synchronized
    fun choose(areas: List<AreaRef>, skip: Set<String>, grounds: (AreaRef) -> List<String> = { emptyList() }): AreaRef? {
        val left = areas.filter { it.key !in skip }
        val texts = left.associate { it.key to grounds(it) }
        val fresh = left.filter { !told(it.key, texts.getValue(it.key)) }
        return fresh.firstOrNull { texts.getValue(it.key).isNotEmpty() } ?: fresh.firstOrNull() ?: left.minByOrNull { talks.getValue(it.key).at }
    }

    /** What was said of [key] last time; null when it is new, with the channel's texts about it now ([grounds]) not all told of. */
    @Synchronized
    fun before(key: String, grounds: List<String>): String? = talks[key]?.takeIf { told(key, grounds) }?.text

    /**
     * [text] was said of [key], told from the channel's texts [grounds]. The texts told of before stay told, as the next
     * channel may have none or others; what was told from a text isn't given up for what was told without one.
     */
    @Synchronized
    fun said(key: String, text: String, grounds: List<String>, at: Long) {
        val old = talks[key]
        val marks = old?.marks.orEmpty() + grounds.map(::mark)
        talks[key] = Talk(at, if (grounds.isEmpty() && marks.isNotEmpty()) old!!.text else text, marks)
        if (talks.size > MAX) talks.entries.sortedBy { it.value.at }.take(talks.size - MAX).forEach { talks.remove(it.key) }
        write()
    }

    private fun told(key: String, grounds: List<String>): Boolean = talks[key]?.marks?.containsAll(grounds.map(::mark)) == true

    private fun read(): MutableMap<String, Talk> {
        val o = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return mutableMapOf()
        return o.keys().asSequence().mapNotNull { id ->
            o.optJSONObject(id)?.let { t -> id to Talk(t.optLong("at"), t.optString("text"), t.optJSONArray("grounds").strings()) }
        }.toMap(mutableMapOf())
    }

    private fun write() {
        val o = JSONObject()
        for ((id, t) in talks) o.put(id, JSONObject().put("at", t.at).put("text", t.text).put("grounds", JSONArray(t.marks)))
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

        private fun mark(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

        private fun JSONArray?.strings(): Set<String> = if (this == null) emptySet() else (0 until length()).mapTo(LinkedHashSet()) { optString(it) }
    }
}
