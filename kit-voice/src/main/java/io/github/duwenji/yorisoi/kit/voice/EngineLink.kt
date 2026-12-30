package io.github.duwenji.yorisoi.kit.voice

/**
 * Keeps the reading engine connected for [Speaker] (REQ-LANGUAGES F-35). An engine may never answer that it is
 * ready, and the talk, which waits for the voice, would stay silent for the whole walk. So one that doesn't answer
 * in [ANSWER_MS] is let go and connected again; after [TRIES] in a row the voice is given up ([onDown]) and the talk
 * goes on as text, and the engine is tried again now and then as there is something to say ([wanted]).
 *
 * On the main thread only.
 *
 * @param connect lets go of the engine before and connects a new one, whose answer comes to [answered]
 * @param later runs something after so many milliseconds
 * @param onDown given up; true when the last one said it can't be used (no engine on the device), false when it said nothing
 */
internal class EngineLink(
    private val connect: (id: Int) -> Unit,
    private val later: (ms: Long, action: () -> Unit) -> Unit,
    private val now: () -> Long,
    private val onUp: () -> Unit,
    private val onDown: (noEngine: Boolean) -> Unit,
) {
    var isUp = false
        private set
    private var id = 0
    private var tries = 0
    private var trying = false
    private var isDown = false
    private var failedAt = 0L

    /** Connects, or connects again after the engine was lost; [TRIES] tries from here. */
    fun start() {
        tries = 0
        isUp = false
        isDown = false
        next()
    }

    /** The engine [id] says whether it can be used. A late yes counts until the next one is tried. */
    fun answered(id: Int, ok: Boolean) {
        if (id != this.id || isUp) return
        if (!ok) {
            if (trying) failed(noEngine = true)
            return
        }
        isUp = true
        isDown = false
        trying = false
        onUp()
    }

    /** There is something to say: while given up, tries again when the last try is [AGAIN_MS] ago, or at once when [soon]. */
    fun wanted(soon: Boolean = false) {
        if (isDown && !trying && (soon || now() - failedAt >= AGAIN_MS)) next()
    }

    private fun next() {
        trying = true
        tries++
        val mine = ++id
        connect(mine)
        later(ANSWER_MS) { if (mine == id && trying) failed(noEngine = false) }
    }

    private fun failed(noEngine: Boolean) {
        trying = false
        failedAt = now()
        if (isDown) return
        if (tries >= TRIES) {
            isDown = true
            onDown(noEngine)
            return
        }
        val mine = id
        later(PAUSE_MS) { if (mine == id && !isUp) next() }
    }

    companion object {
        /** An engine answers in a few seconds, even right after the device starts. */
        const val ANSWER_MS = 15_000L
        const val PAUSE_MS = 1_000L
        const val TRIES = 3
        const val AGAIN_MS = 60_000L
    }
}
