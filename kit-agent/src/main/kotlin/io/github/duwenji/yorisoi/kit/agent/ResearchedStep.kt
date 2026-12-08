package io.github.duwenji.yorisoi.kit.agent

import io.github.duwenji.yorisoi.core.agent.Origin
import io.github.duwenji.yorisoi.core.agent.Step
import io.github.duwenji.yorisoi.core.agent.TalkThread
import io.github.duwenji.yorisoi.core.agent.ThreadVars

/** One step of a thread to tell in a chat (platform AGENT A-39), with where it stands in its thread. */
data class ResearchedStep(val threadIndex: Int, val stepIndex: Int, val thread: TalkThread) {
    val step: Step get() = thread.steps[stepIndex]
    val first: Boolean get() = stepIndex == 0

    /** `companion/events/chat.md`'s `thread` (A-43). */
    fun vars(): Map<String, Any?> = ThreadVars.step(thread, stepIndex)

    /** The pages and observations the step's facts came from, for the line's sources on the screen (A-31). */
    val origins: List<Origin> get() = step.results.mapNotNull { it.origin }.distinct()
}
