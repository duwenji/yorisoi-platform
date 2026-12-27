package io.github.duwenji.yorisoi.core.text

/**
 * Whether a reply is in the app's language (REQ-LANGUAGES R-1, F-13): the AI reads Japanese instructions and
 * materials, and sometimes answers in Japanese anyway. Names kept in their own script (浅草寺) are allowed;
 * a reply mostly in another script is not.
 */
object LanguageCheck {
    /** Whether [text] is mostly in another language than [language]. A Japanese reply is never counted off. */
    fun isOff(text: String, language: AppLanguage): Boolean {
        var letters = 0
        var kana = 0
        var han = 0
        var hangul = 0
        for (c in text) {
            if (!Character.isLetter(c)) continue
            letters++
            when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> kana++
                Character.UnicodeScript.HAN -> han++
                Character.UnicodeScript.HANGUL -> hangul++
                else -> Unit
            }
        }
        if (letters < MIN_LETTERS) return false
        return when (language) {
            AppLanguage.JA -> false
            AppLanguage.EN -> (kana + han + hangul) > letters * EN_MAX_OTHER
            AppLanguage.ZH_HANS -> kana + hangul > letters * ZH_MAX_OTHER
            AppLanguage.KO -> hangul < letters * KO_MIN_HANGUL
        }
    }

    /**
     * Whether [text] has a letter in a script none of the app's languages writes in, nor [language] (REQ-LANGUAGES
     * D-16): the AI sometimes slips in a word of another language (「灯りの数 шагает すが」, 2026-12-19). Such a reply is
     * not read out. Hangul counts in Japanese and Chinese; kana and kanji don't count anywhere, since names keep them.
     */
    fun hasStrayScript(text: String, language: AppLanguage): Boolean = text.any { c ->
        Character.isLetter(c) && when (Character.UnicodeScript.of(c.code)) {
            Character.UnicodeScript.HANGUL -> language == AppLanguage.JA || language == AppLanguage.ZH_HANS
            in STRAY -> true
            else -> false
        }
    }

    /**
     * Whether people's own words (a studio, a note) are written in another language than [language], so its voice
     * can't read them (REQ-LANGUAGES D-9). Unlike [isOff], made for the AI's replies, it tells short texts too
     * (「桜がきれい」) and Japanese from others. What it can't tell isn't foreign: Japanese without a kana
     * (「本日定休日」) counts as Chinese's own, and a name in Latin letters as anyone's.
     */
    fun isForeign(text: String, language: AppLanguage): Boolean {
        val scripts = text.filter(Character::isLetter).groupingBy { Character.UnicodeScript.of(it.code) }.eachCount()
        val letters = scripts.values.sum()
        if (letters == 0) return false
        fun count(vararg of: Character.UnicodeScript) = of.sumOf { scripts[it] ?: 0 }
        val kana = count(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA)
        val han = count(Character.UnicodeScript.HAN)
        val hangul = count(Character.UnicodeScript.HANGUL)
        val latinOnly = letters >= MIN_LETTERS && count(Character.UnicodeScript.LATIN) > letters * LATIN_ONLY
        return when (language) {
            AppLanguage.JA -> latinOnly || hangul > letters * EN_MAX_OTHER || (kana == 0 && JapaneseHan.fromSimplified(text) != text)
            AppLanguage.EN -> kana + han + hangul > letters * EN_MAX_OTHER
            AppLanguage.ZH_HANS -> latinOnly || kana + hangul > letters * ZH_MAX_OTHER
            AppLanguage.KO -> latinOnly || kana + han > letters * EN_MAX_OTHER
        }
    }

    /** Scripts no app language writes in. */
    private val STRAY = setOf(
        Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.ARABIC, Character.UnicodeScript.HEBREW,
        Character.UnicodeScript.THAI, Character.UnicodeScript.DEVANAGARI, Character.UnicodeScript.ARMENIAN,
        Character.UnicodeScript.GEORGIAN,
    )

    /** Fewer letters than this are too few to tell (a name alone, 「1：」). */
    private const val MIN_LETTERS = 8
    private const val EN_MAX_OTHER = 0.3
    private const val ZH_MAX_OTHER = 0.1
    private const val KO_MIN_HANGUL = 0.5
    private const val LATIN_ONLY = 0.8
}
