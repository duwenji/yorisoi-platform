package io.github.duwenji.yorisoi.core.text

/**
 * Simplified Chinese characters a model now and then slips into Japanese (「博物馆」), each put back to the Japanese
 * form (「博物館」) before the text is shown or read out (platform REQ-LANGUAGES R-1). Only characters Japanese never
 * writes are here, none that JIS X 0208 has, so a Japanese text is never changed; Chinese text isn't passed here.
 */
object JapaneseHan {
    /** [text] with each simplified character that Japanese doesn't write put to its Japanese form. */
    fun fromSimplified(text: String): String {
        if (text.none { it in TABLE }) return text
        return buildString(text.length) { text.forEach { append(TABLE[it] ?: it) } }
    }

    /** The simplified characters and their Japanese forms, the two strings read side by side. */
    private val PAIRS = listOf(
        "馆门车东们这说时对为发过还么样问题见经现动电开关长读记让请谢试图书话语认识钱买卖" to
            "館門車東們這説時対為発過還麼様問題見経現動電開関長読記譲請謝試図書話語認識銭買売",
        "饭鱼鸟马龙风级节华园场乐处应义习亲爱边远运进连选达厅药顾产业师总历岁亚恶钟铁银钢" to
            "飯魚鳥馬竜風級節華園場楽処応義習親愛辺遠運進連選達庁薬顧産業師総歴歳亜悪鐘鉄銀鋼",
        "锦闻阳阴际陆险隐难页顶项顺须领频颜飞饮骑验鸣龟齐桥庙汤烧热树岛县铺观览战线细绿红" to
            "錦聞陽陰際陸険隠難頁頂項順須領頻顔飛飲騎験鳴亀斉橋廟湯焼熱樹島県舗観覧戦線細緑紅",
        "纪约织终结给绘统继续罗职联肃脑艺苏荣蓝虽补规视计订讨训设访证评词译诗调谈贝负财责" to
            "紀約織終結給絵統継続羅職聯粛脳芸蘇栄藍雖補規視計訂討訓設訪証評詞訳詩調談貝負財責",
        "败货质贵费贸资赏赛赵轮转轻载辆农迁邮邻酱释钓铃镇闭间闲阁队阶陈雾韩鸡齿" to
            "敗貨質貴費貿資賞賽趙輪転軽載輌農遷郵隣醤釈釣鈴鎮閉間閑閣隊階陳霧韓鶏歯",
    )

    private val TABLE: Map<Char, Char> = buildMap {
        for ((simplified, japanese) in PAIRS) {
            require(simplified.length == japanese.length)
            simplified.forEachIndexed { i, c -> put(c, japanese[i]) }
        }
    }
}
