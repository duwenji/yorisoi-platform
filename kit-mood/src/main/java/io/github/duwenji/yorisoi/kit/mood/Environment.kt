package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.kit.calendar.Sun
import io.github.duwenji.yorisoi.kit.calendar.SunTimes
import io.github.duwenji.yorisoi.kit.geo.weather.ForecastSummary
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The weather in the four kinds the spot guide's cache tells apart (REQ-ENVIRONMENT F-10). */
enum class SkyClass(val label: String) {
    CLEAR("晴れ"), CLOUDY("くもり"), RAIN("雨"), SNOW("雪");

    companion object {
        fun of(sky: Sky?): SkyClass? = when (sky) {
            null -> null
            Sky.CLEAR -> CLEAR
            Sky.CLOUDY, Sky.FOG -> CLOUDY
            Sky.RAIN, Sky.THUNDER -> RAIN
            Sky.SNOW -> SNOW
        }
    }
}

/** A sunrise or sunset coming within two hours (REQ-ENVIRONMENT F-9). */
data class SunEvent(val label: String, val at: Instant, val minutesLeft: Int)

/**
 * The surroundings the AI is told about (REQ-ENVIRONMENT F-8): the season, the time of day and the
 * sky's light by the Sun, and the weather. [weather] is null when it couldn't be fetched; the rest
 * still holds. Both apps pass it to their prompts the same way ([companionVars], [guideVars]).
 */
data class Environment(
    val at: Instant,
    val sun: SunTimes?,
    val weather: Weather?,
    val zone: ZoneId = JST,
) {
    val season: Season get() = Season.of(at.atZone(zone).monthValue)
    val time: TimeOfDay get() = TimeOfDay.of(at, sun, zone)
    /** [time] in words for the AI: the day before noon is 「昼前」, since 「昼」 alone was taken for the afternoon (D-4). */
    private val timeLabel: String
        get() = if (time == TimeOfDay.DAY && at.atZone(zone).hour < NOON) "昼前" else time.label
    val daylight: Daylight get() = Daylight.of(at, sun, zone)
    val sky: Sky? get() = Sky.of(weather?.code)
    val skyClass: SkyClass? get() = SkyClass.of(sky)

    /** What the spot guide's cache key adds, so a cached guide never meets other surroundings (F-11). */
    val guideKey: String get() = "${season.name}/${daylight.name}/${skyClass?.name ?: "-"}"

    /** "30分ほどで雨が降り出す予報" etc., or null without a forecast (F-5). */
    val forecast: String? get() = weather?.let { ForecastSummary.of(it, at.toEpochMilli()) }

    /** The sunrise or sunset within the next two hours, the nearer first; null otherwise. */
    val sunEvent: SunEvent?
        get() {
            val s = sun ?: return null
            return listOfNotNull(s.sunrise?.let { "日の出" to it }, s.sunset?.let { "日の入り" to it })
                .filter { (_, t) -> !t.isBefore(at) && Duration.between(at, t) <= SUN_EVENT_AHEAD }
                .minByOrNull { (_, t) -> t }
                ?.let { (label, t) -> SunEvent(label, t, Duration.between(at, t).toMinutes().toInt()) }
        }

    /**
     * The values of the "# 空と天気" block for the companion's situation (F-9). [headingDeg] is where
     * the user is going while moving, for CycleGuide's head or tail wind (F-7); null for SanpoGuide and
     * when stopped. Absent values are null, so the template leaves their lines out.
     */
    fun companionVars(headingDeg: Double? = null): Map<String, Any?> {
        val w = weather
        return mapOf(
            "time_of_day" to timeLabel,
            "daylight" to daylight.label,
            "weather" to w?.toString(),
            "feels_c" to w?.apparentC?.takeIf { abs(it - w.temperatureC) >= FEELS_DIFF_C }?.let(::degrees),
            "forecast" to forecast,
            "sun_event" to sunEvent?.let(::describe),
            "max_c" to w?.maxC?.let(::degrees),
            "min_c" to w?.minC?.let(::degrees),
            "wind" to w?.wind?.description,
            "relative_wind" to w?.wind?.relativeTo(headingDeg)?.label,
        )
    }

    /** The few values the spot guide gets, all in [guideKey] (F-10). */
    fun guideVars(): Map<String, Any?> = mapOf(
        "season" to season.label,
        "daylight" to daylight.label,
        "sky" to skyClass?.label,
    )

    /** For the developer's log (F-16, F-17). */
    fun diagnostics(): List<Pair<String, Any?>> = listOf(
        "timeOfDay" to time.name,
        "daylight" to daylight.name,
        "apparentC" to weather?.apparentC,
        "maxC" to weather?.maxC,
        "minC" to weather?.minC,
        "windMs" to weather?.wind?.speedMs,
        "gustMs" to weather?.wind?.gustMs,
        "windFromDeg" to weather?.wind?.fromDeg,
        "forecast" to forecast,
    )

    private fun describe(e: SunEvent): String {
        // To the nearest minute, as almanacs give it.
        val clock = e.at.plusSeconds(30).atZone(zone).format(CLOCK)
        val left = if (e.minutesLeft < 5) "まもなく" else "あと約${(e.minutesLeft + 2) / 5 * 5}分"
        return "${e.label} $clock、$left"
    }

    private fun degrees(c: Double): String = c.roundToInt().toString()

    companion object {
        val JST: ZoneId = ZoneOffset.ofHours(9)
        private val SUN_EVENT_AHEAD: Duration = Duration.ofHours(2)
        private const val NOON = 12
        private const val FEELS_DIFF_C = 3.0
        private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT)
    }
}

/**
 * The day's [SunTimes], worked out again only when the day changes (REQ-ENVIRONMENT N-3) or the user
 * has moved far (about 50 km, a minute or so of sunrise).
 */
class DailySun(private val zone: ZoneId = Environment.JST) {
    private var cached: SunTimes? = null
    private var lat = Double.NaN
    private var lon = Double.NaN

    fun at(at: Instant, lat: Double, lon: Double): SunTimes {
        val date: LocalDate = at.atZone(zone).toLocalDate()
        val c = cached
        if (c != null && c.date == date && abs(lat - this.lat) < MOVE_DEG && abs(lon - this.lon) < MOVE_DEG) return c
        return Sun.on(date, lat, lon, zone).also { cached = it; this.lat = lat; this.lon = lon }
    }

    private companion object {
        const val MOVE_DEG = 0.5
    }
}
