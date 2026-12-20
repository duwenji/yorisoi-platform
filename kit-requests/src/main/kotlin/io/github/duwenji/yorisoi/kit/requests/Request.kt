package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.Words

/** How the user moves, for the default range and for turning minutes into metres (F-3,「要望の条件」`within`). */
enum class Mover(val defaultRangeM: Int, val metersPerMinute: Int) {
    WALK(800, 80),
    CYCLE(2000, 250),
}

/**
 * A request (F-1): one [kind], the [conditions] a place must meet, how far to look ([rangeM]) and the words that map
 * onto no map data ([unsupported]), said as unknown rather than used (F-17).
 */
data class Request(
    val kind: RequestKind,
    val conditions: List<RequestCondition> = emptyList(),
    val rangeM: Int,
    val unsupported: List<String> = emptyList(),
) {
    /** The same request over twice the range, for the one search again when nothing was found (F-3). */
    fun widened(): Request = copy(rangeM = rangeM * 2)

    /** Whether a place with these OSM [tags] meets every condition (F-7). A place with no tags meets none. */
    fun accepts(tags: Map<String, String>): Boolean = conditions.all { it.matches(tags) }

    companion object {
        /** The request a button makes (段 1). */
        fun of(kind: RequestKind, mover: Mover): Request = Request(kind, rangeM = mover.defaultRangeM)

        /**
         * The request from the AI's answer (段 2), keeping only the values in the lists: an unknown [kind] makes none,
         * unknown conditions are dropped (F-1). [conditions] are pairs of a condition's code and its value (the
         * cuisine's code for `cuisine`). [withinMinutes] sets the range, 1 to 60 minutes.
         */
        fun parse(
            kind: String?,
            conditions: List<Pair<String, String?>>,
            withinMinutes: Int?,
            unsupported: List<String>,
            mover: Mover,
        ): Request? {
            val k = RequestKind.of(kind) ?: return null
            val range = withinMinutes?.coerceIn(1, 60)?.let { it * mover.metersPerMinute } ?: mover.defaultRangeM
            return Request(
                kind = k,
                conditions = conditions.mapNotNull { (code, value) -> RequestCondition.of(code, value) }.distinct(),
                rangeM = range,
                unsupported = unsupported.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3),
            )
        }
    }
}

/** A condition that maps onto OSM tags (REQ-REQUESTS「要望の条件」). The range (`within`) is [Request.rangeM]. */
sealed class RequestCondition(val code: String) {
    abstract fun matches(tags: Map<String, String>): Boolean

    data class Cuisine(val cuisine: CuisineKind) : RequestCondition("cuisine") {
        override fun matches(tags: Map<String, String>): Boolean = CuisineKind.allOf(tags).contains(cuisine)
    }

    data object Wheelchair : RequestCondition("wheelchair") {
        override fun matches(tags: Map<String, String>) = tags["wheelchair"] == "yes"
    }

    data object Outdoor : RequestCondition("outdoor") {
        override fun matches(tags: Map<String, String>) = tags["outdoor_seating"] == "yes"
    }

    data object Takeaway : RequestCondition("takeaway") {
        override fun matches(tags: Map<String, String>) = tags["takeaway"] in setOf("yes", "only")
    }

    data object NoSmoking : RequestCondition("no_smoking") {
        override fun matches(tags: Map<String, String>) = tags["smoking"] in setOf("no", "outside")
    }

    companion object {
        /** The condition spelled [code] (with [value] for `cuisine`), or null for one not in the list. */
        fun of(code: String, value: String?): RequestCondition? = when (code) {
            "cuisine" -> CuisineKind.of(value)?.let(::Cuisine)
            "wheelchair" -> Wheelchair
            "outdoor" -> Outdoor
            "takeaway" -> Takeaway
            "no_smoking" -> NoSmoking
            else -> null
        }
    }
}

/**
 * The cuisines a request can name, and said after a candidate's name (F-17). [code] is the spelling in the AI's
 * answer; [osm] are the values of OSM's `cuisine` it covers.
 */
enum class CuisineKind(val code: String, internal val words: Words, private val osm: Set<String> = setOf(code)) {
    RAMEN("ramen", Words("ラーメン", "ramen", "拉面", "라멘")),
    SOBA("soba", Words("そば", "soba", "荞麦面", "소바")),
    UDON("udon", Words("うどん", "udon", "乌冬面", "우동")),
    SUSHI("sushi", Words("寿司", "sushi", "寿司", "스시")),
    CURRY("curry", Words("カレー", "curry", "咖喱", "카레")),
    CHINESE("chinese", Words("中華", "Chinese food", "中餐", "중식")),
    JAPANESE("japanese", Words("和食", "Japanese food", "日料", "일식")),
    WESTERN("western", Words("洋食", "Western food", "西餐", "양식"), setOf("western", "yoshoku")),
    ITALIAN("italian", Words("イタリアン", "Italian food", "意大利菜", "이탈리안"), setOf("italian", "pizza", "pasta")),
    FRENCH("french", Words("フレンチ", "French food", "法餐", "프렌치")),
    BURGER("burger", Words("ハンバーガー", "burgers", "汉堡", "햄버거")),
    KOREAN("korean", Words("韓国料理", "Korean food", "韩国料理", "한식")),
    INDIAN("indian", Words("インド料理", "Indian food", "印度菜", "인도 요리")),
    YAKINIKU("yakiniku", Words("焼肉", "yakiniku", "烤肉", "야키니쿠")),
    GYUDON("beef_bowl", Words("牛丼", "beef bowls", "牛肉盖饭", "규동")),
    TONKATSU("tonkatsu", Words("とんかつ", "tonkatsu", "炸猪排", "돈카츠")),
    TEMPURA("tempura", Words("天ぷら", "tempura", "天妇罗", "덴푸라")),
    OKONOMIYAKI("okonomiyaki", Words("お好み焼き", "okonomiyaki", "大阪烧", "오코노미야키")),
    ;

    companion object {
        fun of(code: String?): CuisineKind? = entries.firstOrNull { it.code == code?.trim()?.lowercase() }

        /** The cuisines in a place's `cuisine` (values split by `;`), in the order written. */
        fun allOf(tags: Map<String, String>): List<CuisineKind> =
            tags["cuisine"].orEmpty().split(';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                .mapNotNull { value -> entries.firstOrNull { value in it.osm } }.distinct()
    }
}
