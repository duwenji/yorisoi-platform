package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.kit.calendar.SunTimes
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import java.time.Instant

/**
 * The sky and the weather where the user is (walking or riding), as the AI is told of them (platform REQ-ENVIRONMENT F-8).
 * The day's sunrise and sunset are worked out on the phone from [where] (D-3), once a day (N-3); until
 * the place is known, the time of day is the clock's (F-2). [onSun] hears of each day's times and
 * [onTurn] of each turn of the time of day or the light, for the developer's record (F-16, F-17).
 */
class Skies(
    private val where: () -> Pair<Double, Double>?,
    private val onSun: (SunTimes) -> Unit = {},
    private val onTurn: (Environment) -> Unit = {},
) {
    private val daily = DailySun()
    private var told: SunTimes? = null
    private var last: Pair<TimeOfDay, Daylight>? = null

    /** Today's sun where the user is (walking or riding), or null before the place is known or if it can't be worked out. */
    @Synchronized
    fun sun(at: Instant = Instant.now()): SunTimes? {
        val (lat, lon) = where() ?: return null
        val sun = runCatching { daily.at(at, lat, lon) }.getOrNull() ?: return null
        if (sun !== told) {
            told = sun
            onSun(sun)
        }
        return sun
    }

    /** Tells [onSun] again at the next look, for a record just started (F-16). */
    @Synchronized
    fun forget() {
        told = null
        last = null
    }

    fun at(weather: Weather?, at: Instant = Instant.now()): Environment = Environment(at, sun(at), weather)

    /** Tells [onTurn] when the time of day or the light has changed since the last look; called on the walk's or ride's ticks. */
    @Synchronized
    fun watch(at: Instant = Instant.now()) {
        val env = at(null, at)
        val now = env.time to env.daylight
        if (last != null && last != now) onTurn(env)
        last = now
    }
}
