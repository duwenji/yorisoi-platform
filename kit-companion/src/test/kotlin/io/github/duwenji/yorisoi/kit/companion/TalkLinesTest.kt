package io.github.duwenji.yorisoi.kit.companion

import io.github.duwenji.yorisoi.kit.companion.TalkLines.Topic
import org.junit.Assert.assertEquals
import org.junit.Test

class TalkLinesTest {
    private val lines = TalkLines { !it.contains("http") }

    /** platform TALK-QUALITY S-2・S-7. */
    @Test
    fun `reads a bundle as topics in parts`() {
        val reply = """
            1-1：秋も深まってきましたね。
            1-2：朝晩はずいぶん冷えます。
            1-3：温かいものが恋しくなりますね。
            2-1：この道は川沿いに続きます。
            2-2：水の音が聞こえてきそうです。
            ２－１：（重複は後のほうを使う）
            3-1：そろそろ半分ほど来ましたね。
        """.trimIndent()
        assertEquals(
            listOf(
                Topic(listOf("秋も深まってきましたね。", "朝晩はずいぶん冷えます。", "温かいものが恋しくなりますね。")),
                Topic(listOf("（重複は後のほうを使う）", "水の音が聞こえてきそうです。")),
                Topic(listOf("そろそろ半分ほど来ましたね。")),
            ),
            lines.bundle(reply, 3),
        )
    }

    @Test
    fun `drops a topic without a first part that can be said, and skips a part that can't`() {
        val reply = "1-1：http://example.com を見て\n1-2：続き\n2-1：川の話です。\n2-2：http://x\n2-3：おしまい。"
        assertEquals(listOf(Topic(listOf("川の話です。", "おしまい。"))), lines.bundle(reply, 3))
        assertEquals(emptyList<Topic>(), lines.bundle("2-2：途中だけ", 3))
    }

    /** The check took out 「1-1：」, and the next topic was said and kept as the first (seen on the emulator, 2027-01-02). */
    @Test
    fun `a topic that is dropped doesn't give its place to the next`() {
        val asked = listOf("土地", "チャンネル", "天気")
        assertEquals(
            listOf("チャンネル" to Topic(listOf("寺の話。")), "天気" to Topic(listOf("晴れ。", "寒い。"))),
            lines.bundle("1-2：途中だけ。\n\n2-1：寺の話。\n\n3-1：晴れ。\n3-2：寒い。", asked),
        )
        assertEquals(listOf("チャンネル" to Topic(listOf("B", "C"))), lines.bundle("1：http://x\n2：B\n続き：C", asked))
        // Without 「n-m：」, in the order they come; a number nobody asked for is left out.
        assertEquals(listOf("土地" to Topic(listOf("A")), "チャンネル" to Topic(listOf("B"))), lines.bundle("1：A\n2：B", asked))
        assertEquals(listOf("天気" to Topic(listOf("晴れ。"))), lines.bundle("3-1：晴れ。\n4-1：余り。", asked))
    }

    @Test
    fun `reads chats or one reply as topics of one part when the AI didn't keep to the form`() {
        assertEquals(listOf(Topic(listOf("一つ目")), Topic(listOf("二つ目"))), lines.bundle("1：一つ目\n2：二つ目", 3))
        assertEquals(listOf(Topic(listOf("印のない話です。"))), lines.bundle("印のない話です。", 3))
    }

    @Test
    fun `a narration whose opening the review took out opens with its first more`() {
        // The review took out the opening as an evaluation (seen on the emulator, 2026-12-23): the more opens it.
        val g = lines.guide("\n\n続き：このあたりの花川戸は、台東区の町です。\n続き：二つ目。")
        assertEquals(TalkLines.Guide("このあたりの花川戸は、台東区の町です。", listOf("二つ目。")), g)
    }

    @Test
    fun `a narration keeps up to three lines after it (S-4)`() {
        val g = lines.guide("法立寺です。\n続き：一つ目。\n続き：二つ目。\n続き：三つ目。\n続き：四つ目。")
        assertEquals("法立寺です。", g.text)
        assertEquals(listOf("一つ目。", "二つ目。", "三つ目。"), g.more)
    }

    /** Seen on rides on 2026-11-30 and 2026-12-01. */
    @Test
    fun `a number that goes on is words, 「1・」 is a mark, and paragraphs after a lone mark are chats`() {
        assertEquals(listOf("夕焼けですね。", "暗くなりました。"), lines.chats("1・夕焼けですね。\n\n2・暗くなりました。", 3))
        assertEquals(
            listOf("3.9キロ走りました。", "この先、右手に龍寳寺があります。", "いいお天気です。"),
            lines.chats("1：\n3.9キロ走りました。\n\nこの先、右手に龍寳寺があります。\n\nいいお天気です。", 3),
        )
        assertEquals(listOf("10:30になりました。", "B"), lines.chats("1：\n10:30になりました。\n2：B", 3))
        assertEquals(listOf("A。続きの段落。", "B"), lines.chats("1：A。\n\n続きの段落。\n2：B\n3：", 3))
        assertEquals(listOf(Topic(listOf("一つ目")), Topic(listOf("二つ目"))), lines.bundle("1-1・一つ目\n2-1・二つ目", 3))
        // A full-width colon is a mark even before a digit (「3-1：」 was read out on 2026-12-02).
        assertEquals(
            listOf(Topic(listOf("A", "B")), Topic(listOf("1分ほど走ったね。"))),
            lines.bundle("1-1：A\n1-2：B\n\n2-1：1分ほど走ったね。", 3),
        )
        assertEquals(listOf("12月になりました。", "B"), lines.chats("1：12月になりました。\n2：B", 3))
    }

