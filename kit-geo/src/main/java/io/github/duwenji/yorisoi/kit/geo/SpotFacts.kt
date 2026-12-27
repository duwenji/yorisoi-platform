package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Words
import java.net.URI
import java.net.URLEncoder

/** One line of what is known about a spot: [label] beside [value]. */
data class SpotFact(val label: String, val value: String)

/** A page about the spot to open. */
data class SpotLink(val label: String, val url: String)

/**
 * What a spot's map data says — its OpenStreetMap tags, and the values of its Wikidata item from
 * the operator's tiles (platform REQ-WIKIDATA) — in the user's words, for its card and sheet and
 * for the AI's guide: there before any guide is written, and without the AI. Each line takes the
 * OSM tag first and Wikidata only where OSM has nothing (REQ-WIKIDATA D-4). Values are rewritten to read naturally (`Tu-Su
 * 09:00-16:30` → 「火〜日 9:00〜16:30」, `C13` → 「13世紀」); a value that can't be is shown as
 * it is, and one a Japanese reader can't read (an English description) is left out.
 *
 * The labels and the values made from tags are in the [language] asked for: Japanese for the AI (REQ-LANGUAGES D-10),
 * the app's language for the screen (D-4). In another language than Japanese, a description in that language comes
 * first; the values that come as they are (a Wikidata kind, an inscription, an era name) stay in Japanese.
 *
 * - [reading]: the name's reading, for under the name; a station's without the えき its name doesn't have
 * - [summary]: a few words for a one-line card (religion, period or founding, heritage)
 * - [details]: the lines for a sheet, most telling first
 * - [links]: Wikipedia and the official site
 * - [refs]: its 参考の文章 from the operator's tiles, for the AI (REQ-SPOT-REFERENCES F-15); not shown
 */
