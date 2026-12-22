package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationLinesTest {
    @Test
    fun `the way starts with where and how long`() {
        assertEquals("麺屋さくらへ道を出しました。北西へ 300 メートル、歩いて 4 分ほどです。", RequestLines.destinationStarted("麺屋さくら", 310.0, 315.0, Mover.WALK, AppLanguage.JA))
        assertEquals("麺屋さくらへ道を出しました。北西へ 300 メートル、自転車で 2 分ほどです。", RequestLines.destinationStarted("麺屋さくら", 310.0, 315.0, Mover.CYCLE, AppLanguage.JA))
        assertEquals("I've drawn the way to Sakura. 300 meters to the northwest, about 4 min on foot.", RequestLines.destinationStarted("Sakura", 310.0, 315.0, Mover.WALK, AppLanguage.EN))
        assertEquals("トイレへ道を出しました。東へ 60 メートルです。", RequestLines.destinationStarted("トイレ", 60.0, 90.0, Mover.WALK, AppLanguage.JA))
    }

    @Test
    fun `near, arrived, strayed and left`() {
        assertEquals("麺屋さくらまで、あと 100 メートルです。北の方向です。", RequestLines.destinationNear("麺屋さくら", 98.0, 5.0, AppLanguage.JA))
        assertEquals("离麺屋さくら还有100米，在北方向。", RequestLines.destinationNear("麺屋さくら", 98.0, 5.0, AppLanguage.ZH_HANS))
        assertEquals("麺屋さくらに着きました。", RequestLines.destinationArrived("麺屋さくら", language = AppLanguage.JA))
        assertEquals("麺屋さくらは、東へ 200 メートルです。", RequestLines.destinationRerouted("麺屋さくら", 210.0, 80.0, AppLanguage.JA))
        assertEquals("麺屋さくらへの道を消しました。", RequestLines.destinationLeft("麺屋さくら", AppLanguage.JA))
    }
}
