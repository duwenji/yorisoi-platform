package io.github.duwenji.yorisoi.kit.voice

/**
 * Names and what the voice reads them as, put in just before the engine speaks (PLACE-READINGS
 * P-1〜P-4), as the engine's own dictionary misreads local names (大谷田 is おおやた). Only what is
 * spoken changes; the shown text and the history keep the names as they are written.
 *
 * The longest name at a place is put in first, and nothing inside it is matched again: with 大谷田
 * only, 大谷田新町歩道橋 is read おおやた新町歩道橋. A name right after a kanji is left as it is (谷中 in
 * 大谷中学校); what comes after it doesn't matter (大谷田公園).
 *
 * A few words of one kanji are misread when they stand alone, with no kanji before or after them:
 * the engine reads 仏 as フランス, as in 仏大統領. Those in [ALONE] are read as given there (P-7);
 * inside a word (仏滅・大仏) the engine reads them right, and they are left as they are.
 *
 * A few are misread right after kana: the engine reads 分 as ふん, as in 5分, also in 歩いた分 and
 * その分. Those in [AFTER_KANA] are read as given there when kana comes before them and neither a
 * kanji nor the kana of a verb (分かる・分ける・分かれ) comes after (P-8); after a digit or a kanji
 * (5分・自分・半分) they are left as they are.
 *
 * A few have two readings, and the engine always takes one: 角 is つの to it, also in 次の角を曲がる.
 * Those in [IN_PHRASE] are read as given there only where the words around them tell which it is
 * (P-9); elsewhere (鹿の角が落ちる) they are left as they are.
 */
class Readings(entries: Map<String, Entry>) {
    /** A name's reading, and where it came from ([from]: for the developer mode's record, P-12). */
    data class Entry(val reading: String, val from: String)

    /** A name that was read otherwise in one line. */
    data class Replaced(val name: String, val reading: String, val from: String)

    /** The text to give the engine, and what was put in. */
    data class Applied(val text: String, val replaced: List<Replaced>)

    /** The names by their first character, longest first. */
    private val byFirst: Map<Char, List<Pair<String, Entry>>> = entries
        .filter { (name, e) -> name.length >= 2 && e.reading.isNotBlank() }
        .toList()
        .sortedByDescending { it.first.length }
        .groupBy { it.first[0] }

    val isEmpty: Boolean get() = byFirst.isEmpty()

    fun apply(text: String): Applied {
        val out = StringBuilder(text.length)
        val replaced = mutableListOf<Replaced>()
        var i = 0
        while (i < text.length) {
            val hit = byFirst[text[i]]
                ?.takeIf { i == 0 || !isKanji(text[i - 1]) }
                ?.firstOrNull { (name, _) -> text.startsWith(name, i) }
                ?: ALONE[text[i]]
                    ?.takeIf { (i == 0 || !isKanji(text[i - 1])) && (i + 1 == text.length || !isKanji(text[i + 1])) }
                    ?.let { text[i].toString() to it }
                ?: AFTER_KANA[text[i]]
                    ?.takeIf { i > 0 && isKana(text[i - 1]) && (i + 1 == text.length || (!isKanji(text[i + 1]) && text[i + 1] !in VERB_KANA)) }
                    ?.let { text[i].toString() to it }
                ?: IN_PHRASE[text[i]]
                    ?.takeIf { it.fits(text, i) }
                    ?.let { text[i].toString() to it.entry }
            if (hit == null) {
                out.append(text[i])
                i++
            } else {
                val (name, e) = hit
                out.append(e.reading)
                replaced += Replaced(name, e.reading, e.from)
                i += name.length
            }
        }
        return Applied(out.toString(), replaced)
    }

    /** A word of one kanji read as [entry] when what is before it matches [before] or what is after it matches [after]. */
    class Phrase(val entry: Entry, private val before: Regex, private val after: Regex) {
        internal fun fits(text: String, at: Int): Boolean {
            if (at > 0 && isKanji(text[at - 1])) return false
            if (at + 1 < text.length && isKanji(text[at + 1])) return false
            return before.containsMatchIn(text.substring(maxOf(0, at - LOOK_BACK), at)) ||
                after.matchesAt(text, at + 1)
        }

        private companion object {
            const val LOOK_BACK = 8
        }
    }

    companion object {
        val NONE = Readings(emptyMap())

        /** Words of one kanji and how they are read when they stand alone (P-7). */
        val ALONE: Map<Char, Entry> = mapOf('仏' to Entry("ほとけ", "word"))

        /** Words of one kanji and how they are read right after kana (P-8). */
        val AFTER_KANA: Map<Char, Entry> = mapOf('分' to Entry("ぶん", "word"))

        /** Words of one kanji with two readings, and the words around them that tell the one given here (P-9). */
        val IN_PHRASE: Map<Char, Phrase> = mapOf(
            '角' to Phrase(
                Entry("かど", "word"),
                before = Regex("(?:次|つぎ|先|隣|となり|手前|最初|目|道|通り|路地|交差点|町|街|建物|ビル|塀|公園|敷地)の$"),
                after = Regex("を(?:(?:右|左)(?:に|へ|折)|曲が|曲っ|まが|折れ|過ぎ)|の(?:店|家|建物|ビル|交番)"),
            ),
        )

        /** The kana right after the kanji of a verb (分かる・分ける・分かつ・分れる), where [AFTER_KANA] is left as it is. */
        private const val VERB_KANA = "かけちられりる"

        private fun isKana(c: Char) = c in '\u3041'..'\u30FF'

        private fun isKanji(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
    }
}
