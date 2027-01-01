package io.github.duwenji.yorisoi.kit.companion

/**
 * The AI's replies that hold lines to say later (platform REQ-NEARBY-TALK D-22・F-36・D-23・F-38, TALK-QUALITY
 * S-2・S-4): a bundle of chats, each topic in parts on lines after 「1-1：」「1-2：」; chats made several at a time,
 * each after its number (「1：」); and a spot's narration followed by lines after 「続き：」. The marks are only where to
 * cut; they aren't read out. Both apps read their replies here.
 *
 * @param usable whether a line may be said (the app's output check, AI-ROLES H-6 ③); a line that may not is dropped
 */
class TalkLines(private val usable: (String) -> Boolean = { true }) {
    /** A spot's narration, and the lines to say after it. */
    data class Guide(val text: String, val more: List<String>)

    /** One topic of a bundle: its parts, said one after another with a short gap (S-3). */
    data class Topic(val parts: List<String>)

    /**
     * The topics in [reply], at most [count] (S-2・S-7). A topic whose first part is missing or can't be said is
     * dropped; a later part that can't be said is skipped. A reply without 「n-m：」 is read as chats (「1：」, one
     * part each), and one without any marks as one topic (the AI didn't keep to the form: REQ-NEARBY-TALK F-40).
     */
    fun bundle(reply: String, count: Int): List<Topic> = numbered(reply, count).map { it.second }.take(count)

    /** The topics in [reply], each with what was [asked] for under its number: a dropped one doesn't give its place to the next. */
    fun <T> bundle(reply: String, asked: List<T>): List<Pair<T, Topic>> =
        numbered(reply, asked.size).mapNotNull { (n, topic) -> asked.getOrNull(n - 1)?.let { it to topic } }

    /** The topics that can be said, with their numbers in [reply]; those of chats without 「n-m：」 in the order they come. */
    private fun numbered(reply: String, count: Int): List<Pair<Int, Topic>> {
        val topics = linkedMapOf<Int, MutableMap<Int, StringBuilder>>()
        var current: StringBuilder? = null
        for (line in markedLines(reply).map { it.trim() }.filter { it.isNotEmpty() }) {
            val mark = PART.find(line)
            if (mark != null) {
                val (t, p) = mark.destructured
                current = StringBuilder(line.substring(mark.range.last + 1).trim())
                topics.getOrPut(digits(t)) { sortedMapOf() }[digits(p)] = current
            } else {
                // 「続き：」 among parts asked for in 「1-1：」: a mark to take off, as in a chat.
                current?.append(if (MORE_MARK.containsMatchIn(line)) MORE.replace(line, "") else line)
            }
        }
        if (topics.isEmpty()) return numberedWithMore(reply) ?: chats(reply, count).mapIndexed { i, chat -> i + 1 to Topic(listOf(chat)) }
        return topics.entries.mapNotNull { (n, parts) ->
            val first = parts[1]?.toString()?.trim().orEmpty()
            if (first.isEmpty() || !usable(first)) return@mapNotNull null
            n to Topic(parts.values.map { it.toString().trim() }.filter { it.isNotEmpty() && usable(it) })
        }
    }

