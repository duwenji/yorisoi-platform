package io.github.duwenji.yorisoi.kit.agent

import io.github.duwenji.yorisoi.core.agent.TalkThread

/**
 * The turns of the walk's or ride's threads (platform AGENT A-39・A-40): which step is next, one chat at a time. The results' texts
 * told on the walk or ride are kept when the threads are replaced, so a fact told in one thread isn't told again from another
 * (platform REQ-RICH-TALK F-18・F-19).
 */
class StepTurns {
    var threads: List<TalkThread> = emptyList()
        private set
    private val told = HashMap<Int, Int>()
    private val toldTexts = HashSet<String>()
    private var lastToldAt: Long? = null

    /** New threads to tell, from their first steps. */
    fun replace(threads: List<TalkThread>) {
        this.threads = threads
        told.clear()
    }

    /**
     * The next step to tell at [now], or null: the threads in turn, each step after the one before it. A thread whose
     * last step was told more than 30 minutes ago is left (A-40), as its bridge would no longer follow. A result told
     * already on this walk or ride, in this thread or another, is left out of the step, and a step with none left is passed over.
     */
    fun next(now: Long): ResearchedStep? {
        val last = lastToldAt
        threads.forEachIndexed { i, t ->
            var done = told[i] ?: 0
            if (done >= t.steps.size) return@forEachIndexed
            if (done > 0 && last != null && now - last > STEP_GAP_MS) {
                told[i] = t.steps.size
                return@forEachIndexed
            }
            while (done < t.steps.size && t.steps[done].results.all { it.text in toldTexts }) done++
            told[i] = done
            if (done >= t.steps.size) return@forEachIndexed
            val step = t.steps[done]
            val left = step.results.filter { it.text !in toldTexts }
            val thread = if (left.size == step.results.size) t else t.copy(steps = t.steps.toMutableList().also { it[done] = step.copy(results = left) })
            return ResearchedStep(i, done, thread)
        }
        return null
    }

    fun told(step: ResearchedStep, now: Long) {
        told[step.threadIndex] = step.stepIndex + 1
        toldTexts += step.step.results.map { it.text }
        lastToldAt = now
    }

    private companion object {
        const val STEP_GAP_MS = 30 * 60_000L
    }
}
