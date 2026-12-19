package io.github.duwenji.yorisoi.core.text

import kotlin.math.roundToInt

/**
 * The languages an app speaks and shows (REQ-LANGUAGES D-1): the screens, the voice, the AI's narration and the
 * fixed lines all follow the one chosen ("the app's language").
 *
 * @param tag the BCP 47 value, as written in packages and settings
 * @param charsPerSecond about how many characters the voice reads in a second (D-6), to turn the
 *   seconds a line may take into a length in this language
 */
enum class AppLanguage(val tag: String, val charsPerSecond: Int) {
    JA("ja", 5),
    EN("en", 14),
    ZH_HANS("zh-Hans", 4),
    KO("ko", 6),
    ;

    /** The language's own name, as the setting lists it (「English」「简体中文」). */
    val selfName: String get() = when (this) {
        JA -> "日本語"
        EN -> "English"
        ZH_HANS -> "简体中文"
        KO -> "한국어"
    }

    /** About as many characters as a line of [seconds] takes to read out (D-6). */
    fun chars(seconds: Int): Int = seconds * charsPerSecond

    /**
     * A length given in Japanese characters (as the prompts and the fixed limits are written), as a length in this
     * language that takes about as long to read out (D-6).
     */
    fun fromJapanese(japaneseChars: Int): Int = (japaneseChars.toDouble() * charsPerSecond / JA.charsPerSecond).roundToInt()

    /**
     * What to add at the end of the AI's fixed instructions so it answers in this language (D-5, F-9・F-12, R-1),
     * or null for Japanese, which the instructions are written in. Written in Japanese, as the instructions are.
     */
    val instruction: String? get() = when (this) {
        JA -> null
        EN -> instructionFor("英語", "ローマ字で書き（例: Sensō-ji）") + READING
        ZH_HANS -> instructionFor("中国語（簡体字）", "漢字で書き（例: 浅草寺）")
        KO -> instructionFor("韓国語", "日本語の読みをハングルで書き（例: 센소지）") + READING
    }

    /**
     * The names' readings to add to the request (REQ-LANGUAGES D-15), or null when this language writes Japanese names
     * in kanji or keeps them as they are (Japanese, Chinese), or none of [readings] (name to kana) is in [asked].
     * Longer names first; a name of one character isn't given (PLACE-READINGS P-4). At most [MAX_READINGS].
     */
    fun readingsNote(asked: String, readings: Map<String, String>): String? {
        if (this != EN && this != KO) return null
        val found = readings.filterKeys { it.length >= 2 && it in asked }.entries.sortedByDescending { it.key.length }.take(MAX_READINGS)
        if (found.isEmpty()) return null
        return "（名前の読み: ${found.joinToString("、") { "${it.key}=${it.value}" }}）"
    }

    /**
     * A short word to add at the end of the request too, or null for Japanese (D-5): with the request, the map's
     * data and the materials all in Japanese, the AI wrote a spot's narration in Japanese about half the time when
     * only [instruction] asked otherwise (seen on 2026-12-01 in Chinese). It speaks of the marks (「1：」「続き：」)
     * only when [asked] (the instructions and the request) asks for them: said of a request for one line, the AI put them on that line, and they
     * were read out (seen on 2026-12-02 in Chinese). It names no one form: naming 「1：」 made the AI write a
     * bundle asked for in 「1-1：」 as 「1：」 and 「続き：」 (seen on 2026-12-03 in Chinese).
     */
    fun reminder(asked: String): String? {
        val language = when (this) {
            JA -> return null
            EN -> "英語"
            ZH_HANS -> "中国語（簡体字）"
            KO -> "韓国語"
        }
        val marks = if (MARKS.containsMatchIn(asked)) "印は指示にある形のまま日本語で書く" else "印や番号は付けない"
        return "（答えは${language}だけで話す。$marks）"
    }

    companion object {
        /** The most names [readingsNote] gives. */
        const val MAX_READINGS = 30

        /**
         * What English and Korean answers are told of a name's reading (REQ-LANGUAGES D-15): the AI read 隅田川テラス
         * as "Suidagawa" and 横網 as "Yokomame" (2026-12-19), guessing the reading from the kanji.
         */
        private const val READING = "日本の名前は、依頼に「名前の読み」があればその読みで書く。読みが渡されていない名前の読みに自信がないときは、" +
            "読みを推し量らず、名前を言わずに種類や意味で言う（例: the riverside terrace）。"

        /** Instructions that ask for the marks: 「1：」「1-1：」「続き：」 written in them. */
        private val MARKS = Regex("「[0-9０-９]+(-[0-9０-９]+)?：」|「続き：」")

        /** The language used when none of the device's languages is one of these (D-3). */
        val FALLBACK: AppLanguage = EN

        /** The language a BCP 47 tag (or a Java locale's `ja_JP` form) is in, or null when it is none of these. Any Chinese is [ZH_HANS] (F-1). */
        fun of(tag: String?): AppLanguage? {
            val language = tag?.trim()?.substringBefore('-')?.substringBefore('_')?.lowercase() ?: return null
            return when (language) {
                "ja" -> JA
                "en" -> EN
                "zh" -> ZH_HANS
                "ko" -> KO
                else -> null
            }
        }

        /** The first of the device's languages, in the user's order, that is one of these; else [FALLBACK] (F-1). */
        fun resolve(deviceTags: List<String>): AppLanguage = deviceTags.firstNotNullOfOrNull { of(it) } ?: FALLBACK

        private fun instructionFor(language: String, names: String) =
            "答えはすべて${language}で話す。指示・資料・地図の情報が日本語でも、話す言葉は${language}だけにする。" +
                "スポット・寺社・催しなどの固有名詞は元の日本語の名前を残して${names}、初めて出すときは短く意味を添える。" +
                "長さは、指示にある字数を日本語で読み上げたときと同じくらいの時間で読み終える長さにする。" +
                "「1：」「続き：」のような印は、指示どおりの形のまま使う。"
    }
}
