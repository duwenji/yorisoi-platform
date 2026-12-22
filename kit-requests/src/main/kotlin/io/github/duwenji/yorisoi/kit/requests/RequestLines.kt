package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.core.text.Words
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The fixed lines that say the candidates (F-17, F-18). No AI: every name, distance and hour comes from the map data
 * (D-3). Names go out as they are; the app reads them through PLACE-READINGS before speaking (F-22).
 */
object RequestLines {
    /**
     * The line for the first [Candidates.SPOKEN] of [candidates]: 「食事の候補です。1 番、〇〇、ラーメン、西へ 200 メートル。…
     * 地図に出しました。」 [direction] gives the way to a candidate, phrased to go before the distance (「西へ」「右手」);
     * null leaves it out. [widenedFrom] is the range first searched when the candidates come from the second, wider
     * search (F-3).
     */
    fun found(
        request: Request,
        candidates: List<Candidate>,
        direction: (Candidate) -> Words? = { c -> c.place.bearingDeg?.let(::compass) },
        widenedFrom: Int? = null,
        language: AppLanguage = Languages.current,
    ): String {
        val l = language
        val kind = request.kind.labelWords.of(l)
        val parts = mutableListOf<String>()
        if (widenedFrom != null) parts += WIDENED.of(l).replace("{d}", distance(request.rangeM.toDouble(), l))
        parts += INTRO.of(l).replace("{k}", kind)
        candidates.take(Candidates.SPOKEN).forEach { c -> parts += item(c, request, direction(c), l) }
        request.unsupported.takeIf { it.isNotEmpty() }?.let { words ->
            parts += UNSUPPORTED.of(l).replace("{w}", words.joinToString(SEP_WORDS.of(l)))
        }
        parts += ON_MAP.of(l)
        return parts.joinToString(SEP_SENTENCE.of(l))
    }

    /** The line when nothing was found even over the wider range, [request] being the wider one (F-18). */
    fun none(request: Request, language: AppLanguage = Languages.current): String =
        NONE.of(language).replace("{k}", request.kind.labelWords.of(language)).replace("{d}", distance(request.rangeM.toDouble(), language))

    /** The line when the places couldn't be searched: no network, and no tiles kept; or where the user is isn't known. */
    fun failed(request: Request, language: AppLanguage = Languages.current): String =
        FAILED.of(language).replace("{k}", request.kind.labelWords.of(language))

    /**
     * The line when the words asked for nothing a map can answer (F-14): what can be asked for, [kinds] being the app's
     * ([RequestKind.inWords]).「地図で探せるのは、食事、カフェ・甘味、…です。」
     */
    fun canDo(kinds: List<RequestKind>, language: AppLanguage = Languages.current): String =
        CAN_DO.of(language).replace("{k}", kinds.joinToString(SEP_ITEM.of(language)) { it.labelWords.of(language) })

    /** The line when the AI's answer couldn't be read even the second time (F-13): the kinds' buttons are shown instead. */
    fun misread(language: AppLanguage = Languages.current): String = MISREAD.of(language)

    /**
     * The first turn on the way to a place picked (段 3, F-29): 「〇〇へ道を出しました。北西へ 300 メートル、歩いて 4 分ほどです。」
     * No time under 100 m. [name] goes out as it is (F-36).
     */
    fun destinationStarted(name: String, leftM: Double, bearingDeg: Double, mover: Mover, language: AppLanguage = Languages.current): String {
        val l = language
        val where = WHERE.of(l).replace("{w}", compass(bearingDeg).of(l)).replace("{d}", distance(leftM, l)).trim()
        val parts = mutableListOf(where)
        if (leftM >= 100) {
            val minutes = ceil(leftM / mover.metersPerMinute).toInt().coerceAtLeast(1)
            parts += (if (mover == Mover.CYCLE) BY_BIKE else ON_FOOT).of(l).replace("{n}", minutes.toString())
        }
        return WAY_STARTED.of(l).replace("{p}", name) + SEP_SENTENCE.of(l) + parts.joinToString(SEP_ITEM.of(l)) + END.of(l)
    }

    /** The third turn, near the place (F-31): 「〇〇まで、あと 100 メートルです。北の方向です。」 */
    fun destinationNear(name: String, leftM: Double, bearingDeg: Double, language: AppLanguage = Languages.current): String =
        WAY_NEAR.of(language).replace("{p}", name).replace("{d}", distance(leftM, language))
            .replace("{w}", SIDE[side(bearingDeg)].of(language))

