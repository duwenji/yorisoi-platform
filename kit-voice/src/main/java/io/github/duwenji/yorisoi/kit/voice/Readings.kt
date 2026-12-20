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

    companion object {
        val NONE = Readings(emptyMap())

        /** Words of one kanji and how they are read when they stand alone (P-7). */
        val ALONE: Map<Char, Entry> = mapOf('仏' to Entry("ほとけ", "word"))

        private fun isKanji(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
    }
}
