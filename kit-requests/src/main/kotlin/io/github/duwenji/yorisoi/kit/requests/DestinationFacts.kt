package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.Words
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * What is said of the place being headed for, from its OSM tags (段 3): what it is, for the introduction when there is no
 * AI (F-28), and what helps once there, said on arriving (F-32). The two never share a fact: the tags of [ARRIVAL_KEYS]
 * are said on arriving only, and are kept from the AI's introduction ([forIntro]), so nothing is said twice (D-17).
 * No AI and nothing that isn't in the tags (D-16).
 */
object DestinationFacts {
    /** The tags said on arriving only (F-32); `payment:*` too. */
    val ARRIVAL_KEYS = setOf("opening_hours", "smoking", "wheelchair", "takeaway", "toilets", "toilets:wheelchair")

    /** How close the closing time must be to be said (F-32). */
    val CLOSING_WITHIN: Duration = Duration.ofHours(1)

    /** Whether [key] is said on arriving only. */
    fun isArrivalKey(key: String): Boolean = key in ARRIVAL_KEYS || key.startsWith("payment:")

    /**
     * Whether [tags] tell more of the place than its name and kind (F-28, TALK-QUALITY P-1): only then is the AI asked
     * for an introduction; the kind, the brand and the cuisine alone are said by [intro], and a website is read by the preparer, not told.
     */
    fun hasGrounds(tags: Map<String, String>): Boolean =
        forIntro(tags).keys.any { k -> !k.startsWith("name") && k !in BASIC_KEYS }

    private val BASIC_KEYS = setOf("amenity", "shop", "railway", "public_transport", "brand", "cuisine", "outdoor_seating", "website")

    /** [tags] without those said on arriving: what the AI's introduction is given (F-28). */
    fun forIntro(tags: Map<String, String>): Map<String, String> = tags.filterKeys { !isArrivalKey(it) }

    /**
     * The introduction made from the map data when the AI can't make one (F-28): 「〇〇は、ラーメンの店です。」 Null when the
     * tags don't say what the place is beyond the kind already heard (a station, a toilet).
     */
    fun intro(name: String, tags: Map<String, String>, language: AppLanguage = Languages.current): String? {
        val what = what(tags, language) ?: return null
        return INTRO.of(language).replace("{p}", name).replace("{w}", what)
    }

    /**
     * What helps once at the place (F-32), each a sentence, in this order: the closing time when it closes within
     * [CLOSING_WITHIN] of [at], how to pay, smoking, a wheelchair, taking food away, the toilets. Empty when the tags say
     * none of them.
     */
    fun arrival(
        tags: Map<String, String>,
        at: LocalDateTime,
        language: AppLanguage = Languages.current,
        holiday: Boolean = false,
        holidayBefore: Boolean = false,
    ): List<String> {
        val l = language
        val out = mutableListOf<String>()
        OpeningHours.closesAt(tags["opening_hours"], at, holiday, holidayBefore)?.let { closes ->
            val minutes = Duration.between(at.toLocalTime(), closes).toMinutes().let { if (it < 0) it + 24 * 60 else it }
            if (minutes <= CLOSING_WITHIN.toMinutes()) out += CLOSES.of(l).replace("{t}", time(closes, l))
        }
        payment(tags)?.let { out += it.of(l) }
        when (tags["smoking"]) {
            "no" -> out += NO_SMOKING.of(l)
            "separated", "isolated" -> out += SMOKING_APART.of(l)
            "yes" -> out += SMOKING.of(l)
            "outside" -> out += SMOKING_OUTSIDE.of(l)
        }
        when (tags["wheelchair"]) {
            "yes" -> out += WHEELCHAIR.of(l)
            "limited" -> out += WHEELCHAIR_LIMITED.of(l)
            "no" -> out += WHEELCHAIR_NO.of(l)
        }
        when (tags["takeaway"]) {
            "yes" -> out += TAKEAWAY.of(l)
            "only" -> out += TAKEAWAY_ONLY.of(l)
        }
        when {
            tags["toilets:wheelchair"] == "yes" -> out += TOILETS_WHEELCHAIR.of(l)
            tags["toilets"] == "yes" -> out += TOILETS.of(l)
        }
        return out
    }

    /** Cash only, or cards and electronic money taken; null when the tags don't say. */
    private fun payment(tags: Map<String, String>): Words? {
        val ways = tags.filterKeys { it.startsWith("payment:") }.mapKeys { it.key.removePrefix("payment:") }
        if (ways.isEmpty()) return null
        if (ways["cash"] == "only") return CASH_ONLY
        val others = ways.filterKeys { it !in CASH_WAYS }
        if (others.values.any { it == "yes" }) return ELECTRONIC
        if (ways["cash"] == "yes" && others.isNotEmpty() && others.values.all { it == "no" }) return CASH_ONLY
        return null
    }