    /** Seen on 2026-12-03 in Chinese: a bundle written as 「1：」 and 「続き：」, and 「続き：」 was read out. */
    @Test
    fun `a bundle in 「1：」 with 「続き：」 is topics in parts, and 「続き：」 is no words in a chat`() {
        assertEquals(
            listOf(Topic(listOf("凉下来了。", "空气清新。")), Topic(listOf("路上挺安静的。", "时间变慢了。")), Topic(listOf("走了0.2公里。"))),
            lines.bundle("1：凉下来了。\n続き：空气清新。\n\n2：路上挺安静的。\n\n続き：时间变慢了。\n\n3：走了0.2公里。", 3),
        )
        assertEquals(listOf("A。B。", "C"), lines.chats("1：A。\n続き：B。\n2：C", 3))
        assertEquals(listOf(Topic(listOf("A")), Topic(listOf("B"))), lines.bundle("1：A\n2：B", 3))
    }

    /** Seen on 2026-12-26 in English: «continuation: It's a great place…» was read out. */
    @Test
    fun `a 「続き：」 put into the narration's language is a mark, and its words without a colon are words`() {
        val g = lines.guide("Nakamise is a shopping street.\n\ncontinuation: It opened in the Edo period.\n\nContinuation: It is lively today.")
        assertEquals("Nakamise is a shopping street.", g.text)
        assertEquals(listOf("It opened in the Edo period.", "It is lively today."), g.more)
        assertEquals(listOf("街上很热闹。"), lines.guide("这里是仲见世。\n继续：街上很热闹。").more)
        assertEquals(listOf("거리는 활기찹니다."), lines.guide("나카미세입니다.\n계속: 거리는 활기찹니다.").more)
        assertEquals("A gate.\nContinued work keeps it red.", lines.guide("A gate.\nContinued work keeps it red.").text)
    }

    /** Seen on 2026-12-01: in Chinese, the AI wrote 「续き：」 and it was read out. */
    @Test
    fun `a more written in Chinese characters is a mark too`() {
        val g = lines.guide("这里就是隅田公园。\n\n续き：过去有渡船码头。\n續き：最北端有一座小山丘。\n【続き】还有一个。")
        assertEquals("这里就是隅田公园。", g.text)
        assertEquals(listOf("过去有渡船码头。", "最北端有一座小山丘。", "还有一个。"), g.more)
    }

    /** Seen on the emulator on 2026-12-29: the mark was read out in the narration. */
    @Test
    fun `a 「続き：」 written on in a line after a sentence is a mark too`() {
        assertEquals(
            TalkLines.Guide("今も古い町の風情が大切にされています。", listOf("寺の鐘の音も特徴です。", "二つ目。")),
            lines.guide("今も古い町の風情が大切にされています。続き：寺の鐘の音も特徴です。【続き】：二つ目。"),
        )
        assertEquals(TalkLines.Guide("A gate.", listOf("It is red.")), lines.guide("A gate. Continuation: It is red."))
        assertEquals(TalkLines.Guide("这里是仲见世。", listOf("街上很热闹。")), lines.guide("这里是仲见世。继续：街上很热闹。"))
        // Words, not a mark: without its colon, or in the middle of a sentence.
        for (words in listOf("参道です。続きは門の先にあります。", "話の続き：それは門の先です。")) {
            assertEquals(TalkLines.Guide(words, emptyList()), lines.guide(words))
        }
        assertEquals(listOf("星がきれいです。風もおだやかです。"), lines.chats("1：星がきれいです。続き：風もおだやかです。", 1))
        assertEquals(listOf(TalkLines.Topic(listOf("星がきれいです。風もおだやかです。", "二段目。"))), lines.bundle("1-1：星がきれいです。続き：風もおだやかです。\n1-2：二段目。", 3))
    }

    @Test
    fun `chats and narrations read as before`() {
        assertEquals(listOf("A", "B"), lines.chats("1：A\n2：B", 3))
        assertEquals(listOf("A", "B", "C"), lines.chats("A\nB\nC", 3))
        assertEquals(TalkLines.Guide("1.5kmほど歩きました。", emptyList()), lines.guide("1.5kmほど歩きました。"))
    }
}
