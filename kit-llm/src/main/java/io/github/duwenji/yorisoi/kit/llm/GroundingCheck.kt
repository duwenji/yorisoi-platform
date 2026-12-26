package io.github.duwenji.yorisoi.kit.llm

/**
 * The machine's look at a narration before it is said (platform TALK-QUALITY C-7): a sentence that names a
 * year (西暦 or 元号), a month (4月, 十二月, 4월) or a sect (〜宗) that the request didn't give is taken out, without
 * waiting for the reviewer. The made-up facts seen most (a temple's sect and founding year, a festival's month) are
 * stopped surely and at once this way, and the narration stays when the reviewer can't be reached in time.
 *
 * Only these are checked: each is a fact however it is worded, and is in the request or not.
 */
object GroundingCheck {
    /** A sentence: up to and with its end mark, or a line. */
    private val SENTENCE = Regex("[^。！？!?\n]+[。！？!?]?")

    /** A line's mark (「1-1：」「1：」「続き：」), which is not part of its first sentence. */
    private val LINE_MARK = Regex("^[ 　]*(?:[0-9０-９]{1,2}[ 　]*[-－ー―‐][ 　]*[0-9０-９]{1,2}|[0-9０-９]{1,2}|[続续續]き|(?i:continuation|continued|继续|繼續|续|續|계속|이어서))[ 　]*[：:・][ 　]*")

    /** 4月, １２月, 十二月, 4월: a month, not 「11月」's 「1月」 nor 「3か月」. */
    private val MONTH = Regex("(?<![0-9０-９一二三四五六七八九十])([0-9０-９]{1,2}|[一二三四五六七八九十]{1,3})[ 　]*[月월]")

    /** 1610年, １６１０年, 1600年代. */
    private val WESTERN_YEAR = Regex("([0-9０-９]{3,4})[ 　]*年")

    /** 元和二年, 天保5年, 慶長年間: an era name and what follows it. */
    private val ERA_YEAR = Regex("(${ERAS.joinToString("|")})(?:[ 　]*(?:[0-9０-９]{1,2}|[一二三四五六七八九十]{1,3}|元)[ 　]*年|年間)")

    /** 曹洞宗, 浄土真宗, 日蓮宗: a sect named as a word of two to four characters before 宗. */
    private val SECT = Regex("([\\p{IsHan}]{1,4})宗(?![教務派])")

    /** Words before 宗 that aren't sects: 改宗, 宗教 and the like are left. */
    private val NOT_SECTS = setOf("改", "開", "祖", "正", "大", "諸", "各", "同", "他", "其", "一")

    /**
     * The sentences of [text] that name a year, a month or a sect [given] doesn't, in the order they come. This month
     * ([thisMonth], 1〜12) and the months next to it count as given: the season the narration is in.
     */
    fun ungrounded(text: String, given: String, thisMonth: Int = currentMonth()): List<String> {
        val known = normalize(given)
        val knownMonths = MONTH.findAll(given).mapNotNull { month(it.groupValues[1]) }.toSet() +
            setOf((thisMonth + 10) % 12 + 1, thisMonth, thisMonth % 12 + 1)
        val unmarked = text.lines().joinToString("\n") { LINE_MARK.replace(it, "") }
        return SENTENCE.findAll(unmarked).map { it.value.trim() }.filter { it.isNotEmpty() }.filter { sentence ->
            val years = WESTERN_YEAR.findAll(sentence).map { normalize(it.groupValues[1]) }.toList()
            val months = MONTH.findAll(sentence).mapNotNull { month(it.groupValues[1]) }.toList()
            val eras = ERA_YEAR.findAll(sentence).map { it.groupValues[1] }.toList()
            val sects = SECT.findAll(sentence).map { it.groupValues[1] }.filter { it !in NOT_SECTS && it.last().toString() !in NOT_SECTS }
                .map { "${it}宗" }.toList()
            years.any { it !in known } || eras.any { it !in known } || months.any { it !in knownMonths } || sects.any { s -> SECT_CORES.none { s.endsWith(it) && it in known } && s !in known }
        }.toList()
    }

    /** [text] without the [ungrounded] sentences; the lines and their marks (「続き：」「1-1：」) stay. */
    fun withoutUngrounded(text: String, given: String, thisMonth: Int = currentMonth()): Pair<String, List<String>> {
        val drop = ungrounded(text, given, thisMonth)
        return remove(text, drop) to drop
    }

