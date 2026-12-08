package io.github.duwenji.yorisoi.core.agent

import io.github.duwenji.yorisoi.core.web.SourceKind

/**
 * A thread's step as `companion/events/chat.md`'s `thread` takes it (yorisoi-platform AGENT A-30・A-43), and the
 * facts as the prompts take them. Here, not in the apps, so every app and the console's validator give the speaker the
 * same input (A-51・A-54).
 */
object ThreadVars {
    /** The step [stepIndex] of [thread]: its topic, where it stands in the thread, the bridge after the first, the facts. */
    fun step(thread: TalkThread, stepIndex: Int): Map<String, Any?> {
        val step = thread.steps[stepIndex]
        val first = stepIndex == 0
        return mapOf(
            "topic" to step.topic,
            "step" to stepIndex + 1,
            "steps" to thread.steps.size,
            "first" to first,
            "bridge" to step.bridge.takeIf { !first && it.isNotBlank() },
            "facts" to facts(step.results),
        )
    }

    /** The results told as facts: the result's own text, its source, whether it is told as fact (A-30), its date. */
    fun facts(results: List<Result>): List<Map<String, Any?>> = results.filter { it.role == ResultRole.FACT }.map { r ->
        mapOf(
            "text" to r.text.replace('<', '＜').replace('>', '＞'),
            "source" to sourceOf(r),
            "official" to official(r),
            "date" to r.origin?.date,
        )
    }

    private fun sourceOf(r: Result): String = r.origin?.name ?: when (r.tool) {
        "season_obs" -> "気象庁"
        "calendar" -> "暦"
        "weather" -> "天気予報"
        "local_events" -> "自治体の催しの一覧"
        else -> "調べた情報"
    }

    /** The nation's, a prefecture's or a municipality's is told as fact; the app's own facts too. Others aren't said outright. */
    private fun official(r: Result): Boolean? {
        val kind = r.origin?.kind ?: return true
        return SourceKind.of(kind)?.official?.takeIf { it }
    }
}
