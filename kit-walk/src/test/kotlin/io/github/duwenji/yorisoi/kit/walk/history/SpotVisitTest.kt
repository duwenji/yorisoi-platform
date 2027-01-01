package io.github.duwenji.yorisoi.kit.walk.history

import io.github.duwenji.yorisoi.core.format.SpotKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which earlier visits count as having told of the spot (platform TALK-QUALITY P-4). */
class SpotVisitTest {
    private fun visit(remark: String?, name: String = "架空寺", category: String = SpotKind.TEMPLE.category) =
        SpotVisit("node/1", name, category, 0, remark, 35.7, 139.7, "standard")

    @Test
    fun `a visit said with the fixed line alone didn't tell of the spot`() {
        assertFalse(visit("架空寺です。").told)
        assertFalse(visit("架空、カフェです。", "架空", "カフェ").told)
        // In whichever language the walk was.
        assertFalse(visit("This is 架空寺.").told)
    }

    @Test
    fun `a visit with a narration told of it`() {
        assertTrue(visit("架空寺です。江戸時代に開かれました。").told)
        // Whatever an older record lacks counts as told.
        assertTrue(visit(null).told)
    }
}
