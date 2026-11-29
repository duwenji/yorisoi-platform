package io.github.duwenji.yorisoi.kit.geo.weather

/**
 * The next two hours of the forecast in one sentence (REQ-ENVIRONMENT F-5): only the first turn
 * (starting, stopping, getting heavy), e.g. "30分ほどで雨が降り出す予報". Pure logic.
 */
object ForecastSummary {
    private const val SLOT_MS = 15 * 60_000L

    /** Null when there is no forecast to go on. */
    fun of(weather: Weather, now: Long): String? {
        val coming = weather.forecast.filter { it.at > now }
        if (coming.isEmpty()) return null
        val heavyMm = WeatherChangeDetector.HEAVY_RAIN_MM_PER_H / 4.0
        fun wet(s: ForecastSlot) = WeatherCodes.isWet(s.code) || s.precipitationMm > 0
        fun heavy(s: ForecastSlot) = WeatherCodes.isHeavy(s.code) || s.precipitationMm >= heavyMm
        fun minutes(s: ForecastSlot) = ((s.at - SLOT_MS - now) / 60_000).toInt().coerceAtLeast(0)

        if (weather.isWet) {
            val what = word(weather.code)
            coming.firstOrNull { !wet(it) }?.let { return "${soon(minutes(it))}${what}がやむ予報" }
            val heavyNow = weather.code?.let(WeatherCodes::isHeavy) == true || weather.precipitationMm >= heavyMm
            if (!heavyNow) coming.firstOrNull(::heavy)?.let { return "${soon(minutes(it))}${what}が強まる予報" }
            return "2時間ほどは${what}が続く予報"
        }
        coming.firstOrNull(::wet)?.let {
            return if (WeatherCodes.isThunder(it.code)) "${soon(minutes(it))}雷雨になる予報"
            else "${soon(minutes(it))}${word(it.code)}が降り出す予報"
        }
        return "2時間ほどは大きな変わりはない予報"
    }

    private fun word(code: Int?): String = when {
        code == null -> "雨"
        code in 71..77 || code in 85..86 -> "雪"
        else -> "雨"
    }

    /** "まもなく", "30分ほどで", "1時間ほどで", "1時間半ほどで", "2時間ほどで". */
    internal fun soon(minutes: Int): String = when {
        minutes < 10 -> "まもなく"
        minutes < 50 -> "${(minutes + 5) / 10 * 10}分ほどで"
        minutes < 75 -> "1時間ほどで"
        minutes < 105 -> "1時間半ほどで"
        else -> "2時間ほどで"
    }
}
