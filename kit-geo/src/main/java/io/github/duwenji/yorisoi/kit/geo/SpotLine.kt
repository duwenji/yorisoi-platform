package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.core.format.SpotKind
import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages

/** A spot by its name and kind alone, for one with nothing else to tell ([SpotGrounds], platform TALK-QUALITY P-4). */
object SpotLine {
    /**
     * The whole narration of such a spot: 「〇〇寺です。」, with its kind when the Japanese name doesn't say it
     * (「〇〇、カフェです。」). No distance nor direction, as it is said after a heads-up and from a vehicle too.
     */
    fun plain(name: String, category: String, language: AppLanguage = Languages.current): String = when (language) {
        AppLanguage.JA -> when {
            category in GENERAL || saysKind(name, category) -> "${name}です。"
            // The map's name of a station is often without it.
            category == SpotKind.STATION.category -> "${name}${category}です。"
            else -> "${name}、${category}です。"
        }
        AppLanguage.EN -> "This is $name."
        AppLanguage.ZH_HANS -> "这里是${name}。"
        AppLanguage.KO -> "여기는 ${name}입니다."
    }

    /** Whether the Japanese [name] already says it is a [category]: 「正圓寺」 is a temple by its name. */
    fun saysKind(name: String, category: String): Boolean =
        category in name || ENDINGS[category].orEmpty().any { name.endsWith(it) }

    /** Kinds too general to be worth saying. */
    private val GENERAL = setOf(SpotKind.OTHER, SpotKind.ATTRACTION.category, SpotKind.NATURE.category, SpotKind.WATER.category)

    /** The name endings that already say each kind. */
    private val ENDINGS: Map<String, List<String>> = mapOf(
        SpotKind.TEMPLE to listOf("寺", "院", "堂", "庵", "坊", "不動", "観音", "地蔵", "大師"),
        SpotKind.SHRINE to listOf("社", "宮", "稲荷", "神明", "権現", "天神", "八幡"),
        SpotKind.CHURCH to listOf("教会", "会堂"),
        SpotKind.HISTORIC to listOf("跡", "碑", "塚", "墓", "像", "門", "城"),
        SpotKind.MUSEUM to listOf("館", "ミュージアム", "資料室"),
        SpotKind.PARK to listOf("園", "広場", "緑地", "緑道", "遊園"),
        SpotKind.GARDEN to listOf("園", "庭"),
        SpotKind.VIEWPOINT to listOf("台", "展望"),
        SpotKind.LIBRARY to listOf("館", "室"),
        SpotKind.THEATRE to listOf("場", "座", "亭", "ホール"),
        SpotKind.GALLERY to listOf("館", "ギャラリー"),
    ).mapKeys { it.key.category }
}
