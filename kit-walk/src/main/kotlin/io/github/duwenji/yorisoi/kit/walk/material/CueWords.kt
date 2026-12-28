package io.github.duwenji.yorisoi.kit.walk.material

import io.github.duwenji.yorisoi.kit.channel.material.Shown
import io.github.duwenji.yorisoi.kit.local.LocalReading

/** People's own words among what a cue came to: a studio or a note, said apart from the rest (API-MATERIALS P-8). */
object CueWords {
    /**
     * Hands out what a cue came to in the order it is said: the [rest] (the AI's narration, cards), then people's
     * [words] (API-MATERIALS「組み込みの素材提供者」), so a studio's audio, which waits for the speech to end,
     * follows its own words.
     */
    fun inOrder(shown: List<Shown>, rest: (List<Shown>) -> Unit, words: (LocalReading) -> Unit) {
        val others = shown.map { it.copy(items = it.items.filter { m -> m.content !is LocalReading }) }.filter { it.items.isNotEmpty() }
        if (others.isNotEmpty()) rest(others)
        shown.flatMap { it.items }.mapNotNull { it.content as? LocalReading }.forEach(words)
    }
}