    /** The last turn (F-32): 「〇〇に着きました。」, then [facts], what helps once there (DestinationFacts.arrival). */
    fun destinationArrived(name: String, facts: List<String> = emptyList(), language: AppLanguage = Languages.current): String =
        (listOf(WAY_ARRIVED.of(language).replace("{p}", name)) + facts).joinToString(SEP_SENTENCES.of(language))

    /** After straying from the way (F-33): 「〇〇は、東へ 200 メートルです。」 */
    fun destinationRerouted(name: String, distanceM: Double, bearingDeg: Double, language: AppLanguage = Languages.current): String =
        WAY_REROUTED.of(language).replace("{p}", name)
            .replace("{wd}", WHERE.of(language).replace("{w}", compass(bearingDeg).of(language)).replace("{d}", distance(distanceM, language)).trim())

    /** After going the other way (F-34): 「〇〇への道を消しました。」 */
    fun destinationLeft(name: String, language: AppLanguage = Languages.current): String = WAY_LEFT.of(language).replace("{p}", name)

    private fun side(bearingDeg: Double): Int = (((bearingDeg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8

    /** One of the eight directions, phrased to go before the distance: 「西へ」. */
    fun compass(bearingDeg: Double): Words = COMPASS[(((bearingDeg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8]

    /**
     * A distance as it is said: 10 m steps under 100 m, 50 m steps under 1 km (GPS isn't accurate enough for more),
     * then kilometres to one decimal.
     */
    fun distance(meters: Double, language: AppLanguage = Languages.current): String = when {
        meters < 95 -> METERS.of(language).replace("{n}", ((meters / 10).roundToInt() * 10).coerceAtLeast(10).toString())
        meters < 975 -> METERS.of(language).replace("{n}", ((meters / 50).roundToInt() * 50).toString())
        else -> KILOMETERS.of(language).replace("{n}", ((meters / 100).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() })
    }

    private fun item(c: Candidate, request: Request, way: Words?, l: AppLanguage): String {
        val name = c.place.name?.takeIf { it.isNotBlank() }?.let { stationNamed(it, c.place.tags, l) } ?: c.place.label?.of(l) ?: ""
        // The cuisine asked for, which the place has (F-7); else the first it lists.
        val asked = request.conditions.filterIsInstance<RequestCondition.Cuisine>().map { it.cuisine }
        val cuisines = CuisineKind.allOf(c.place.tags)
        val cuisine = (cuisines.firstOrNull { it in asked } ?: cuisines.firstOrNull())?.words?.of(l)
        val where = WHERE.of(l).replace("{w}", way?.of(l).orEmpty()).replace("{d}", distance(c.place.distanceM, l)).trim()
        val hours = UNKNOWN_HOURS.of(l).takeIf { c.open == OpenState.UNKNOWN }
        return NUMBER.of(l).replace("{n}", c.number.toString()) +
            listOfNotNull(name.takeIf { it.isNotEmpty() }, cuisine, where, hours).joinToString(SEP_ITEM.of(l))
    }

    /**
     * A railway station's name as it is said: OSM names a station in Japan without 「駅」 (「浅草」), which alone is
     * heard as the town; in Japanese and Chinese the word is added. Other names, and a ferry's pier, are left as they are.
     */
    private fun stationNamed(name: String, tags: Map<String, String>, l: AppLanguage): String {
        if (tags["railway"] != "station") return name
        val suffix = when (l) {
            AppLanguage.JA -> "駅"
            AppLanguage.ZH_HANS -> "站"
            else -> return name
        }
        return if (name.endsWith(suffix) || name.endsWith("駅")) name else name + suffix
    }

    private val INTRO = Words("{k}の候補です", "Here are {k} nearby", "附近的{k}如下", "근처의 {k} 후보입니다")
    private val WIDENED = Words(
        "近くになかったので、{d}まで広げて探しました", "Nothing close by, so I looked within {d}", "附近没有，已扩大到{d}范围内搜索",
        "근처에 없어서 {d}까지 넓혀서 찾았습니다",
    )
    private val NUMBER = Words("{n} 番、", "Number {n}, ", "{n}号，", "{n}번, ")
    private val WHERE = Words("{w} {d}", "{d} {w}", "{w}{d}", "{w} {d}")
    private val UNKNOWN_HOURS = Words("営業時間は分かりません", "hours unknown", "营业时间不明", "영업시간 정보 없음")
    private val UNSUPPORTED = Words("「{w}」かどうかは分かりません", "I can't tell whether they're \"{w}\"", "无法得知是否「{w}」", "'{w}' 여부는 알 수 없습니다")
    private val ON_MAP = Words("地図に出しました。", "They're on the map.", "已显示在地图上。", "지도에 표시했습니다.")
    private val NONE = Words(
        "近くに{k}の候補は見つかりませんでした。{d}まで広げて探しました。", "No {k} found nearby, even within {d}.",
        "附近没有找到{k}，已扩大到{d}范围内搜索。", "근처에서 {k} 후보를 찾지 못했습니다. {d}까지 넓혀서 찾아봤습니다.",
    )
    private val FAILED = Words(
        "{k}の候補を探せませんでした。通信か現在地を確かめてください。", "I couldn't look for {k}. Please check the connection and your location.",
        "无法搜索{k}。请检查网络和当前位置。", "{k} 후보를 찾을 수 없었습니다. 통신과 현재 위치를 확인해 주세요.",
    )
    private val CAN_DO = Words(
        "地図で探せるのは、{k}です。", "I can look on the map for {k}.", "可以在地图上查找：{k}。", "지도에서 찾을 수 있는 것은 {k}입니다.",
    )
    private val MISREAD = Words(
        "うまく受け取れませんでした。種類から選んでください。", "I couldn't take that in. Please pick what to look for.",
        "没能理解您的要求。请从种类中选择。", "요청을 제대로 받지 못했습니다. 종류에서 골라 주세요.",
    )
    private val WAY_STARTED = Words("{p}へ道を出しました", "I've drawn the way to {p}", "已显示去{p}的路线", "{p}까지 길을 표시했습니다")
    private val ON_FOOT = Words("歩いて {n} 分ほど", "about {n} min on foot", "步行约 {n} 分钟", "걸어서 약 {n}분")
    private val BY_BIKE = Words("自転車で {n} 分ほど", "about {n} min by bike", "骑车约 {n} 分钟", "자전거로 약 {n}분")
    private val END = Words("です。", ".", "。", "입니다.")
    private val WAY_NEAR = Words("{p}まで、あと {d}です。{w}の方向です。", "{p} is {d} ahead, to the {w}.", "离{p}还有{d}，在{w}方向。", "{p}까지 {d} 남았습니다. {w} 방향입니다.")
    private val WAY_ARRIVED = Words("{p}に着きました。", "Here's {p}.", "到了{p}。", "{p}에 도착했습니다.")
    private val WAY_REROUTED = Words("{p}は、{wd}です。", "{p} is {wd}.", "{p}在{wd}。", "{p}은(는) {wd}입니다.")
    private val WAY_LEFT = Words("{p}への道を消しました。", "I've taken off the way to {p}.", "已取消去{p}的路线。", "{p}까지의 길 안내를 지웠습니다.")
    private val SIDE = listOf(
        Words("北", "north", "北", "북"), Words("北東", "northeast", "东北", "북동"), Words("東", "east", "东", "동"),
        Words("南東", "southeast", "东南", "남동"), Words("南", "south", "南", "남"), Words("南西", "southwest", "西南", "남서"),
        Words("西", "west", "西", "서"), Words("北西", "northwest", "西北", "북서"),
    )
    private val METERS = Words("{n} メートル", "{n} meters", "{n}米", "{n}미터")
    private val KILOMETERS = Words("{n} キロ", "{n} kilometers", "{n}公里", "{n}킬로미터")
    private val SEP_SENTENCE = Words("。", ". ", "。", ". ")
    private val SEP_ITEM = Words("、", ", ", "，", ", ")
    private val SEP_SENTENCES = Words("", " ", "", " ")
    private val SEP_WORDS = Words("・", ", ", "、", ", ")

    private val COMPASS = listOf(
        Words("北へ", "to the north", "往北", "북쪽으로"), Words("北東へ", "to the northeast", "往东北", "북동쪽으로"),
        Words("東へ", "to the east", "往东", "동쪽으로"), Words("南東へ", "to the southeast", "往东南", "남동쪽으로"),
        Words("南へ", "to the south", "往南", "남쪽으로"), Words("南西へ", "to the southwest", "往西南", "남서쪽으로"),
        Words("西へ", "to the west", "往西", "서쪽으로"), Words("北西へ", "to the northwest", "往西北", "북서쪽으로"),
    )
}