    /**
     * The chats in [reply], at most [count]: each numbered line, with the unnumbered lines after it.
     * A reply with fewer numbers than [count] also starts a chat at each paragraph after one that has words
     * (「1：」 alone, then the chats a paragraph each: seen on 2026-12-01).
     * A reply without numbers is one chat a line when it has as many lines as [count], else one chat (the AI didn't
     * keep to the form: platform REQ-NEARBY-TALK AC-23).
     */
    fun chats(reply: String, count: Int): List<String> {
        val all = markedLines(reply).map { it.trim() }
        val byParagraph = all.count { NUMBER.containsMatchIn(it) } in 1 until count
        val parts = mutableListOf<StringBuilder>()
        var blank = false
        for (line in all) {
            if (line.isEmpty()) { blank = true; continue }
            val last = parts.lastOrNull()
            when {
                NUMBER.containsMatchIn(line) -> parts += StringBuilder(NUMBER.replace(line, ""))
                // 「続き：」 in a reply asked for without it: a mark to take off, not words (seen on 2026-12-03).
                MORE_MARK.containsMatchIn(line) -> last?.append(MORE.replace(line, ""))
                byParagraph && blank && last != null && last.isNotBlank() -> parts += StringBuilder(line)
                else -> last?.append(line)
            }
            blank = false
        }
        if (parts.isEmpty()) {
            // No numbers, but as many lines as chats asked for: the AI wrote one a line (one at a time is the fallback).
            val lines = reply.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (count > 1 && lines.size == count) return lines.filter(usable)
            return listOfNotNull(reply.trim().takeIf { it.isNotEmpty() })
        }
        return parts.map { it.toString().trim() }.filter { it.isNotEmpty() && usable(it) }.take(count)
    }

    /**
     * A bundle the AI wrote as 「1：」 with 「続き：」 for the parts after the first (asked for in 「1-1：」; seen on
     * 2026-12-03 in Chinese), or null when the reply has no 「続き：」 after a number.
     */
    private fun numberedWithMore(reply: String): List<Pair<Int, Topic>>? {
        val topics = mutableListOf<MutableList<StringBuilder>>()
        var more = false
        for (line in markedLines(reply).map { it.trim() }.filter { it.isNotEmpty() }) {
            val current = topics.lastOrNull()
            when {
                NUMBER.containsMatchIn(line) -> topics += mutableListOf(StringBuilder(NUMBER.replace(line, "")))
                MORE_MARK.containsMatchIn(line) && current != null -> { current += StringBuilder(MORE.replace(line, "")); more = true }
                else -> current?.lastOrNull()?.append(line)
            }
        }
        if (!more) return null
        return topics.withIndex().mapNotNull { (i, parts) ->
            val texts = parts.map { it.toString().trim() }
            if (texts.first().isEmpty() || !usable(texts.first())) return@mapNotNull null
            i + 1 to Topic(texts.filter { it.isNotEmpty() && usable(it) })
        }
    }

    /** [reply] cut at its first 「続き」: the narration before it, and each 「続き」 after, at most [MAX_MORE]. */
    fun guide(reply: String): Guide {
        val lines = markedLines(reply.trim())
        val first = lines.indexOfFirst { isMore(it) }
        if (first < 0) return unmarked(reply)
        val more = mutableListOf<StringBuilder>()
        for (line in lines.drop(first).map { it.trim() }.filter { it.isNotEmpty() }) {
            if (isMore(line)) more += StringBuilder(MORE.replace(line, "")) else more.lastOrNull()?.append(line)
        }
        val text = unnumbered(lines.take(first).joinToString("\n"))
        val parts = more.map { unnumbered(it.toString()) }.filter { it.isNotEmpty() && usable(it) }
        // The opening taken out by the review (TALK-QUALITY C-4) leaves the first more to open the narration: a
        // narration never goes on air empty, with its more kept for later.
        if (text.isBlank() && parts.isNotEmpty()) return Guide(parts.first(), parts.drop(1).take(MAX_MORE))
        return Guide(text, parts.take(MAX_MORE))
    }

    /**
     * A narration whose more came without 「続き：」: its paragraphs from the first after the opening one
     * that starts as a more used to be asked to (「そういえば」), else all of it as the narration.
     */
    private fun unmarked(reply: String): Guide {
        val paragraphs = reply.trim().split(PARAGRAPH).map { it.trim() }.filter { it.isNotEmpty() }
        val at = paragraphs.indexOfFirst { p -> MORE_OPENINGS.any { p.startsWith(it) } }
        if (at <= 0) return Guide(unnumbered(reply), emptyList())
        return Guide(
            unnumbered(paragraphs.take(at).joinToString("\n\n")),
            paragraphs.drop(at).map { unnumbered(it.replace("\n", "")) }.filter { it.isNotEmpty() && usable(it) }.take(MAX_MORE),
        )
    }