    /** What the place is: 「ラーメンの店」「カフェ」; null for what the tags don't tell. */
    private fun what(tags: Map<String, String>, l: AppLanguage): String? {
        val cuisine = CuisineKind.allOf(tags).firstOrNull()
        return when {
            tags["amenity"] == "restaurant" || tags["amenity"] == "food_court" ->
                cuisine?.let { CUISINE_PLACE.of(l).replace("{c}", it.words.of(l)) } ?: RESTAURANT.of(l)
            tags["amenity"] == "fast_food" ->
                cuisine?.let { CUISINE_PLACE.of(l).replace("{c}", it.words.of(l)) } ?: FAST_FOOD.of(l)
            tags["amenity"] == "cafe" -> CAFE.of(l)
            tags["amenity"] == "ice_cream" -> ICE_CREAM.of(l)
            tags["amenity"] == "pharmacy" -> PHARMACY.of(l)
            else -> SHOPS[tags["shop"]]?.of(l)
        }
    }

    private fun time(t: LocalTime, l: AppLanguage): String =
        if (t.minute == 0) HOUR.of(l).replace("{h}", t.hour.toString()) else HOUR_MINUTE.of(l).replace("{h}", t.hour.toString()).replace("{m}", "%02d".format(t.minute))

    private val CASH_WAYS = setOf("cash", "coins", "notes")

    private val INTRO = Words("{p}は、{w}です。", "{p} is {w}.", "{p}是{w}。", "{p}은(는) {w}입니다.")
    private val CUISINE_PLACE = Words("{c}の店", "a {c} place", "{c}店", "{c} 가게")
    private val RESTAURANT = Words("飲食店", "a restaurant", "餐厅", "음식점")
    private val FAST_FOOD = Words("ファストフードの店", "a fast-food place", "快餐店", "패스트푸드점")
    private val CAFE = Words("カフェ", "a café", "咖啡馆", "카페")
    private val ICE_CREAM = Words("アイスクリームの店", "an ice-cream shop", "冰淇淋店", "아이스크림 가게")
    private val PHARMACY = Words("薬局", "a pharmacy", "药店", "약국")
    private val SHOPS = mapOf(
        "bakery" to Words("パン屋", "a bakery", "面包店", "빵집"),
        "confectionery" to Words("菓子の店", "a sweet shop", "糕点店", "과자 가게"),
        "pastry" to Words("菓子の店", "a pastry shop", "糕点店", "제과점"),
        "supermarket" to Words("スーパー", "a supermarket", "超市", "슈퍼마켓"),
        "drugstore" to Words("ドラッグストア", "a drugstore", "药妆店", "드러그스토어"),
        "chemist" to Words("ドラッグストア", "a drugstore", "药妆店", "드러그스토어"),
        "convenience" to Words("コンビニ", "a convenience store", "便利店", "편의점"),
    )

    private val CLOSES = Words("閉まるのは {t}です。", "It closes at {t}.", "{t}关门。", "{t}에 문을 닫습니다.")
    private val HOUR = Words("{h} 時", "{h}:00", "{h}点", "{h}시")
    private val HOUR_MINUTE = Words("{h} 時 {m} 分", "{h}:{m}", "{h}点{m}分", "{h}시 {m}분")
    private val CASH_ONLY = Words("支払いは現金だけです。", "It takes cash only.", "只收现金。", "현금만 받습니다.")
    private val ELECTRONIC = Words("カードや電子決済が使えます。", "Cards or electronic payment are taken.", "可以用银行卡或电子支付。", "카드나 전자 결제를 쓸 수 있습니다.")
    private val NO_SMOKING = Words("禁煙です。", "It's non-smoking.", "店内禁烟。", "금연입니다.")
    private val SMOKING_APART = Words("喫煙の席は分かれています。", "Smoking seats are kept apart.", "吸烟区是分开的。", "흡연석은 따로 있습니다.")
    private val SMOKING = Words("たばこが吸えます。", "Smoking is allowed.", "可以吸烟。", "흡연할 수 있습니다.")
    private val SMOKING_OUTSIDE = Words("たばこは外で吸えます。", "Smoking is outside.", "可以在外面吸烟。", "흡연은 밖에서 할 수 있습니다.")
    private val WHEELCHAIR = Words("車いすで入れます。", "It's wheelchair accessible.", "轮椅可以进入。", "휠체어로 들어갈 수 있습니다.")
    private val WHEELCHAIR_LIMITED = Words("車いすで入れるのは一部です。", "It's partly wheelchair accessible.", "轮椅只能进入部分区域。", "휠체어로는 일부만 들어갈 수 있습니다.")
    private val WHEELCHAIR_NO = Words("車いすでは入れません。", "It isn't wheelchair accessible.", "轮椅无法进入。", "휠체어로는 들어갈 수 없습니다.")
    private val TAKEAWAY = Words("持ち帰りもできます。", "Takeaway is available.", "可以外带。", "포장도 됩니다.")
    private val TAKEAWAY_ONLY = Words("持ち帰りだけです。", "It's takeaway only.", "只能外带。", "포장만 됩니다.")
    private val TOILETS = Words("トイレがあります。", "There are toilets.", "有厕所。", "화장실이 있습니다.")
    private val TOILETS_WHEELCHAIR = Words("車いすで使えるトイレがあります。", "There's a wheelchair-accessible toilet.", "有无障碍厕所。", "휠체어용 화장실이 있습니다.")
}
