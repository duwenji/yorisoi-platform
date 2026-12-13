package io.github.duwenji.yorisoi.core.format

import io.github.duwenji.yorisoi.core.text.Words

/** `channel.json` of a channel package (API-CHANNEL-PACKAGE). Only the values the format allows can be held. */
data class StationManifest(
    val format: Int,
    val id: String,
    val version: Int,
    /** The publisher's account id (`sg1…`); null for the app's built-in channels. */
    val publisher: String?,
    val name: String,
    val summary: String,
    val lang: String,
    /** Read out as is when the user switches to this channel mid-walk. */
    val greeting: String,
    val talkLevel: TalkLevel,
    /** The walk events this channel talks on. Weather turns, sunset and amenities are not here: they always speak. */
    val events: Set<TalkEventKind>,
    val prefer: List<SpotKind>,
    val skip: List<SpotKind>,
    /**
     * Spots not to bring up, by their OSM element (`spots.skip` objects; REQ-CHANNEL-CONTROLS D-3〜D-5): as a kind in
     * [skip] is, they're shown on the map but not talked of. Matched as a spot cue is (by id, or by [SpotRef.name]).
     */
    val skipSpots: List<SpotRef> = emptyList(),
    val guideLength: GuideLength,
    val moodTone: Boolean,
    val sound: SoundChoice,
    /** Calendar kinds to bring up first, and ones not to bring up (`calendar.prefer`・`calendar.skip`; REQ-KOYOMI F-21, F-22). */
    val calendarPrefer: List<CalendarKind> = emptyList(),
    val calendarSkip: List<CalendarKind> = emptyList(),
    /** API-CHANNEL-PACKAGE: what the channel is for. */
    val activities: Set<Activity> = setOf(Activity.WALK),
    val genres: Set<Genre> = emptySet(),
    /** API-CHANNEL-PACKAGE: what an app must implement for this channel to make sense. */
    val requires: Set<Feature> = emptySet(),
    /** platform AGENT A-6: whether the preparer is used, and within what; [ChannelAgent.OFF] when left out. */
    val agent: ChannelAgent = ChannelAgent.OFF,
    /** `guide.refs` (REQ-SPOT-REFERENCES D-7・F-19): whether the 参考の文章 are used; true when left out. */
    val guideRefs: Boolean = true,
    /**
     * `narrator.styles` (REQ-NARRATOR-STYLE F-3・F-4): the narrator styles the channel allows; null when
     * left out (every style), empty for none. Never holds [NarratorStyle.DEFAULT].
     */
    val narratorStyles: Set<NarratorStyle>? = null,
    /**
     * Values read with [Strictness.APP] that this core-format doesn't know, where they'd restrict
     * the channel (API-CHANNEL-PACKAGE「アプリでの知らない値」). An app doesn't use such a channel
     * ([Compatibility]); empty with [Strictness.REVIEW], which turns such values away instead.
     */
    val unknownRestrictions: List<String> = emptyList(),
    /** The languages the channel offers (REQ-LANGUAGES F-16), [lang] first; `[lang]` when `langs` is left out. */
    val langs: List<String> = listOf(lang),
    /** [name], [summary] and [greeting] in each of [langs] (F-17); the plain fields are the [lang] ones. */
    val names: Map<String, String> = mapOf(lang to name),
    val summaries: Map<String, String> = mapOf(lang to summary),
    val greetings: Map<String, String> = mapOf(lang to greeting),
) {
    /** The name in [tag], else in [lang] (a name is shown whatever the language, REQ-LANGUAGES D-8). */
    fun name(tag: String): String = names[tag] ?: name

    /** The summary in [tag], else in [lang]. */
    fun summary(tag: String): String = summaries[tag] ?: summary

    /** The greeting in [tag], or null: a line read out as is isn't read in another language than the app's (D-8). */
    fun greeting(tag: String): String? = greetings[tag]

    /** Whether the channel allows [style]; [NarratorStyle.DEFAULT] always (REQ-NARRATOR-STYLE D-3). */
    fun allows(style: NarratorStyle): Boolean = style == NarratorStyle.DEFAULT || narratorStyles == null || style in narratorStyles

    /** The style to speak with when the user chose [chosen]: it, if the channel allows it, else [NarratorStyle.DEFAULT] (D-3・F-9). */
    fun styleFor(chosen: NarratorStyle): NarratorStyle = if (allows(chosen)) chosen else NarratorStyle.DEFAULT
}

