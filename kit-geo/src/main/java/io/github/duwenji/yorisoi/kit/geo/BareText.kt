package io.github.duwenji.yorisoi.kit.geo

/**
 * Tells a text that says something of a place from one that says only where it is, what kind it is, its sect or who
 * runs it (「〇〇寺は、東京都△△区にある曹洞宗の寺院。」): the latter gives a narration nothing to tell (platform
 * TALK-QUALITY P-4・P-15). One it can't be sure of counts as telling, as dropping a good text is the worse mistake.
 */
object BareText {
    /** Whether [sentence] says only the place, the kind, the sect or who runs it. */
    fun isBare(sentence: String): Boolean {
        val said = sentence.replace(BRACKETS, "").trim().trimEnd('。').replace(COPULA, "").replace(ONE_OF, "").replace(TOPIC, "")
        if (!KIND.containsMatchIn(said)) return false
        val parts = said.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        val kind = parts.lastOrNull() ?: return false
        if (kind.length > KIND_MAX || kind.any { it in PARTICLES }) return false
        return parts.dropLast(1).all { isPlace(it) || SECT.matches(it) || WHO.containsMatchIn(it) }
    }

    /** Whether one of [text]'s sentences says more than that. */
    fun tells(text: String): Boolean = sentences(text).any { !isBare(it) }

    /**
     * What [text] (a town's, a river's or a road's) tells of the land: without the sentences on the town's name, its
     * administration and its figures, but for one telling where a name comes from; null when less than [LAND_MIN] characters are left.
     */
    fun landText(text: String): String? =
        sentences(text).filterNot { isAdmin(it) || isBare(it) }.joinToString("").takeIf { it.length >= LAND_MIN }

    /** [text]'s sentences with their ends, leaving out those of marks and spaces alone. */
    private fun sentences(text: String): List<String> =
        SENTENCE.findAll(text).map { it.value.trim() }.filter { s -> s.any { it.isLetterOrDigit() } }.toList()

    private fun isAdmin(sentence: String) = ADMIN.containsMatchIn(sentence) && !ORIGIN.containsMatchIn(sentence)

    private fun isPlace(part: String) = HEAD.containsMatchIn(part) && PLACE.matches(part)

    private const val LAND_MIN = 20

    /** The longest kind with what may stand before it (「目黒区立公園」); longer says something of its own. */
    private const val KIND_MAX = 12
    private const val PARTICLES = "にがをはで"

    private val SENTENCE = Regex("[^。！？]+[。！？]?")
    private val BRACKETS = Regex("""（[^）]*）|\([^)]*\)""")
    private val COPULA = Regex("(?:である|です|だ)$")
    private val ONE_OF = Regex("の(?:1つ|一つ|ひとつ)$")
    private val TOPIC = Regex("^[^、。]{1,30}?は、?")
    private val KIND = Regex("(?:寺院|神社|寺|社|公園|庭園|駅|停留場|橋|坂|博物館|美術館|図書館|教会|別院|分祠|施設|建物|史跡|祠|学校|大学|劇場|商店街|通り|町名|地名)$")
    private val SPLIT = Regex("にある|に所在する|に位置する|に鎮座する|の|、|・|および|及び")
    private val HEAD = Regex("^(?:日本$|東京都|北海道|京都府|大阪府|[^都道府県]{2,3}県|[^都道府県区市町村]{1,6}[区市町村])")
    private val PLACE = Regex("^(?:日本|(?:東京都|北海道|(?:京都|大阪)府|[^都道府県]{2,3}県)?(?:[^都道府県区市町村]{1,6}[区市町村])?[^をはで]{0,16})$")
    private val SECT = Regex("^.{0,12}(?:宗|派|系|派.{0,4}本山|流)$")
    private val WHO = Regex("(?:地下鉄|旅客鉄道|電鉄|鉄道|交通局|区立|市立|都立)$")

    /** The set phrases of a town's administration and figures; a block or 「町名」 alone may be in a tale of the town. */
    private val ADMIN = Regex(
        "(?:の|にある|単独)(?:町名|地名|町丁)(?:である|です)?。?$|地域(?:である|の一つ|の1つ)(?:である)?。?$|旧[^、。]{1,8}区に当たる|" +
            "(?:一部|全域|[東西南北中]{1,2}部)に(?:当たる|相当する)。?$|行政(?:地名|町名|区画)|住居表示|管内|郵便番号|(?:人口|世帯数?|面積)[はがの]",
    )

    /** Where a name comes from, worth telling even in a sentence on the administration. */
    private val ORIGIN = Regex("由来|ちな[むみん]|名付け|名づけ|命名")
}
