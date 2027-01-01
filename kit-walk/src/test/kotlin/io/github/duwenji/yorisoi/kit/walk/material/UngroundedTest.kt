package io.github.duwenji.yorisoi.kit.walk.material

import io.github.duwenji.yorisoi.kit.channel.material.MaterialResult.Reason
import io.github.duwenji.yorisoi.kit.channel.material.MaterialResult.Unavailable
import io.github.duwenji.yorisoi.kit.channel.material.Subject
import io.github.duwenji.yorisoi.kit.geo.Poi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The fixed line where the AI had nothing to go on (platform TALK-QUALITY P-4). */
class UngroundedTest {
    private val bridge = PoiSubject(Poi("way/1", "架空陸橋", 35.0, 139.0, "橋", emptyMap()), 30)
    private val nothing = Unavailable(Reason.UNGROUNDED)

    @Test
    fun `a spot and a named point are said by name`() {
        assertEquals("架空陸橋です。", ungroundedLine(bridge, nothing))
        assertEquals("架空の辻です。", ungroundedLine(Subject.Point(35.0, 139.0, 40, name = "架空の辻"), nothing))
    }

    @Test
    fun `a point without a name has no line`() = assertNull(ungroundedLine(Subject.Point(35.0, 139.0, 40), nothing))

    @Test
    fun `any other reason keeps the line it had`() {
        for (r in Reason.entries - Reason.UNGROUNDED) assertNull(r.name, ungroundedLine(bridge, Unavailable(r)))
        assertNull(ungroundedLine(bridge, null))
    }
}