/**
 * The narrator's styles (REQ-NARRATOR-STYLE F-1): a seasoning on the channel's narrator, chosen by the
 * user. [DEFAULT] adds nothing and isn't written in `narrator.styles`.
 */
enum class NarratorStyle(override val json: String) : JsonValue {
    DEFAULT("default"), HUMOR("humor"), SCHOLAR("scholar"), GENTLE("gentle");

    companion object {
        /** The style spelled [json], or [DEFAULT] for one this version doesn't know (a setting kept by a newer app). */
        fun of(json: String?): NarratorStyle = entries.firstOrNull { it.json == json } ?: DEFAULT
    }
}

/**
 * One OSM spot, matched as a spot cue is (API-CHANNEL-PACKAGE「きっかけ」): by [osm], or by [name] (the area and the node
 * of one place have different ids).
 */
data class SpotRef(val osm: String, val name: String?) {
    /** Whether the spot [id] named [spotName] is this one. */
    fun matches(id: String, spotName: String?): Boolean = osm == id || (name != null && name == spotName)
}

/** A value of an enumerated field, with its spelling in `channel.json`. */
interface JsonValue {
    val json: String
}

internal inline fun <reified E> parseEnum(value: String): E? where E : Enum<E>, E : JsonValue =
    enumValues<E>().firstOrNull { it.json == value }

/** Same three steps as the app's talk levels. */
enum class TalkLevel(override val json: String) : JsonValue { QUIET("quiet"), NORMAL("normal"), CHATTY("chatty") }

/**
 * The events a channel may turn off. The first six must be listed in `talk.events`; the [required]
 * false ones may be left out, and are on then (REQ-NEARBY-TALK F-29).
 */
enum class TalkEventKind(override val json: String, val required: Boolean = true) : JsonValue {
    SPOT("spot"), REVISIT("revisit"), MILESTONE("milestone"), REST("rest"), START("start"), FINISH("finish"),

    /** A spot a little ahead, told about before arriving. */
    PREVIEW("preview", required = false),

    /** A word between the other lines, when there's nothing else to say. */
    CHAT("chat", required = false),

    /** A season's song, as one of the chat's topics; off with [CHAT] too. */
    SONG("song", required = false),

    /** A word on the calendar (a solar term, a festival…), as one of the chat's topics; off with [CHAT] too (REQ-KOYOMI F-20). */
    CALENDAR("calendar", required = false),

    /**
     * A local event near by today (REQ-LOCAL-EVENTS F-25), told as a chat topic and in a preview.
     * Unlike [SONG] and [CALENDAR] it stays on when [CHAT] is off, as the preview still uses it;
     * the app asks for [CHAT] or [PREVIEW] as well.
     */
    LOCAL_EVENT("localEvent", required = false),
}

enum class GuideLength(override val json: String) : JsonValue { SHORT("short"), NORMAL("normal"), LONG("long") }

enum class SoundChoice(override val json: String) : JsonValue {
    AUTO("auto"), RAIN("rain"), WAVES("waves"), WIND("wind"), BIRDS("birds"), INSECTS("insects"), TEMPLE("temple"),
}

/**
 * The kinds of the calendar's facts a channel can put first or leave out (REQ-KOYOMI「暦の種類」,
 * F-21, F-22). Spelled as kit-calendar's `KoyomiKind.json`; the app matches the two by that spelling.
 */
enum class CalendarKind(override val json: String) : JsonValue {
    SEKKI("sekki"), KOU("kou"), ZASSETSU("zassetsu"), SEKKU("sekku"), LUNAR("lunar"),
    HOLIDAY("holiday"), MOON("moon"), ROKUYOU("rokuyou"), KINENBI("kinenbi"), REGIONAL("regional"),
}

