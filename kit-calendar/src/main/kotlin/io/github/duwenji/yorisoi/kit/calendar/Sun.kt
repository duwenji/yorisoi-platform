package io.github.duwenji.yorisoi.kit.calendar

import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Direction
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.searchAltitude
import io.github.cosinekitty.astronomy.searchRiseSet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A day's sun at a place (REQ-ENVIRONMENT F-1). [dawn] and [dusk] are when the Sun's centre is 6°
 * below the horizon (civil twilight): between them it is light enough to be outside without lights.
 * Any of them is null when the Sun doesn't cross that height on [date] (never in Japan).
 */
data class SunTimes(
    val date: LocalDate,
    val dawn: Instant?,
    val sunrise: Instant?,
    val sunset: Instant?,
    val dusk: Instant?,
) {
    /** True when every time is known, so the time of day can follow the Sun. */
    val isComplete: Boolean get() = dawn != null && sunrise != null && sunset != null && dusk != null
}

/** The Sun's times by Astronomy Engine, on the device with no network (REQ-ENVIRONMENT D-3). */
object Sun {
    /** Civil twilight: the Sun's centre 6° below the horizon. */
    private const val CIVIL_TWILIGHT_DEG = -6.0

    /** The times on [date] in [zone] (Japan's by default) at [lat], [lon]. */
    fun on(date: LocalDate, lat: Double, lon: Double, zone: ZoneId = Astro.JST): SunTimes {
        val observer = Observer(lat, lon, 0.0)
        val start = Time.fromMillisecondsSince1970(date.atStartOfDay(zone).toInstant().toEpochMilli())
        fun Time?.instant(): Instant? = this?.let { Instant.ofEpochMilli(it.toMillisecondsSince1970()) }
            ?.takeIf { Astro.dateIn(it, zone) == date }
        return SunTimes(
            date = date,
            dawn = searchAltitude(Body.Sun, observer, Direction.Rise, start, 1.0, CIVIL_TWILIGHT_DEG).instant(),
            sunrise = searchRiseSet(Body.Sun, observer, Direction.Rise, start, 1.0).instant(),
            sunset = searchRiseSet(Body.Sun, observer, Direction.Set, start, 1.0).instant(),
            dusk = searchAltitude(Body.Sun, observer, Direction.Set, start, 1.0, CIVIL_TWILIGHT_DEG).instant(),
        )
    }

    /** The times on the day [at] falls on in [zone]. */
    fun at(at: Instant, lat: Double, lon: Double, zone: ZoneId = Astro.JST): SunTimes =
        on(Astro.dateIn(at, zone), lat, lon, zone)
}
