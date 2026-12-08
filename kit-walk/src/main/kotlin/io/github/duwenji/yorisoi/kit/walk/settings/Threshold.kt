package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.text.Words
import io.github.duwenji.yorisoi.core.text.localized

/**
 * Tunable limits for the companion's safety and amenity remarks, shown in the settings grouped by
 * [group]. [default] is what the app uses unless the user changes it; values are clamped to
 * [min]..[max] when read.
 */
enum class Threshold(
    private val groupWords: Words,
    private val labelWords: Words,
    private val unitWords: Words,
    val default: Int,
    val min: Int,
    val max: Int,
) {
    WEATHER_LOOKAHEAD_MIN(
        Words("天気の急変", "Sudden weather changes", "天气突变", "날씨 급변"),
        Words("何分先までの予報で知らせるか", "Forecast looked ahead", "提前多少分钟的预报来通知", "몇 분 앞까지의 예보로 알릴지"),
        Words("分", "min", "分钟", "분"),
        60, 15, 120,
    ),
    WEATHER_REPEAT_MIN(
        Words("天気の急変", "Sudden weather changes", "天气突变", "날씨 급변"),
        Words("同じ種類の予告の間隔", "Between notices of one kind", "同类预告的间隔", "같은 종류 예고의 간격"),
        Words("分", "min", "分钟", "분"),
        60, 10, 240,
    ),
    HEAVY_RAIN_MM_PER_H(
        Words("天気の急変", "Sudden weather changes", "天气突变", "날씨 급변"),
        Words("「強い雨」とする雨量", "Rain counted as “heavy”", "视为“大雨”的雨量", "“강한 비”로 볼 강수량"),
        Words("mm/h", "mm/h", "mm/h", "mm/h"),
        8, 1, 50,
    ),

    SUNSET_NOTICE_MIN(
        Words("日の入り", "Sunset", "日落", "해넘이"),
        Words("何分前から知らせるか", "Told from this long before", "提前多少分钟开始通知", "몇 분 전부터 알릴지"),
        Words("分", "min", "分钟", "분"),
        30, 5, 120,
    ),
    SUNSET_LATEST_MIN(
        Words("日の入り", "Sunset", "日落", "해넘이"),
        Words("何分前を過ぎたら知らせないか", "Not told later than this before", "晚于提前多少分钟就不再通知", "몇 분 전을 지나면 알리지 않을지"),
        Words("分", "min", "分钟", "분"),
        5, 0, 60,
    ),

    TOILET_AFTER_MIN(
        Words("トイレの案内", "Toilets", "厕所提示", "화장실 안내"),
        Words("歩き始めてから", "After starting to walk", "开始走路后", "걷기 시작한 뒤"),
        Words("分", "min", "分钟", "분"),
        20, 0, 180,
    ),
    TOILET_RADIUS_M(
        Words("トイレの案内", "Toilets", "厕所提示", "화장실 안내"),
        Words("案内する距離", "Distance told about", "提示的距离", "안내할 거리"),
        Words("m", "m", "m", "m"),
        100, 20, 500,
    ),
    TOILET_REPEAT_MIN(
        Words("トイレの案内", "Toilets", "厕所提示", "화장실 안내"),
        Words("次の案内までの間隔", "Until the next notice", "到下一次提示的间隔", "다음 안내까지의 간격"),
        Words("分", "min", "分钟", "분"),
        45, 5, 240,
    ),

    DRINK_AFTER_MIN(
        Words("水分補給の案内（暑い日）", "Drinks (hot days)", "补充水分提示（炎热天）", "수분 보충 안내(더운 날)"),
        Words("歩き始めてから", "After starting to walk", "开始走路后", "걷기 시작한 뒤"),
        Words("分", "min", "分钟", "분"),
        15, 0, 180,
    ),
    DRINK_HOT_C(
        Words("水分補給の案内（暑い日）", "Drinks (hot days)", "补充水分提示（炎热天）", "수분 보충 안내(더운 날)"),
        Words("暑いとする気温", "Temperature counted as hot", "视为炎热的气温", "덥다고 볼 기온"),
        Words("℃", "℃", "℃", "℃"),
        25, 15, 40,
    ),
    DRINK_RADIUS_M(
        Words("水分補給の案内（暑い日）", "Drinks (hot days)", "补充水分提示（炎热天）", "수분 보충 안내(더운 날)"),
        Words("案内する距離", "Distance told about", "提示的距离", "안내할 거리"),
        Words("m", "m", "m", "m"),
        80, 20, 500,
    ),
    DRINK_REPEAT_MIN(
        Words("水分補給の案内（暑い日）", "Drinks (hot days)", "补充水分提示（炎热天）", "수분 보충 안내(더운 날)"),
        Words("次の案内までの間隔", "Until the next notice", "到下一次提示的间隔", "다음 안내까지의 간격"),
        Words("分", "min", "分钟", "분"),
        30, 5, 240,
    ),

    SEAT_AFTER_MIN(
        Words("ひと休みの案内（ベンチ・休憩所）", "A rest (benches, rest areas)", "休息提示（长椅、休息处）", "잠깐 쉬기 안내(벤치·쉼터)"),
        Words("歩き始めてから", "After starting to walk", "开始走路后", "걷기 시작한 뒤"),
        Words("分", "min", "分钟", "분"),
        40, 0, 240,
    ),
    SEAT_RADIUS_M(
        Words("ひと休みの案内（ベンチ・休憩所）", "A rest (benches, rest areas)", "休息提示（长椅、休息处）", "잠깐 쉬기 안내(벤치·쉼터)"),
        Words("案内する距離", "Distance told about", "提示的距离", "안내할 거리"),
        Words("m", "m", "m", "m"),
        60, 10, 300,
    ),
    SEAT_REPEAT_MIN(
        Words("ひと休みの案内（ベンチ・休憩所）", "A rest (benches, rest areas)", "休息提示（长椅、休息处）", "잠깐 쉬기 안내(벤치·쉼터)"),
        Words("次の案内までの間隔", "Until the next notice", "到下一次提示的间隔", "다음 안내까지의 간격"),
        Words("分", "min", "分钟", "분"),
        40, 5, 240,
    ),

    SHELTER_RADIUS_M(
        Words("雨宿りの案内（雨・雪のとき）", "Shelter (rain, snow)", "避雨提示（下雨、下雪时）", "비 피할 곳 안내(비·눈 올 때)"),
        Words("案内する距離", "Distance told about", "提示的距离", "안내할 거리"),
        Words("m", "m", "m", "m"),
        150, 20, 500,
    ),
    SHELTER_REPEAT_MIN(
        Words("雨宿りの案内（雨・雪のとき）", "Shelter (rain, snow)", "避雨提示（下雨、下雪时）", "비 피할 곳 안내(비·눈 올 때)"),
        Words("次の案内までの間隔", "Until the next notice", "到下一次提示的间隔", "다음 안내까지의 간격"),
        Words("分", "min", "分钟", "분"),
        20, 5, 240,
    );

    /** The group in the app's language (platform REQ-LANGUAGES F-4); also what the settings group by. */
    val group: String get() = groupWords.text
    val label: String get() = labelWords.text
    val unit: String get() = unitWords.text

    fun isValid(value: Int) = value in min..max
}

