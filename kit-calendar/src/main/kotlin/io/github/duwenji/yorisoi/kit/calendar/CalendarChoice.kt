package io.github.duwenji.yorisoi.kit.calendar


/**
 * The one calendar fact a chat tells of (platform REQ-KOYOMI F-10〜F-13, D-8): chosen by the app,
 * not the AI; the channel's preferred kinds first, its skipped kinds never, nothing told on this
 * walk or ride again. And the prompt's `calendar` variables for it, with how sure it is (F-17).
 */
object CalendarChoice {
    /** Today's festivals and the like, the kinds ranked first when today (F-11 ①). */
    private val DAYS = setOf(KoyomiKind.SEKKU, KoyomiKind.LUNAR, KoyomiKind.HOLIDAY, KoyomiKind.ZASSETSU, KoyomiKind.REGIONAL)

    private fun rank(f: KoyomiFact): Int = when {
        f.kind in DAYS && f.relation == Relation.Today -> 1
        f.kind == KoyomiKind.SEKKI && f.relation == Relation.Today -> 1
        f.kind in DAYS -> 2
        f.kind == KoyomiKind.SEKKI && f.relation is Relation.DaysAhead -> 2
        f.kind == KoyomiKind.KOU || f.kind == KoyomiKind.SEKKI -> 3
        f.kind == KoyomiKind.MOON -> 4
        f.kind == KoyomiKind.KINENBI -> 5
        else -> 6
    }

    fun pick(facts: List<KoyomiFact>, prefer: Set<String>, skip: Set<String>, talked: Set<String>): KoyomiFact? =
        facts.filter { it.kind.json !in skip && it.id !in talked }
            .minWithOrNull(compareBy<KoyomiFact> { it.kind.json !in prefer }.thenBy(::rank).thenBy { it.kind == KoyomiKind.REGIONAL })

    /** The prompt's `calendar` (companion/events/chat.md): every key, null where it doesn't apply. */
    fun vars(f: KoyomiFact): Map<String, Any?> {
        val day = "${f.date.monthValue}月${f.date.dayOfMonth}日"
        return mapOf(
            "name" to f.name,
            "reading" to f.reading,
            "when" to when (val r = f.relation) {
                Relation.Today -> "今日（$day）"
                is Relation.DayOf -> "${day}から${r.day}日目"
                is Relation.DaysAhead -> "あと${r.days}日（$day）"
                Relation.Yesterday -> "昨日（$day）"
            },
            "note" to f.note,
            "fixed" to (f.certainty == Certainty.FIXED).takeIf { it },
            "tradition" to (f.certainty == Certainty.TRADITION).takeIf { it },
            "rokuyou" to (f.kind == KoyomiKind.ROKUYOU).takeIf { it },
            "designated" to f.designatedBy,
            "regional" to f.regions,
        )
    }
}
