package io.github.duwenji.yorisoi.kit.walk.guide

import android.content.SharedPreferences
import java.time.LocalDate

/**
 * The spots asked of the relay today, kept over the app's restarts (platform REQ-SPOT-REFERENCES F-29: once a day a
 * spot on this device). Only the day's ids are kept; a new day forgets them.
 */
class PrefsAskedToday(private val prefs: SharedPreferences) : References.AskedToday {
    @Synchronized
    override fun take(spot: String, day: LocalDate): Boolean {
        val kept = if (prefs.getString(DAY, null) == day.toString()) prefs.getStringSet(SPOTS, null).orEmpty() else emptySet()
        if (spot in kept) return false
        prefs.edit().putString(DAY, day.toString()).putStringSet(SPOTS, kept + spot).apply()
        return true
    }

    private companion object {
        const val DAY = "day"
        const val SPOTS = "spots"
    }
}