data class SpotFacts(
    val reading: String?,
    val summary: List<String>,
    val details: List<SpotFact>,
    val links: List<SpotLink>,
    val refs: List<SpotRef> = emptyList(),
) {
    val isEmpty: Boolean get() = reading == null && details.isEmpty() && links.isEmpty()

    companion object {
        /** The tags [of] reads, and the names in other languages ([Poi.localName]); an app that keeps spots for later can keep only these, with [Poi.wikidata]. */
        val KEYS = setOf(
            "name:ja-Hira", "name:ja_kana", "name:ja-Kana", "description:ja", "description",
            "description:en", "description:zh", "description:ko", "name:en", "name:zh", "name:zh-Hans", "name:ko",
            "religion", "denomination", "start_date", "historic:period", "heritage", "heritage:type",
            "heritage:operator", "artist_name", "architect", "opening_hours", "fee", "charge",
            "inscription", "wikipedia", "website", "contact:website", "railway", "public_transport",
        )

        /** The spot's facts from its tags and its Wikidata values, with its texts from [references], in [language]. */
        fun of(poi: Poi, references: SpotReferences = SpotReferences.NONE, language: AppLanguage = AppLanguage.JA): SpotFacts =
            of(poi.tags, poi.wikidata, poi.category, language, poi.name).copy(refs = references.of(poi))

        /** [category] is the spot's kind as shown ([Poi.category]); a Wikidata kind that says the same is left out. */
        fun of(
            tags: Map<String, String>,
            wikidata: SpotWikidata? = null,
            category: String? = null,
            language: AppLanguage = AppLanguage.JA,
            name: String? = tags["name"],
        ): SpotFacts {
            val l = language
            val wd = wikidata
            val religion = religion(tags, l)
            val period = tags["historic:period"]?.let { PERIODS[it]?.of(l) }
            val start = (tags["start_date"] ?: wd?.inception)?.let { startDate(it, l) }
            val heritage = heritage(tags, wd, l)
            val kinds = wd?.kinds.orEmpty().filter { it != category }.takeIf { it.isNotEmpty() }?.joinToString("・")
            val details = buildList {
                fun add(label: Words, value: String) = add(SpotFact(label.of(l), value))
                (description(tags, l) ?: wd?.description)?.let { add(L_DESCRIPTION, it) }
                kinds?.let { add(L_KIND, it) }
                start?.let { add(L_START, it) }
                period?.let { add(L_PERIOD, it) }
                religion?.let { add(L_RELIGION, it) }
                heritage?.let { add(L_HERITAGE, it) }
                wd?.founders?.takeIf { it.isNotEmpty() }?.let { add(L_FOUNDERS, it.joinToString("・")) }
                tags["artist_name"]?.let { add(L_ARTIST, list(it)) }
                (tags["architect"]?.let(::list) ?: wd?.architects?.takeIf { it.isNotEmpty() }?.joinToString("・"))
                    ?.let { add(L_ARCHITECT, it) }
                tags["opening_hours"]?.let { add(L_HOURS, openingHours(it, l)) }
                fee(tags, l)?.let { add(L_FEE, it) }
                tags["inscription"]?.let { add(L_INSCRIPTION, it.trim()) }
            }
            return SpotFacts(
                reading = (tags["name:ja-Hira"] ?: tags["name:ja_kana"] ?: tags["name:ja-Kana"] ?: wd?.reading)?.let { ofName(it, name, tags) },
                summary = listOfNotNull(religion, period ?: start?.let { Words("創建 $it", "Founded $it", "创建 $it", "창건 $it").of(l) }, heritage),
                details = details,
                links = listOfNotNull(
                    wikipedia(tags["wikipedia"], l) ?: wd?.jawiki?.let { wikipedia("ja:$it", l) },
                    website(tags["website"] ?: tags["contact:website"], l) ?: website(wd?.website, l),
                ),
            )
        }

        /**
         * [reading] as the reading of [name]: a station is 大塚 on the map, but its reading is often that of 大塚駅
         * (おおつかえき), so the word for the stop is taken off where the name doesn't have it (PLACE-READINGS P-13).
         */
        private fun ofName(reading: String, name: String?, tags: Map<String, String>): String {
            if ("railway" !in tags && "public_transport" !in tags) return reading
            if (name == null || STOP_NAME.containsMatchIn(name)) return reading
            return reading.trim().replace(STOP_READING, "").trim().ifEmpty { reading }
        }

        private val STOP_NAME = Regex("(?:駅|驛|停留場|停留所|電停|えき|エキ)$")
        private val STOP_READING = Regex("(?:えき|エキ|ていりゅうじょう|ていりゅうじょ|テイリュウジョウ|テイリュウジョ)$")

        private fun hasJapanese(s: String) = s.any { it in '぀'..'ヿ' || it in '一'..'鿿' }

        /** Several values in one tag (`佐野昭;鈴木長吉`). */
        private fun list(value: String) = value.split(';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("・")

        /** In Japanese, a Japanese one; in another language, one in that language first, else the Japanese one. */
        private fun description(tags: Map<String, String>, l: AppLanguage): String? {
            val japanese = (tags["description:ja"] ?: tags["description"])?.trim()?.takeIf(::hasJapanese)
            if (l == AppLanguage.JA) return japanese
            val own = tags["description:${l.tag.substringBefore('-')}"]?.trim()?.takeIf { it.isNotEmpty() }
                ?: tags["description"]?.trim()?.takeIf { it.isNotEmpty() && (l != AppLanguage.EN || !hasJapanese(it)) }
            return own ?: japanese
        }

        private fun religion(tags: Map<String, String>, l: AppLanguage): String? {
            val religion = RELIGIONS[tags["religion"]]?.of(l) ?: return null
            val denomination = DENOMINATIONS[tags["denomination"]]?.of(l)?.takeIf { it != religion } ?: return religion
            return if (l == AppLanguage.EN) "$religion ($denomination)" else "$religion（$denomination）"
        }

        /** `1252` → 1252年, `1924-03` → 1924年3月, `C13` → 13世紀, `~1200` → 1200年ごろ; an era name (`ja:明徳四年`) as it is. */
        internal fun startDate(value: String, l: AppLanguage = AppLanguage.JA): String {
            val v = value.trim().removePrefix("ja:")
            Regex("""(\d{3,4})(?:-(\d{2}))?(?:-(\d{2}))?""").matchEntire(v)?.let { m ->
                val (y, mo, d) = m.destructured
                val year = y.toInt()
                val month = mo.takeIf { it.isNotEmpty() }?.toInt()
                val day = d.takeIf { it.isNotEmpty() }?.toInt()
                return when (l) {
                    AppLanguage.EN -> listOfNotNull(day, month?.let { MONTHS_EN[it - 1] }, year).joinToString(" ")
                    else -> {
                        val (yu, mu, du) = if (l == AppLanguage.KO) Triple("년", "월", "일") else Triple("年", "月", "日")
                        val sep = if (l == AppLanguage.KO) " " else ""
                        listOfNotNull("$year$yu", month?.let { "$it$mu" }, day?.let { "$it$du" }).joinToString(sep)
                    }
                }
            }
            Regex("""C(\d{1,2})""").matchEntire(v)?.let {
                val c = it.groupValues[1].toInt()
                return Words("${c}世紀", "${ordinal(c)} century", "${c}世纪", "${c}세기").of(l)
            }
            Regex("""(?:~|ca\.\s*)(\d{3,4})""").matchEntire(v)?.let {
                val y = it.groupValues[1].toInt()
                return Words("${y}年ごろ", "around $y", "${y}年左右", "${y}년경").of(l)
            }
            return v
        }

        private fun ordinal(n: Int): String = n.toString() + when {
            n % 100 in 11..13 -> "th"
            n % 10 == 1 -> "st"
            n % 10 == 2 -> "nd"
            n % 10 == 3 -> "rd"
            else -> "th"
        }

        /** The kind of designation when given (国宝, 重要文化財...) in OSM or else Wikidata, else what OSM's level says. */
        private fun heritage(tags: Map<String, String>, wd: SpotWikidata?, l: AppLanguage): String? {
            tags["heritage:type"]?.takeIf { "heritage" in tags }?.let { return list(it) }
            wd?.heritage?.takeIf { it.isNotEmpty() }?.let { return it.joinToString("・") }
            val level = tags["heritage"] ?: return null
            return when (level.trim()) {
                "1" -> Words("世界遺産", "World Heritage", "世界遗产", "세계유산")
                "2" -> Words("国の指定", "Nationally designated", "国家级指定", "국가 지정")
                else -> Words("指定あり", "Designated", "已指定", "지정됨")
            }.of(l)
        }

        /** `fee=no` → 無料; `charge=500 JPY` or `400¥;150¥` → 500円, 400円・150円. */
        private fun fee(tags: Map<String, String>, l: AppLanguage): String? {
            val yen = { amount: String -> Words("${amount}円", "¥$amount", "${amount}日元", "${amount}엔").of(l) }
            val charge = tags["charge"]?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString(if (l == AppLanguage.EN) ", " else "・") { c ->
                Regex("""(\d[\d,]*)\s*(?:JPY|¥|円|yen)""", RegexOption.IGNORE_CASE).matchEntire(c)?.let { yen(it.groupValues[1]) }
                    ?: Regex("""(?:¥|JPY)\s*(\d[\d,]*)""", RegexOption.IGNORE_CASE).matchEntire(c)?.let { yen(it.groupValues[1]) }
                    ?: c
            }
            return when {
                !charge.isNullOrEmpty() -> Words("有料（$charge）", "Paid ($charge)", "收费（$charge）", "유료（$charge）").of(l)
                tags["fee"] == "yes" -> Words("有料", "Paid", "收费", "유료").of(l)
                tags["fee"] == "no" -> Words("無料", "Free", "免费", "무료").of(l)
                else -> null
            }
        }

        /**
         * The common forms of OSM's `opening_hours` (days, then times or `off`, rules split by `;`;
         * `24/7`); anything else is shown as it is.
         */
        internal fun openingHours(value: String, l: AppLanguage = AppLanguage.JA): String {
            val rules = value.split(';').map { it.trim() }.filter { it.isNotEmpty() }
            val read = rules.map { rule -> readRule(rule, l) ?: return value.trim() }
            return read.joinToString(Words("、", "; ", "；", "; ").of(l))
        }

        private fun readRule(rule: String, l: AppLanguage): String? {
            if (rule == "24/7") return Words("24時間", "Open 24 hours", "24小时", "24시간").of(l)
            val parts = rule.split(Regex("""\s+"""), limit = 2)
            val (days, times) = if (parts.size == 2 && DAYS_SPEC.matches(parts[0])) {
                readDays(parts[0], l) to parts[1]
            } else if (DAYS_SPEC.matches(rule)) {
                return null
            } else {
                null to rule
            }
            val hours = when (times.lowercase()) {
                "off", "closed" -> Words("休み", "Closed", "休息", "휴무").of(l)
                else -> times.split(',').map { span ->
                    val m = TIME_SPAN.matchEntire(span.trim()) ?: return null
                    "${clock(m.groupValues[1])}${Words("〜", "–", "～", "~").of(l)}${clock(m.groupValues[2])}"
                }.joinToString(Words("、", ", ", "、", ", ").of(l))
            }
            return listOfNotNull(days, hours).joinToString(" ")
        }

        private fun readDays(spec: String, l: AppLanguage): String =
            if (spec == "Mo-Su") {
                Words("毎日", "Daily", "每天", "매일").of(l)
            } else {
                spec.split(',').joinToString(Words("・", ", ", "、", ", ").of(l)) { range ->
                    range.split('-').joinToString(Words("〜", "–", "～", "~").of(l)) { DAY_NAMES.getValue(it).of(l) }
                }
            }

        private fun clock(hhmm: String): String = hhmm.split(':').let { (h, m) -> "${h.toInt()}:$m" }

        /** `ja:鶴岡八幡宮` opens that article; a title with no language is taken as Japanese. */
        private fun wikipedia(tag: String?, l: AppLanguage): SpotLink? {
            if (tag.isNullOrBlank()) return null
            val (lang, title) = tag.split(":", limit = 2).takeIf { it.size == 2 && it[0].length in 2..3 }
                ?.let { it[0] to it[1].trim() } ?: ("ja" to tag.trim())
            val page = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "_")
            val label = Words("Wikipedia「$title」", "Wikipedia: $title", "维基百科「$title」", "위키백과 「$title」").of(l)
            return SpotLink(label, "https://$lang.wikipedia.org/wiki/$page")
        }

        /** Shown by its host; only http(s), so nothing else is opened from map data. */
        private fun website(tag: String?, l: AppLanguage): SpotLink? {
            val url = tag?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return null
            val host = runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: return null
            return SpotLink(Words("公式サイト（$host）", "Official site ($host)", "官方网站（$host）", "공식 사이트 ($host)").of(l), url)
        }

        private val L_DESCRIPTION = Words("説明", "About", "说明", "설명")
        private val L_KIND = Words("種類", "Kind", "类型", "종류")
        private val L_START = Words("創建・設置", "Founded", "创建・设立", "창건・설치")
        private val L_PERIOD = Words("時代", "Period", "时代", "시대")
        private val L_RELIGION = Words("宗教", "Religion", "宗教", "종교")
        private val L_HERITAGE = Words("文化財", "Heritage", "文化遗产", "문화재")
        private val L_FOUNDERS = Words("創設者", "Founders", "创建者", "창건자")
        private val L_ARTIST = Words("作者", "Artist", "作者", "작가")
        private val L_ARCHITECT = Words("設計", "Architect", "设计", "설계")
        private val L_HOURS = Words("開いている時間", "Hours", "开放时间", "운영 시간")
        private val L_FEE = Words("料金", "Fee", "费用", "요금")
        private val L_INSCRIPTION = Words("碑文", "Inscription", "碑文", "비문")

        private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        private val DAY_NAMES = mapOf(
            "Mo" to Words("月", "Mon", "周一", "월"), "Tu" to Words("火", "Tue", "周二", "화"),
            "We" to Words("水", "Wed", "周三", "수"), "Th" to Words("木", "Thu", "周四", "목"),
            "Fr" to Words("金", "Fri", "周五", "금"), "Sa" to Words("土", "Sat", "周六", "토"),
            "Su" to Words("日", "Sun", "周日", "일"), "PH" to Words("祝日", "Holidays", "节假日", "공휴일"),
        )
        private val DAYS_SPEC = Regex("""(?:Mo|Tu|We|Th|Fr|Sa|Su|PH)(?:[-,](?:Mo|Tu|We|Th|Fr|Sa|Su|PH))*""")
        private val TIME_SPAN = Regex("""(\d{1,2}:\d{2})-(\d{1,2}:\d{2})""")

        private val RELIGIONS = mapOf(
            "shinto" to Words("神道", "Shinto", "神道", "신도"),
            "buddhist" to Words("仏教", "Buddhism", "佛教", "불교"),
            "christian" to Words("キリスト教", "Christianity", "基督教", "기독교"),
            "konkokyo" to Words("金光教", "Konkokyo", "金光教", "곤코교"),
            "tenrikyo" to Words("天理教", "Tenrikyo", "天理教", "덴리교"),
        )
        private val DENOMINATIONS = mapOf(
            "jodo_shinshu" to Words("浄土真宗", "Jōdo Shinshū", "净土真宗", "정토진종"),
            "jodo" to Words("浄土宗", "Jōdo-shū", "净土宗", "정토종"),
            "jodo_shu" to Words("浄土宗", "Jōdo-shū", "净土宗", "정토종"),
            "nichiren" to Words("日蓮宗", "Nichiren-shū", "日莲宗", "니치렌종"),
            "shingon" to Words("真言宗", "Shingon-shū", "真言宗", "진언종"),
            "shingon_shu" to Words("真言宗", "Shingon-shū", "真言宗", "진언종"),
            "tendai" to Words("天台宗", "Tendai-shū", "天台宗", "천태종"),
            "tiantai" to Words("天台宗", "Tendai-shū", "天台宗", "천태종"),
            "zen" to Words("禅宗", "Zen", "禅宗", "선종"),
            "soto" to Words("曹洞宗", "Sōtō Zen", "曹洞宗", "조동종"),
            "rinzai" to Words("臨済宗", "Rinzai Zen", "临济宗", "임제종"),
            "obaku" to Words("黄檗宗", "Ōbaku Zen", "黄檗宗", "황벽종"),
            "ji" to Words("時宗", "Ji-shū", "时宗", "시종"),
            "inari" to Words("稲荷", "Inari", "稻荷", "이나리"),
            "hachiman" to Words("八幡", "Hachiman", "八幡", "하치만"),
            "catholic" to Words("カトリック", "Catholic", "天主教", "가톨릭"),
            "roman_catholic" to Words("カトリック", "Catholic", "天主教", "가톨릭"),
            "protestant" to Words("プロテスタント", "Protestant", "新教", "개신교"),
            "anglican" to Words("聖公会", "Anglican", "圣公会", "성공회"),
            "orthodox" to Words("正教会", "Orthodox", "东正教", "정교회"),
        )
        private val PERIODS = mapOf(
            "jomon" to Words("縄文時代", "Jōmon period", "绳文时代", "조몬 시대"),
            "yayoi" to Words("弥生時代", "Yayoi period", "弥生时代", "야요이 시대"),
            "kofun" to Words("古墳時代", "Kofun period", "古坟时代", "고훈 시대"),
            "asuka" to Words("飛鳥時代", "Asuka period", "飞鸟时代", "아스카 시대"),
            "nara" to Words("奈良時代", "Nara period", "奈良时代", "나라 시대"),
            "heian" to Words("平安時代", "Heian period", "平安时代", "헤이안 시대"),
            "kamakura" to Words("鎌倉時代", "Kamakura period", "镰仓时代", "가마쿠라 시대"),
            "muromachi" to Words("室町時代", "Muromachi period", "室町时代", "무로마치 시대"),
            "sengoku" to Words("戦国時代", "Sengoku period", "战国时代", "센고쿠 시대"),
            "azuchi-momoyama" to Words("安土桃山時代", "Azuchi-Momoyama period", "安土桃山时代", "아즈치모모야마 시대"),
            "edo" to Words("江戸時代", "Edo period", "江户时代", "에도 시대"),
            "meiji" to Words("明治時代", "Meiji period", "明治时代", "메이지 시대"),
            "taisho" to Words("大正時代", "Taishō period", "大正时代", "다이쇼 시대"),
            "showa" to Words("昭和時代", "Shōwa period", "昭和时代", "쇼와 시대"),
        )
    }
}
