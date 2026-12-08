package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.TalkEventKind

/**
 * A channel's events as the user changed them, read back so that an event added after the change
 * was saved keeps the channel's own value, instead of being off (platform REQ-KOYOMI F-44).
 */
object EventOverrides {
    /** The events a change knew before the known ones were saved with it: the first six. */
    val BEFORE_KNOWN: Set<TalkEventKind> = setOf(
        TalkEventKind.SPOT, TalkEventKind.REVISIT, TalkEventKind.MILESTONE,
        TalkEventKind.REST, TalkEventKind.START, TalkEventKind.FINISH,
    )

    /** [saved] for the events in [known], and the channel's own value ([channel]) for the rest. */
    fun resolve(saved: Set<TalkEventKind>, known: Set<TalkEventKind>, channel: Set<TalkEventKind>): Set<TalkEventKind> =
        (saved intersect known) + (channel - known)
}
