package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.companion.TalkLines
import io.github.duwenji.yorisoi.kit.llm.OutputCheck
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Lines made ahead are cut at their marks (platform REQ-NEARBY-TALK D-22・F-36・D-23・F-38・AC-23), with the app's output
 * check deciding which may be said (kit-companion TalkLines).
 */
class TalkLinesInAppTest {
    private val KeptLines = TalkLines { OutputCheck.violation(it, Languages.current) == null }

    @Test
    fun `numbered chats, one each`() {
        val reply = "1：秋の風が気持ちいいね。\n2：もうすぐ夕方だね。\n\n3：けっこう歩いたね。"
        assertEquals(listOf("秋の風が気持ちいいね。", "もうすぐ夕方だね。", "けっこう歩いたね。"), KeptLines.chats(reply, 3))
    }

    @Test
    fun `numbers in other forms, a chat over two lines, and no more than asked`() {
        val reply = "１．秋の風が\n気持ちいいね。\n2) もうすぐ夕方だね。\n3:けっこう歩いたね。\n4: 余分"
        assertEquals(listOf("秋の風が気持ちいいね。", "もうすぐ夕方だね。", "けっこう歩いたね。"), KeptLines.chats(reply, 3))
    }

    @Test
    fun `in English, a chat mostly in Japanese is left out`() {
        Languages.current = AppLanguage.EN
        try {
            val reply = "1: The autumn wind feels nice.\n2：もうすぐ夕方だね。けっこう歩いたね。\n3: We've walked quite a way."
            assertEquals(listOf("The autumn wind feels nice.", "We've walked quite a way."), KeptLines.chats(reply, 3))
        } finally {
            Languages.current = AppLanguage.JA
        }
    }

    @Test
    fun `a reply out of form is one chat`() {
        assertEquals(listOf("秋の風が気持ちいいね。もうすぐ夕方だね。"), KeptLines.chats("秋の風が気持ちいいね。もうすぐ夕方だね。", 3))
        assertEquals(emptyList<String>(), KeptLines.chats("  ", 3))
    }

    @Test
    fun `a reply without numbers but one chat a line is cut at its lines`() {
        // As the AI once answered on the emulator (2026-11-20): three lines, no numbers.
        assertEquals(
            listOf("そろそろ体が温まってきたね。", "昼休みが終わる時間かな。", "いいペースで走ってきたね。"),
            KeptLines.chats("そろそろ体が温まってきたね。\n昼休みが終わる時間かな。\nいいペースで走ってきたね。", 3),
        )
        // Two lines for three chats: not sure where they part, so one.
        assertEquals(listOf("秋だね。\nもうすぐ夕方。"), KeptLines.chats("秋だね。\nもうすぐ夕方。", 3))
    }

    @Test
    fun `a chat with a phone number is left out`() {
        assertEquals(listOf("もうすぐ夕方だね。"), KeptLines.chats("1：電話は03-1234-5678だよ。\n2：もうすぐ夕方だね。", 3))
    }

    @Test
    fun `a narration and its more`() {
        val g = KeptLines.guide("聖橋です。\n\nアーチが美しい橋です。\n続き：そういえばさっきの聖橋、名前は二つの聖堂から。\n続き：川面に映るアーチも見てみてね。")
        assertEquals("聖橋です。\n\nアーチが美しい橋です。", g.text)
        assertEquals(listOf("そういえばさっきの聖橋、名前は二つの聖堂から。", "川面に映るアーチも見てみてね。"), g.more)
    }

    @Test
    fun `a narration without more, or with marks in brackets`() {
        assertEquals(TalkLines.Guide("聖橋です。", emptyList()), KeptLines.guide("聖橋です。"))
        val g = KeptLines.guide("聖橋です。\n【続き】そういえばさっきの聖橋、\n夜もきれいです。\n続き:ひとつ\n続き：ふたつ")
        assertEquals("聖橋です。", g.text)
        // Up to three (platform TALK-QUALITY S-4).
        assertEquals(listOf("そういえばさっきの聖橋、夜もきれいです。", "ひとつ", "ふたつ"), g.more)
    }

    @Test
    fun `numbers copied onto a narration are not read out`() {
        // Replies the operator's AI gave in English on 2026-11-27 (Asakusa).
        assertEquals(
            "Just ahead is Nakamise Shopping Street.\n\nThe street runs from the main gate to the temple.",
            KeptLines.guide("Just ahead is Nakamise Shopping Street.\n\n1: The street runs from the main gate to the temple.").text,
        )
        assertEquals("You'll soon pass a public artwork called Anpanman.", KeptLines.guide("You'll soon pass a public artwork called Anpanman.\n\n1：").text)
        val g = KeptLines.guide("1: You'll find an art piece called Kaos Murah just ahead.\n\n続き: Art in public places is a nice surprise.\n\n続き: 2. Many temples are around here.")
        assertEquals("You'll find an art piece called Kaos Murah just ahead.", g.text)
        assertEquals(listOf("Art in public places is a nice surprise.", "Many temples are around here."), g.more)
        // A number that goes on is a word to read.
        assertEquals("1.5kmほど先が駒形堂です。\n10:30に開きます。", KeptLines.guide("1.5kmほど先が駒形堂です。\n10:30に開きます。").text)
    }

    @Test
    fun `a more without its mark is told by how it opens`() {
        // A reply the operator's AI gave on 2026-11-21: no 「続き：」, the more after a blank line.
        val guide = KeptLines.guide("1897年に開業した駅です。\n\n高架の駅です。\n\nそういえばさっきの亀有駅だけど、\nこの辺りはお寺が多いんだよ。")
        assertEquals("1897年に開業した駅です。\n\n高架の駅です。", guide.text)
        assertEquals(listOf("そういえばさっきの亀有駅だけど、この辺りはお寺が多いんだよ。"), guide.more)
        // Opening with it is the narration itself.
        assertEquals(emptyList<String>(), KeptLines.guide("そういえば、ここは古い駅です。\n\n高架です。").more)
    }
}
