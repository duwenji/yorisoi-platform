package io.github.duwenji.yorisoi.kit.walk.material

import io.github.duwenji.yorisoi.core.format.PresentAs
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.kit.channel.material.Content
import io.github.duwenji.yorisoi.kit.channel.material.Material
import io.github.duwenji.yorisoi.kit.channel.material.Shown
import io.github.duwenji.yorisoi.kit.local.LocalReading
import io.github.duwenji.yorisoi.kit.local.Note
import io.github.duwenji.yorisoi.kit.local.Reading
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** The order a cue's lines are said in when it has people's own words too (API-MATERIALS「組み込みの素材提供者」). */
class CueWordsTest {
    private val guide = Shown(PresentAs.SPEAK, listOf(Material(MaterialType.TEXT, Content.Text("浅草寺の解説"), "builtin:ai-guide")))
    private val card = Shown(PresentAs.CARD, listOf(Material(MaterialType.TEXT, Content.Text("案内"), "self")))
    private val note = Note(id = "N1", text = "風が気持ちいい", cell = "xn77k2b", spotName = null, expiresAt = Instant.parse("2027-01-01T00:00:00Z"), mine = false)
    private val words = Shown(PresentAs.SPEAK, listOf(Material(MaterialType.TEXT, LocalReading(Reading.OfNote(note), "一言"), "builtin:note")))

    private fun order(vararg shown: Shown): List<String> {
        val said = mutableListOf<String>()
        CueWords.inOrder(
            shown.toList(),
            rest = { rest -> rest.forEach { said += (it.items.single().content as Content.Text).text } },
            words = { said += it.text },
        )
        return said
    }

    @Test
    fun `people's words come after the narration and the cards, wherever the cue has them`() {
        assertEquals(listOf("浅草寺の解説", "案内", "一言"), order(guide, words, card))
        assertEquals(listOf("浅草寺の解説", "一言"), order(words, guide))
    }

    @Test
    fun `either alone comes by itself`() {
        assertEquals(listOf("一言"), order(words))
        assertEquals(listOf("浅草寺の解説"), order(guide))
    }
}