    /**
     * [text] without the numbers the AI copied from the chats' form onto a narration's lines (「1：」「1: 」,
     * seen in English on 2026-11-27), and without a line that was only a number: marks, not words to read.
     */
    private fun unnumbered(text: String): String = text.lines()
        .mapNotNull { line -> if (NUMBER.containsMatchIn(line)) NUMBER.replace(line, "").takeIf { it.isNotBlank() } else line }
        .joinToString("\n").replace(BLANKS, "\n\n").trim()

    /**
     * The lines of [reply], a 「続き：」 written on in a line after a sentence opening a line of its own: the AI left out
     * the line break, and the mark was read out («…大切にされています。続き：環境省の…», seen on 2026-12-29).
     */
    private fun markedLines(reply: String): List<String> = MORE_INLINE.replace(reply, "\n").lines()

    /** 「続き」, also as the AI wrote it in Chinese characters (「续き」「續き」, seen on 2026-12-01), with the brackets AIs add. */
    private fun isMore(line: String): Boolean = MORE_START.containsMatchIn(line)

    companion object {
        /** The most lines after a narration (TALK-QUALITY S-4: one to three). */
        const val MAX_MORE = 3

        /**
         * 「1-2：」: a topic's number and its part's (S-2), in half- or full-width, with the marks AIs write (「1・」
         * seen on 2026-11-30). Not a number that goes on (「3.9キロ」「10:30」 opening a line): only a half-width colon or a
         * point is read as part of a number when a digit follows; 「3-1：1分ほど」 is a mark (seen on 2026-12-02).
         */
        private const val SEPARATOR = "(?:[：、・)）]|[:．.](?![0-9０-９]))"
        private val PART = Regex("^[ 　]*([0-9０-９]{1,2})[ 　]*[-－ー―‐−][ 　]*([0-9０-９]{1,2})[ 　]*$SEPARATOR")
        private val NUMBER = Regex("^[ 　]*[0-9０-９]{1,2}[ 　]*$SEPARATOR[ 　]*")
        /**
         * 「続き：」 put into the language of the narration («continuation: It's a great place…» was read out on 2026-12-26).
         * Only with its colon: the words may open a sentence.
         */
        private const val MORE_TRANSLATED = "(?i:continuation|continued|继续|繼續|续|續|계속|이어서)[ 　]*[0-9０-９]?[】\\]）)]?[ 　]*[：:]"
        private val MORE = Regex("^[ 　]*[【\\[（(]?(?:[続续續]き[】\\]）)]?[ 　]*[：:]?|$MORE_TRANSLATED)[ 　]*")
        private val MORE_START = Regex("^[ 　]*[【\\[（(]?(?:[続续續]き|$MORE_TRANSLATED)")

        /** 「続き：」 with its colon: in a chat, where 「続きの…」 may open a line as words. */
        private val MORE_MARK = Regex("^[ 　]*[【\\[（(]?(?:[続续續]き[】\\]）)]?[ 　]*[：:]|$MORE_TRANSLATED)")

        /** Where 「続き：」 with its colon comes on in a line, right after a sentence's end. */
        private val MORE_INLINE =
            Regex("(?<=[。．.！？!?」』）)])[ 　]*(?=[【\\[（(]?(?:[続续續]き[】\\]）)]?[ 　]*[：:]|$MORE_TRANSLATED))")

        private val BLANKS = Regex("\n{3,}")
        private val PARAGRAPH = Regex("\n[ 　]*\n")

        /** How a narration's afterword used to open, in each language the AI may answer in (platform REQ-LANGUAGES F-10). */
        private val MORE_OPENINGS = listOf("そういえば", "By the way", "by the way", "说起来", "對了", "对了", "그러고 보니", "그런데")

        private fun digits(text: String): Int = text.map { if (it in '０'..'９') '0' + (it - '０') else it }.joinToString("").toInt()
    }
}
