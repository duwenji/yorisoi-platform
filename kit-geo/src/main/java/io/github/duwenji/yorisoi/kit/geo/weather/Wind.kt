package io.github.duwenji.yorisoi.kit.geo.weather

import io.github.duwenji.yorisoi.kit.geo.NearbyHighlights
import kotlin.math.abs

/** How strong the wind is, in words (REQ-ENVIRONMENT F-6). The AI gets these, not m/s. */
enum class WindLevel(val label: String) {
    CALM("おだやか"), MODERATE("やや強い"), STRONG("強い"),
}

/** The wind against the way the user is going (REQ-ENVIRONMENT F-7). */
enum class RelativeWind(val label: String) {
    HEAD("向かい風"), TAIL("追い風"), CROSS("横風"),
}

/**
 * The wind at 10 m: [speedMs] and [gustMs] in m/s, [fromDeg] where it blows from (0 north, 90 east),
 * as Open-Meteo gives it.
 */
data class Wind(val speedMs: Double, val gustMs: Double? = null, val fromDeg: Double? = null) {
    /** Calm under 3 m/s, strong from 8 m/s or gusts from 13 m/s, moderate in between. */
    val level: WindLevel
        get() = when {
            speedMs >= STRONG_MS || (gustMs ?: 0.0) >= STRONG_GUST_MS -> WindLevel.STRONG
            speedMs >= MODERATE_MS -> WindLevel.MODERATE
            else -> WindLevel.CALM
        }

    /** Where it blows from, in 8 points ("北"), or null when unknown. */
    val from: String? get() = fromDeg?.let(NearbyHighlights::compass)

    /** For the prompt, e.g. "北からのやや強い風", or "風はおだやか". */
    val description: String
        get() = if (level == WindLevel.CALM) "風はおだやか" else listOfNotNull(from?.let { "${it}からの" }, "${level.label}風").joinToString("")

    /**
     * Head, tail or cross wind for someone going [headingDeg] (0 north): head when it comes from within
     * 45° either side of ahead, tail within 45° of behind. Null when calm, when either direction is
     * unknown, or when [headingDeg] is null (the user isn't moving).
     */
    fun relativeTo(headingDeg: Double?): RelativeWind? {
        val from = fromDeg ?: return null
        if (headingDeg == null || level == WindLevel.CALM) return null
        val off = angle(from, headingDeg)
        return when {
            off <= QUARTER -> RelativeWind.HEAD
            off >= 180 - QUARTER -> RelativeWind.TAIL
            else -> RelativeWind.CROSS
        }
    }

    private companion object {
        const val MODERATE_MS = 3.0
        const val STRONG_MS = 8.0
        const val STRONG_GUST_MS = 13.0
        const val QUARTER = 45.0

        /** 0..180 between two bearings. */
        fun angle(a: Double, b: Double): Double {
            val d = abs(((a - b) % 360 + 360) % 360)
            return if (d > 180) 360 - d else d
        }
    }
}
