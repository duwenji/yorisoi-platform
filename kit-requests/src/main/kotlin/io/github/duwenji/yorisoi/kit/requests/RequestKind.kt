package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.Words

/**
 * What can be asked for (REQ-REQUESTS「要望の種類」). [code] is the spelling in the AI's answer (段 2); [facilities] are the
 * names of kit-geo's `FacilityKind` searched in the tiles' base layer; [errand] are the OSM tags (a key and its values,
 * any of them) that tell the named places of the errand layer (F-4) of this kind, empty for kinds made of facilities only.
 * The tiles' batch and kit-geo's Overpass search read the same lists.
 */
enum class RequestKind(
    val code: String,
    private val words: Words,
    val facilities: Set<String> = emptySet(),
    val errand: Map<String, Set<String>> = emptyMap(),
) {
    MEAL("meal", Words("食事", "meals", "餐厅", "식사"), errand = mapOf("amenity" to setOf("restaurant", "fast_food", "food_court"))),
    CAFE(
        "cafe", Words("カフェ・甘味", "cafés and sweets", "咖啡馆和甜品", "카페·디저트"),
        errand = mapOf("amenity" to setOf("cafe", "ice_cream"), "shop" to setOf("confectionery", "pastry", "bakery")),
    ),
    CONVENIENCE("convenience", Words("コンビニ", "convenience stores", "便利店", "편의점"), setOf("CONVENIENCE_STORE")),
    TOILETS("toilets", Words("トイレ", "toilets", "厕所", "화장실"), setOf("TOILETS")),
    DRINK("drink", Words("飲み物", "drinks", "饮品", "음료"), setOf("DRINKING_WATER", "VENDING_MACHINE", "CONVENIENCE_STORE")),
    REST("rest", Words("休憩", "places to rest", "休息处", "쉴 곳"), setOf("BENCH", "SHELTER"), mapOf("amenity" to setOf("cafe"))),
    STATION("station", Words("駅", "stations", "车站", "역"), errand = mapOf("railway" to setOf("station"), "public_transport" to setOf("station"))),
    GROCERIES(
        "groceries", Words("食料品・日用品", "groceries and daily goods", "食品和日用品", "식료품·생활용품"),
        errand = mapOf("shop" to setOf("supermarket", "drugstore", "chemist"), "amenity" to setOf("pharmacy")),
    ),
    SHOPPING("shopping", Words("買い物", "shops", "购物", "쇼핑"), errand = mapOf("shop" to SHOPPING_SHOPS)),
    TOURIST_INFO("tourist_info", Words("観光案内所", "tourist information", "旅游咨询处", "관광안내소"), setOf("TOURIST_INFO")),
    LOCKER("locker", Words("コインロッカー", "luggage lockers", "储物柜", "물품보관함"), setOf("LUGGAGE_LOCKER")),
    BIKE_SHOP("bike_shop", Words("自転車店", "bicycle shops", "自行车店", "자전거 가게"), setOf("BICYCLE_SHOP")),
    PUMP("pump", Words("空気入れ", "air pumps", "打气筒", "공기 주입기"), setOf("BICYCLE_PUMP")),
    BIKE_PARKING("bike_parking", Words("駐輪場", "bicycle parking", "自行车停车场", "자전거 주차장"), setOf("BICYCLE_PARKING")),
    ;

    /** The kind's name in the app's language (the buttons and the fixed lines). */
    val label: String get() = words.text

    internal val labelWords: Words get() = words

    /** Whether its places keep opening hours to tell (F-6): not a station, which is there whenever trains run. */
    val hasHours: Boolean get() = this != STATION

    /** Whether this kind looks in the errand layer of the tiles (F-4, D-6); fetched only when such a request is made. */
    val needsErrandLayer: Boolean get() = errand.isNotEmpty()

    /** Whether a place with these OSM [tags] is a named place of the errand layer of this kind. */
    fun matches(tags: Map<String, String>): Boolean =
        !tags["name"].isNullOrBlank() && errand.any { (key, values) -> tags[key] in values }

    companion object {
        /** The kind spelled [code] in the AI's answer, or null for one this app doesn't know (F-1). */
        fun of(code: String?): RequestKind? = entries.firstOrNull { it.code == code }

        /** SanpoGuide's buttons, in this order (F-2). */
        val WALK: List<RequestKind> = listOf(MEAL, CAFE, CONVENIENCE, TOILETS, DRINK, REST, STATION)

        /** TabiGuide's buttons: a walker's, and where to ask and leave the luggage. */
        val TRAVEL: List<RequestKind> = WALK + listOf(TOURIST_INFO, LOCKER)

        /** CycleGuide's buttons. */
        val CYCLE: List<RequestKind> = listOf(MEAL, CAFE, CONVENIENCE, TOILETS, DRINK, BIKE_SHOP, PUMP, BIKE_PARKING)

        /** What an app can be asked for in words (段 2, F-14's「できること」): its [buttons], then the kinds asked for only in words. */
        fun inWords(buttons: List<RequestKind>): List<RequestKind> = (buttons + listOf(GROCERIES, SHOPPING)).distinct()
    }
}

/** The channel format's shop kinds food_shop, crafts and shop (API-CHANNEL-PACKAGE「店の種類」), and large stores. */
private val SHOPPING_SHOPS = setOf(
    "deli", "tea", "coffee", "alcohol", "wine", "seafood", "butcher", "greengrocer", "cheese", "spices", "tofu", "rice",
    "craft", "gift", "antiques", "art",
    "books", "second_hand", "stationery", "fabric", "clothes", "shoes", "bag", "jewelry", "leather", "musical_instrument",
    "music", "toys", "florist", "kitchen", "interior_decoration",
    "department_store", "mall",
)
