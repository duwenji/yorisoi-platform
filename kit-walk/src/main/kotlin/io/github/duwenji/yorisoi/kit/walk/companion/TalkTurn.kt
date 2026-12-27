package io.github.duwenji.yorisoi.kit.walk.companion

import kotlinx.coroutines.sync.Mutex

/**
 * One line at a time: whoever has the turn talks, and what comes up meanwhile waits for a later tick.
 * [onBusy] is told of what was dropped for that.
 */
internal class TalkTurn(val onBusy: () -> Unit = {}) {
    val turn = Mutex()

    /** Runs [block] with the turn; drops it when someone else has it (the decision comes up again if it still holds). */
    inline fun take(block: () -> Unit) {
        if (!turn.tryLock()) {
            onBusy()
            return
        }
        try {
            block()
        } finally {
            turn.unlock()
        }
    }

    /**
     * Shows the first of [fires] that comes to something, [nothing] told of each before it. The turn is taken
     * before anything is chosen: a studio or a note counts as heard once chosen (kit-local-materials), so
     * choosing one that can't be said would lose it. False when nothing was shown, or someone else is talking.
     */
    suspend fun <F, S> firstShown(fires: () -> Iterable<F>, present: suspend (F) -> List<S>, nothing: (F) -> Unit, show: (F, List<S>) -> Unit): Boolean {
        // Not told to [onBusy]: it is asked on every tick, and nothing was decided yet.
        if (turn.isLocked) return false
        take {
            for (fire in fires()) {
                val shown = present(fire)
                if (shown.isEmpty()) {
                    nothing(fire)
                    continue
                }
                show(fire, shown)
                return true
            }
        }
        return false
    }
}
