package io.github.duwenji.yorisoi.kit.geo

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * How a local event is put to the AI and in the fixed line (platform REQ-LOCAL-EVENTS F-27, F-28,
 * F-30): the values of `local_event` in `companion/events/chat.md`, and of
 * `companion/events/event_preview.md` (only an app that tells of events ahead uses it). Dates and times are given as the open data has them, for
 * the AI not to put them in other words.
 */
object LocalEventTalk {
    /** `local_event` for a chat: the venue's distance and direction only when it is known (F-30). */
    fun chatVars(nearby: NearbyLocalEvent, nowMs: Long): Map<String, Any?> = common(nearby, nowMs) + mapOf(
        "area" to nearby.event.area.takeIf { nearby.event.precision == EventPrecision.AREA },
        "where" to where(nearby),
    )

    /** `event_preview`'s variables: only an event at its venue is told of ahead (F-30). */
    fun previewVars(nearby: NearbyLocalEvent, nowMs: Long): Map<String, Any?> = common(nearby, nowMs) + mapOf(
        "distance_m" to nearby.distanceM,
        "direction" to nearby.side,
        "area" to null,
    )

    private fun common(nearby: NearbyLocalEvent, nowMs: Long): Map<String, Any?> {
        val e = nearby.event
        return mapOf(
            "name" to e.name,
            "when" to whenText(e.startDate, e.endDate, today(nowMs)),
            "time" to timeText(e.startTime, e.endTime),
            "venue" to e.venue,
            "summary" to e.summary,
            "conditions" to e.conditions,
            "publisher" to e.source.publisher,
        )
    }

    /** `北に250mほど（前方）`, or null for an event somewhere in a town. */
    internal fun where(nearby: NearbyLocalEvent): String? {
        val compass = nearby.compass ?: return null
        return "${compass}に${nearby.distanceM}mほど" + (nearby.side?.let { "（$it）" } ?: "")
    }

    /** `今日（11月21日）`, or `11月20日から23日まで（今日は2日目）` for an event of several days. */
    internal fun whenText(start: LocalDate, end: LocalDate, today: LocalDate): String {
        if (start == end) return "今日（${md(start)}）"
        val last = if (end.monthValue == start.monthValue && end.year == start.year) "${end.dayOfMonth}日" else md(end)
        val day = ChronoUnit.DAYS.between(start, today) + 1
        return "${md(start)}から${last}まで（今日は${day}日目）"
    }

    /** `9:00〜12:00`, `9:00から`, `12:00まで`, or null. */
    internal fun timeText(start: LocalTime?, end: LocalTime?): String? = when {
        start != null && end != null && end > start -> "${hm(start)}〜${hm(end)}"
        start != null -> "${hm(start)}から"
        end != null -> "${hm(end)}まで"
        else -> null
    }

    private fun today(nowMs: Long) = Instant.ofEpochMilli(nowMs).atZone(LocalEvents.ZONE).toLocalDate()
    private fun md(d: LocalDate) = "${d.monthValue}月${d.dayOfMonth}日"
    private fun hm(t: LocalTime) = "${t.hour}:%02d".format(t.minute)
}
