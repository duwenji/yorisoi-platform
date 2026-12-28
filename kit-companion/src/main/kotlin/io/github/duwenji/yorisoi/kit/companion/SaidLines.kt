package io.github.duwenji.yorisoi.kit.companion

/**
 * What has been said on this walk or ride, so that small talk doesn't say it again (platform REQ-NEARBY-TALK F-16).
 * The AI is given its recent lines not to repeat, and sometimes copies one of them, with a comma more or less; that is
 * looked for here without the AI. Only nearly the same wording counts: a sentence on another place, or with another
 * number, is another one.
 */
class SaidLines {
    private val said = ArrayDeque<Sentence>()

    /** [line] was said. */
    fun add(line: String) {
        sentences(line).mapNotNull(::sentence).forEach(said::addLast)
        while (said.size > KEPT) said.removeFirst()
    }

    /** [text] without the sentences said already; empty when nothing is left. */
    fun unsaid(text: String): String {
        val all = sentences(text)
        val left = all.filterNot { s -> sentence(s)?.let { now -> said.any { it.isLike(now) } } == true }
        return if (left.size == all.size) text else left.joinToString("").trim()
    }

    private class Sentence(val pairs: Map<String, Int>, val numbers: List<String>) {
        private val size = pairs.values.sum()

        fun isLike(other: Sentence): Boolean {
            if (numbers != other.numbers) return false
            val shared = pairs.entries.sumOf { (p, n) -> minOf(n, other.pairs[p] ?: 0) }
            return 2.0 * shared / (size + other.size) >= LIKE
        }
    }

    /** [text]'s letters in pairs and its numbers, or null when it is too short to tell («いいですね。»). */
    private fun sentence(text: String): Sentence? {
        val letters = text.filter { it.isLetterOrDigit() }.lowercase()
        if (letters.length < SHORTEST) return null
        return Sentence(letters.windowed(2).groupingBy { it }.eachCount(), NUMBER.findAll(text).map { it.value }.toList())
    }

    private fun sentences(text: String): List<String> = SENTENCE.findAll(text).map { it.value }.toList()

    private companion object {
        /** As alike as this (the share of letter pairs in common) is the same sentence. */
        const val LIKE = 0.9

        /** Shorter ones are said again as anyone does. */
        const val SHORTEST = 12

        /** Sentences remembered: a walk of some two hours. */
        const val KEPT = 400

        /** Up to and with its end mark and the space after; the point in «3.5 km» doesn't end one. */
        val SENTENCE = Regex("(?:[^。．！？!?.\\n]|\\.(?!\\s|$))+(?:[。．！？!?.]+|\\n|$)\\s*")
        val NUMBER = Regex("[0-9０-９]+(?:[.．][0-9０-９]+)?")
    }
}