/** The user's overrides; anything not set uses [Threshold.default]. */
data class Thresholds(val values: Map<Threshold, Int> = emptyMap()) {
    operator fun get(t: Threshold): Int = (values[t] ?: t.default).coerceIn(t.min, t.max)

    /** In milliseconds, for thresholds measured in minutes. */
    fun ms(t: Threshold): Long = get(t) * 60_000L

    fun with(t: Threshold, value: Int) = copy(values = values + (t to value))

    /** Combinations under which a remark can never be made, as messages for the settings screen. */
    fun conflicts(): List<String> = buildList {
        if (get(Threshold.SUNSET_LATEST_MIN) > get(Threshold.SUNSET_NOTICE_MIN)) {
            add(
                localized(
                    "日の入り: 「何分前を過ぎたら知らせないか」を「何分前から知らせるか」以下にしてください（今のままでは知らせません）",
                    "Sunset: make “Not told later than this before” no more than “Told from this long before” (as it is, it's never told)",
                    "日落：请将“晚于提前多少分钟就不再通知”设为不超过“提前多少分钟开始通知”（照现在的设置不会通知）",
                    "해넘이: “몇 분 전을 지나면 알리지 않을지”를 “몇 분 전부터 알릴지” 이하로 해 주세요(지금 그대로는 알리지 않습니다)",
                ),
            )
        }
    }
}
