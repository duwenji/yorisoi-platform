package io.github.duwenji.yorisoi.kit.requests

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** Whether a place is open now (F-6). */
enum class OpenState { OPEN, CLOSED, UNKNOWN }

/**
 * OSM's `opening_hours`, read in the common forms kit-geo's SpotFacts shows: rules split by `;`, each the days
 * (`Mo-Fr`, `Sa,Su`, `PH`) then times (`11:00-14:00,17:00-22:00`) or `off`; and `24/7`. A later rule replaces the
 * earlier ones on the days it names, a time past midnight (`18:00-02:00`) runs into the next day, and a day no rule
 * names is closed. Anything else (`sunset`, `+`, comments, months) is [OpenState.UNKNOWN], never a guess.
 */
object OpeningHours {
    /**
     * Whether a place with [value] is open at [at] (local time). [holiday] and [holidayBefore] say whether that day and
     * the day before are public holidays, for the rules with `PH`.
     */
    fun stateAt(value: String?, at: LocalDateTime, holiday: Boolean = false, holidayBefore: Boolean = false): OpenState {
        if (value.isNullOrBlank()) return OpenState.UNKNOWN
        val rules = value.split(';').map { it.trim() }.filter { it.isNotEmpty() }
            .map { parse(it) ?: return OpenState.UNKNOWN }
        if (rules.isEmpty()) return OpenState.UNKNOWN
        val minute = at.hour * 60 + at.minute
        val today = ruleFor(rules, at.dayOfWeek, holiday)
        val yesterday = ruleFor(rules, at.dayOfWeek.minus(1), holidayBefore)
        val open = today?.spans.orEmpty().any { minute >= it.first && minute < it.last } ||
            yesterday?.spans.orEmpty().any { it.last > DAY && minute + DAY < it.last }
        return if (open) OpenState.OPEN else OpenState.CLOSED
    }

    /**
     * When a place with [value], open at [at], closes next: the end of the span [at] is in (段 3, F-32). Null when it isn't
     * open then, when the hours can't be read, and for `24/7`.
     */
    fun closesAt(value: String?, at: LocalDateTime, holiday: Boolean = false, holidayBefore: Boolean = false): LocalTime? {
        if (value.isNullOrBlank() || value.trim() == "24/7") return null
        val rules = value.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { parse(it) ?: return null }
        val minute = at.hour * 60 + at.minute
        val end = ruleFor(rules, at.dayOfWeek, holiday)?.spans.orEmpty().firstOrNull { minute >= it.first && minute < it.last }?.last
            ?: ruleFor(rules, at.dayOfWeek.minus(1), holidayBefore)?.spans.orEmpty().firstOrNull { it.last > DAY && minute + DAY < it.last }?.let { it.last - DAY }
            ?: return null
        val m = end % DAY
        return LocalTime.of(m / 60, m % 60)
    }

    /** One rule: the days it names (null for every day), and the spans in minutes from midnight (empty when off). */
    private class Rule(val days: Set<DayOfWeek>?, val holidays: Boolean, val spans: List<IntRange>)

    private fun ruleFor(rules: List<Rule>, day: DayOfWeek, holiday: Boolean): Rule? =
        rules.lastOrNull { it.days == null || day in it.days || (holiday && it.holidays) }

    private fun parse(rule: String): Rule? {
        if (rule == "24/7") return Rule(null, false, listOf(0..DAY))
        val parts = rule.split(Regex("""\s+"""), limit = 2)
        val (spec, times) = when {
            parts.size == 2 && DAYS_SPEC.matches(parts[0]) -> parts[0] to parts[1]
            DAYS_SPEC.matches(rule) -> return null
            else -> null to rule
        }
        val spans = when (times.lowercase()) {
            "off", "closed" -> emptyList()
            else -> times.split(',').map { span(it.trim()) ?: return null }
        }
        if (spec == null) return Rule(null, false, spans)
        val days = mutableSetOf<DayOfWeek>()
        var holidays = false
        for (range in spec.split(',')) {
            val ends = range.split('-')
            if ("PH" in ends) {
                if (ends.size != 1) return null
                holidays = true
                continue
            }
            val from = DAYS.indexOf(ends.first())
            val to = DAYS.indexOf(ends.last())
            var i = from
            while (true) {
                days += DayOfWeek.of(i + 1)
                if (i == to) break
                i = (i + 1) % 7
            }
        }
        return Rule(days, holidays, spans)
    }

    /** `11:00-14:00` as minutes; an end at or before the start runs into the next day. */
    private fun span(text: String): IntRange? {
        val m = TIME_SPAN.matchEntire(text) ?: return null
        val start = minutes(m.groupValues[1]) ?: return null
        var end = minutes(m.groupValues[2]) ?: return null
        if (start >= DAY) return null
        if (end <= start) end += DAY
        return start..end
    }

    private fun minutes(hhmm: String): Int? {
        val (h, m) = hhmm.split(':').map { it.toInt() }
        return if (h > 48 || m > 59) null else h * 60 + m
    }

    private const val DAY = 24 * 60
    private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private val DAYS_SPEC = Regex("""(?:Mo|Tu|We|Th|Fr|Sa|Su|PH)(?:[-,](?:Mo|Tu|We|Th|Fr|Sa|Su|PH))*""")
    private val TIME_SPAN = Regex("""(\d{1,2}:\d{2})-(\d{1,2}:\d{2})""")
}
