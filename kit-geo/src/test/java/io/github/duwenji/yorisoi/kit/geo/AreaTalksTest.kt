package io.github.duwenji.yorisoi.kit.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What was said of the towns, rivers and roads, and from which of the channel's texts (platform REQ-RICH-TALK F-16). */
class AreaTalksTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("area-talks.json") }
    private val talks by lazy { AreaTalks(file) }

    private fun areas(vararg names: String) = names.map { AreaRef("way/$it", it, AreaRef.Kind.TOWN, emptyList()) }

    @Test
    fun `a place told without the channel's text is new once there is one`() {
        talks.said("town:一", "前の話。", emptyList(), 10)
        assertNull(talks.before("town:一", listOf("素材。")))
        assertEquals("前の話。", talks.before("town:一", emptyList()))
        // 二 has not been told of at all, but 一 has a text not told of yet.
        assertEquals("一", talks.choose(areas("二", "一"), emptySet()) { if (it.name == "一") listOf("素材。") else emptyList() }?.name)
    }

    @Test
    fun `a place told from the same text is told another way, after the others`() {
        talks.said("town:一", "素材の話。", listOf("素材。"), 10)
        val again = AreaTalks(file)
        assertEquals("素材の話。", again.before("town:一", listOf("素材。")))
        assertEquals("二", again.choose(areas("一", "二"), emptySet()) { if (it.name == "一") listOf("素材。") else emptyList() }?.name)
    }

    @Test
    fun `a changed or a second text makes it new, one text fewer does not`() {
        talks.said("town:一", "話。", listOf("甲。", "乙。"), 10)
        assertNull(talks.before("town:一", listOf("甲。", "乙を直した。")))
        assertNull(talks.before("town:一", listOf("甲。", "乙。", "丙。")))
        assertEquals("話。", talks.before("town:一", listOf("乙。")))
        assertEquals("話。", talks.before("town:一", emptyList()))
    }

    @Test
    fun `an older or broken record is read as told without a text`() {
        file.writeText("""{"town:一":{"at":10,"text":"前の話。"},"town:二":{"at":20,"text":"二の話。","grounds":"x"}}""")
        val read = AreaTalks(file)
        assertEquals("前の話。", read.before("town:一", emptyList()))
        assertNull(read.before("town:一", listOf("素材。")))
        assertEquals("二の話。", read.before("town:二", emptyList()))
    }
}
