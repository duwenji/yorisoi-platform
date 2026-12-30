package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.core.text.localized
import io.github.duwenji.yorisoi.kit.geo.weather.Weather

/** Why a season's song can't come up now, for the detailed record (platform REQ-NEARBY-TALK F-35). */
enum class SongBlock(val json: String) {
    /** The user turned songs off. */
    OFF("off"),
    /** The user or the channel wants little talk, which leaves songs out (F-27). */
    QUIET("quiet"),
    /** The channel doesn't play them (`talk.events.song`). */
    CHANNEL("channel"),
    /** Two this walk or ride already (F-23). */
    COUNT("count"),
    /** Less than twenty minutes since the last (F-23). */
    GAP("gap"),
    /** A call is on (F-26). */
    CALL("call"),
    /** Another app plays music or video and the user doesn't let a song pause it (F-26). */
    OTHER_AUDIO("other_audio"),
    /** No song of the season, time and weather kept on the device, or not the one a cue names (F-34). */
    NO_SONG("no_song"),
    /** A spot would come to be said while the song plays (F-23). */
    SPOT_SOON("spot_soon"),
}

/**
 * When a season's song may come up on a walk or ride (platform REQ-NEARBY-TALK F-23, F-27, R-5), and the
 * words the song catalog uses for now (platform API-SONGS `timesOfDay`, `weather`).
 */
object SongMoment {
    /** At most this many songs a walk or ride, this far apart (F-23). */
    const val MAX_AN_OUTING = 2
    const val GAP_MS = 20 * 60_000L

    /**
     * Why the walk or ride doesn't let a song come up now, by the songs played so far, or null when it does.
     * Any time of it: the first comes with the first chat, after its word (REQ-KOYOMI F-42, R-5).
     */
    fun block(played: Int, lastAt: Long, now: Long): SongBlock? = when {
        played >= MAX_AN_OUTING -> SongBlock.COUNT
        played > 0 && now - lastAt < GAP_MS -> SongBlock.GAP
        else -> null
    }

    /** The same for a song a channel's cue names at its place: it counts among the songs, but doesn't wait for the gap (F-42). */
    fun blockAtPlace(played: Int): SongBlock? = SongBlock.COUNT.takeIf { played >= MAX_AN_OUTING }

    /** The catalog's word for [time], the time of day by the Sun as the AI is told (platform REQ-ENVIRONMENT F-2). */
    fun timeOfDay(time: TimeOfDay): String = when (time) {
        TimeOfDay.MORNING -> "morning"
        TimeOfDay.DAY -> "day"
        TimeOfDay.EVENING -> "evening"
        TimeOfDay.NIGHT, TimeOfDay.LATE_NIGHT -> "night"
    }

    /** The catalog's weather for [weather] (WMO codes), or null when not known. */
    fun weather(weather: Weather?): String? = when (val code = weather?.code) {
        null -> null
        0, 1 -> "clear"
        in 71..77, 85, 86 -> "snow"
        in 51..67, in 80..82, in 95..99 -> "rain"
        else -> "cloudy"
    }

    /** The season's word in the app's language, for the fixed line before a song (platform REQ-LANGUAGES F-14). */
    fun seasonWord(season: String): String = when (season) {
        "spring" -> localized("春", "spring", "春", "봄")
        "summer" -> localized("夏", "summer", "夏", "여름")
        "autumn" -> localized("秋", "autumn", "秋", "가을")
        "winter" -> localized("冬", "winter", "冬", "겨울")
        else -> localized("季節", "the season", "这个季节", "계절")
    }
}