    /**
     * [text] without each of [sentences] where it is found, with the spaces it leaves tidied. A sentence given with its
     * line's mark (the reviewer quoting «続き：地名の後楽園は…») is taken out without the mark, so the rest of the line
     * stays a line of its own and isn't read as part of the narration (seen on 2026-12-24).
     */
    fun remove(text: String, sentences: List<String>): String {
        var out = text
        for (s in sentences) {
            val t = s.trim().let { it.substring(LINE_MARK.find(it)?.value?.length ?: 0) }.trim()
            if (t.isEmpty()) continue
            out = without(out, t)
        }
        return out.lines().joinToString("\n") { tidy(it.replace(Regex("[ 　]{2,}"), " ").trimEnd()) }
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /**
     * [text] without [part] wherever it is found. When [part] opens a sentence and stops in the middle of it, what is left
     * is no sentence in a language written with Latin letters, so the sentence goes with it to its end: «…sways in the
     * breeze. and has drawn millions each year.» and «…this sacred site. , and has drawn…» were read out on 2026-12-26.
     * In Japanese, Chinese and Korean the clause left can stand by itself, and stays.
     */
    private fun without(text: String, part: String): String {
        val out = StringBuilder(text)
        var from = out.indexOf(part)
        while (from >= 0) {
            var to = from + part.length
            val before = out.substring(0, from).trimEnd(' ', '　').lastOrNull()
            val opens = before == null || before in "\n。．.！？!?：:"
            if (opens && part.last() !in "。．.！？!?") {
                val next = (to until out.length).firstOrNull { out[it] !in " ,;:" }
                if (next != null && out[next] in "。．.！？!?") {
                    to = next + 1
                } else if (next != null && LATIN.matches(out[next].toString())) {
                    val line = out.indexOf("\n", next).let { if (it < 0) out.length else it }
                    to = SENTENCE_END.find(out.substring(0, line), next)?.let { it.range.last + 1 } ?: line
                }
            }
            out.delete(from, to)
            from = out.indexOf(part, from)
        }
        return out.toString()
    }

    /**
     * A line after part of it was taken out: without the commas left at its start or doubled («不知不觉也走了八百米了»
     * taken out of «…了，今天…» left «，今天…»; seen on 2026-12-02 in Chinese) or after a full stop («。，心情…»,
     * 2026-12-03), without a clause left hanging on a comma or a colon at its end, with a full stop for a semicolon left
     * at its end (the clause before 「；」 is whole: «多是武家屋敷；» was read out on 2026-12-24 in Chinese), and empty
     * when only marks are left.
     * A line's mark (「2-1：」) stays in front.
     */
    private fun tidy(line: String): String {
        val mark = LINE_MARK.find(line)?.value.orEmpty()
        var body = line.substring(mark.length)
            .replace(DOUBLED_COMMA, "$1")
            .replace(COMMA_BEFORE_END, "$1")
            .replace(COMMA_AFTER_END, "$1")
            .replace(COMMA_AFTER_ASCII_END, "$1 ")
            .trimStart { it in LEADING_PUNCTUATION }
            .trimEnd()
        when (body.lastOrNull()) {
            '；' -> body = body.dropLast(1) + "。"
            ';' -> body = body.dropLast(1) + "."
        }
        // A clause left hanging on a comma («気温も12度くらいと冷えすぎず、» once its end was taken out): drop it.
        if (body.lastOrNull()?.let { it in "，、,：:" } == true) {
            body = body.substring(0, (SENTENCE_END.findAll(body).lastOrNull()?.range?.last ?: -1) + 1)
        }
        return if (body.any { it.isLetterOrDigit() }) mark + body else mark.trimEnd()
    }

    private fun currentMonth(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1

    /** A month's number (「４」「十二」 → 4, 12), or null when it is no month. */
    private fun month(text: String): Int? {
        val n = normalize(text).toIntOrNull() ?: kanjiNumber(text)
        return n?.takeIf { it in 1..12 }
    }

    /** 一〜十二 written in kanji. */
    private fun kanjiNumber(text: String): Int? {
        val digits = "一二三四五六七八九"
        return when {
            text == "十" -> 10
            text.length == 1 -> digits.indexOf(text[0]).takeIf { it >= 0 }?.plus(1)
            text.length == 2 && text[0] == '十' -> digits.indexOf(text[1]).takeIf { it >= 0 }?.plus(11)
            else -> null
        }
    }

    /** Full-width digits as ASCII, so 「１６１０年」 in the request is 「1610年」 in the reply. */
    private fun normalize(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in '０'..'９') '0' + (c - '０') else c)
    }

    /** A sect the request names in a longer or shorter form (浄土真宗 / 真宗) counts as given. */
    private val SECT_CORES = listOf("真宗", "浄土宗", "禅宗", "律宗")

    /** What a line may be left starting with after part of it was taken out. */
    private const val LEADING_PUNCTUATION = "，、,；;：: 　。．.！？!?"
    private val DOUBLED_COMMA = Regex("([，、,])[，、, 　]*[，、,]")
    private val COMMA_BEFORE_END = Regex("[ ]*[，、,；;：:][ 　]*([。．！？!?]|\\.(?=[ 　]|$))")
    private val COMMA_AFTER_END = Regex("([。．！？])[ 　]*[，、,]+[ 　]*")
    private val COMMA_AFTER_ASCII_END = Regex("([.!?])[ ]*[，、,]+[ ]*(?![0-9])")

    private val LATIN = Regex("\\p{IsLatin}")

    /** A full stop; the one in «3.5 km» is not. */
    private val SENTENCE_END = Regex("[。．！？!?]|\\.(?=[ 　]|$)")
}

/** Era names a narration may give a year in (Edo and after, where most spots' years fall, and a few earlier). */
private val ERAS = listOf(
    "令和", "平成", "昭和", "大正", "明治", "慶応", "元治", "文久", "万延", "安政", "嘉永", "弘化", "天保", "文政", "文化",
    "享和", "寛政", "天明", "安永", "明和", "宝暦", "寛延", "延享", "寛保", "元文", "享保", "正徳", "宝永", "元禄", "貞享",
    "天和", "延宝", "寛文", "万治", "明暦", "承応", "慶安", "正保", "寛永", "元和", "慶長", "文禄", "天正", "元亀", "永禄",
    "弘治", "天文", "享禄", "大永", "永正", "文亀", "明応", "延徳", "長享", "文明", "応仁", "応永", "永享", "嘉吉", "宝徳",
)
