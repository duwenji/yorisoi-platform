package io.github.duwenji.yorisoi.kit.voice

import java.io.File

/**
 * The one queue of what the app says out loud: lines read by the engine and recorded clips, each after the other,
 * so that nothing is said over a clip and a clip follows the line it was put in after (REQ-STUDIO D-10).
 *
 * Lines go to the engine as they come, which reads them without a gap; what comes after a clip waits here until
 * the clip has ended. Thread-safe: the engine and the player report from their own threads.
 *
 * @param say hands a line to the engine; false when it was refused
 * @param play starts a clip; its end is told by [ended]
 * @param onReading the line the engine is to read now, or next, has changed: for watching that it ends
 * @param onBusy called when the first of a run is about to start
 * @param onFree called when the last of a run has ended
 */
internal class AirQueue(
    private val say: (id: String, text: String) -> Boolean,
    private val play: (id: String, file: File) -> Unit,
    private val onBusy: () -> Unit,
    private val onFree: () -> Unit,
    private val onReading: (id: String, text: String) -> Unit = { _, _ -> },
) {
    private sealed interface Item {
        class Line(val text: String) : Item
        class Clip(val file: File) : Item
    }

    private val waiting = ArrayDeque<Item>()
    /** Lines handed to the engine and not finished yet, by id; a late callback for a stopped one finds nothing. */
    private val lines = linkedMapOf<String, String>()
    private var reading: String? = null
    private var clip: Pair<String, File>? = null
    private var nextId = 0
    private var started = false
    private var busy = false

    /** Whether something is on air or waiting, also before [start]. */
    val isBusy: Boolean @Synchronized get() = busy || waiting.isNotEmpty()

    /** The engine is ready: what was put in before it starts now. */
    @Synchronized
    fun start() {
        started = true
        pump()
    }

    @Synchronized
    fun line(text: String) {
        waiting += Item.Line(text)
        pump()
    }

    /** Puts in [file], unless it is already playing or waiting. */
    @Synchronized
    fun clip(file: File) {
        if (clip?.second == file || waiting.any { it is Item.Clip && it.file == file }) return
        waiting += Item.Clip(file)
        pump()
    }

    /** The line or clip [id] has ended, or failed. */
    @Synchronized
    fun ended(id: String?) {
        if (clip?.first == id) clip = null else if (lines.remove(id) == null) return
        pump()
    }

    /** Whether the clip [id] is still the one to play, not stopped meanwhile. */
    @Synchronized
    fun isCurrentClip(id: String): Boolean = clip?.first == id

    /** Whether the engine still has [id] to read first. */
    @Synchronized
    fun isReading(id: String): Boolean = lines.keys.firstOrNull() == id

    /** The engine is lost: what it had is dropped, and what waits stays until the next [start]. */
    @Synchronized
    fun engineLost() {
        started = false
        lines.clear()
        reading = null
        if (busy && clip == null && waiting.isEmpty()) {
            busy = false
            onFree()
        }
    }

    /** Drops everything; the caller silences the engine and the player. */
    @Synchronized
    fun clear() {
        waiting.clear()
        lines.clear()
        clip = null
        if (busy) {
            busy = false
            onFree()
        }
    }

    private fun pump() {
        if (!started) return
        if (!busy && waiting.isNotEmpty()) {
            busy = true
            onBusy()
        }
        while (clip == null) {
            when (val next = waiting.firstOrNull() ?: break) {
                is Item.Line -> {
                    waiting.removeFirst()
                    val id = (++nextId).toString()
                    lines[id] = next.text
                    if (!say(id, next.text)) lines -= id
                }
                is Item.Clip -> {
                    if (lines.isNotEmpty()) break
                    waiting.removeFirst()
                    val id = (++nextId).toString()
                    clip = id to next.file
                    play(id, next.file)
                }
            }
        }
        val first = lines.entries.firstOrNull()
        if (first?.key != reading) {
            reading = first?.key
            first?.let { onReading(it.key, it.value) }
        }
        if (busy && clip == null && lines.isEmpty() && waiting.isEmpty()) {
            busy = false
            onFree()
        }
    }
}