/**
 * Spot kinds, matching the app's categories (`OverpassClient.categoryOf`). [category] is the kind in Japanese, the
 * value the app, the channels and the AI read; [label] is its name on the screen, in the app's language
 * (REQ-LANGUAGES D-4). Kinds marked [onlyWhenPreferred] (eating and shopping) are searched for only while the
 * channel in use prefers them: everywhere else they'd crowd the map and add to the search's load.
 */
enum class SpotKind(
    override val json: String,
    val category: String,
    val label: Words,
    val onlyWhenPreferred: Boolean = false,
) : JsonValue {
    SHRINE("shrine", "神社", Words("神社", "Shrine", "神社", "신사")),
    TEMPLE("temple", "寺院", Words("寺院", "Temple", "寺院", "사찰")),
    CHURCH("church", "教会", Words("教会", "Church", "教堂", "교회")),
    WORSHIP("worship", "礼拝所", Words("礼拝所", "Place of worship", "礼拜场所", "예배소")),
    HISTORIC("historic", "史跡", Words("史跡", "Historic site", "史迹", "사적")),
    MUSEUM("museum", "博物館", Words("博物館", "Museum", "博物馆", "박물관")),
    GALLERY("gallery", "ギャラリー", Words("ギャラリー", "Gallery", "画廊", "갤러리")),
    VIEWPOINT("viewpoint", "展望スポット", Words("展望スポット", "Viewpoint", "观景点", "전망 명소")),
    ARTWORK("artwork", "アート", Words("アート", "Artwork", "艺术作品", "예술 작품")),
    ATTRACTION("attraction", "名所", Words("名所", "Attraction", "名胜", "명소")),
    PARK("park", "公園", Words("公園", "Park", "公园", "공원")),
    GARDEN("garden", "庭園", Words("庭園", "Garden", "庭园", "정원")),
    BEACH("beach", "海辺", Words("海辺", "Beach", "海滨", "해변")),
    WATER("water", "水辺", Words("水辺", "Waterside", "水边", "물가")),
    NATURE("nature", "自然", Words("自然", "Nature", "自然", "자연")),
    STATION("station", "駅", Words("駅", "Station", "车站", "역")),
    BRIDGE("bridge", "橋", Words("橋", "Bridge", "桥", "다리")),
    SLOPE("slope", "坂", Words("坂", "Slope", "坡道", "언덕길")),
    LIBRARY("library", "図書館", Words("図書館", "Library", "图书馆", "도서관")),
    THEATRE("theatre", "劇場", Words("劇場", "Theater", "剧场", "극장")),
    RESTAURANT("restaurant", "飲食店", Words("飲食店", "Restaurant", "餐馆", "음식점"), onlyWhenPreferred = true),
    CAFE("cafe", "カフェ", Words("カフェ", "Café", "咖啡馆", "카페"), onlyWhenPreferred = true),
    SWEETS("sweets", "菓子・パン", Words("菓子・パン", "Sweets & bakery", "点心・面包", "과자・빵"), onlyWhenPreferred = true),
    FOOD_SHOP("food_shop", "食品店", Words("食品店", "Food shop", "食品店", "식품점"), onlyWhenPreferred = true),
    MARKET("market", "市場", Words("市場", "Market", "市场", "시장"), onlyWhenPreferred = true),
    CRAFTS("crafts", "工芸・土産", Words("工芸・土産", "Crafts & souvenirs", "工艺品・特产", "공예품・기념품"), onlyWhenPreferred = true),
    SHOP("shop", "専門店", Words("専門店", "Specialty shop", "专卖店", "전문점"), onlyWhenPreferred = true),
    ;

    companion object {
        /** A spot that is none of the kinds (`OverpassClient.categoryOf`). */
        const val OTHER = "スポット"
        private val OTHER_LABEL = Words(OTHER, "Spot", "地点", "장소")

        /** The screen's name, in the app's language, of a spot's [category] (`Poi.category`); one no kind has as it is. */
        fun labelOf(category: String): String =
            entries.firstOrNull { it.category == category }?.label?.text ?: OTHER_LABEL.text.takeIf { category == OTHER } ?: category
    }
}
