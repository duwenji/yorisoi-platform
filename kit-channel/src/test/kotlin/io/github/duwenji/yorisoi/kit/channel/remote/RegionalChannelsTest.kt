package io.github.duwenji.yorisoi.kit.channel.remote

import io.github.duwenji.yorisoi.core.format.FileRef
import io.github.duwenji.yorisoi.core.format.ListedChannel
import io.github.duwenji.yorisoi.core.format.PackageRef
import io.github.duwenji.yorisoi.core.format.material.Regions
import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** REQ-REGIONAL-CHANNELS F-1・F-2・F-8・F-10・F-17・F-22, D-3・D-6・D-8. */
class RegionalChannelsTest {
    // 浅草寺の本堂のあたり.
    private val lat = 35.7148
    private val lon = 139.7967
    private val here = Regions.geohash(lat, lon, 8)

    private fun listed(id: String, name: String, regions: List<String>, names: Map<String, String> = emptyMap()) = ListedChannel(
        id = id, version = 1, publisher = "sg1test", publisherName = "提供者", publisherChange = null,
        name = name, summary = "", description = null, lang = listOf("ja"), tags = emptyList(), regions = regions,
        icon = FileRef("https://example.com/i.png", "0"), pkg = PackageRef("https://example.com/p.zip", "0", 1, 1),
        approvedAt = Instant.EPOCH, media = emptyList(), resourcesSize = 0, activities = listOf("walk"),
        genres = emptyList(), requires = emptyList(), minAppVersions = emptyMap(), names = names,
    )

    private fun provider(id: String, vararg views: ListedView, enabled: Boolean = true, valid: Boolean = true) = ProviderView(
        record = ProviderRecord(id = id, url = "https://example.com", enabled = enabled), name = id, listValid = valid,
        expiresAt = null, channels = views.toList(), gone = emptyList(),
    )

    private fun view(c: ListedChannel, status: ListedStatus = ListedStatus.AVAILABLE) = ListedView(
        c, status, if (status == ListedStatus.AVAILABLE) null else InstalledChannel("p", c.id, 1, "sg1test", "0"),
    )

    private val asakusa = listed("asakusa-guide", "浅草界隈ガイド", listOf(here.take(5)))
    private val tokyo = listed("tokyo-walk", "東京さんぽ", listOf(here.take(3)))
    private val kamakura = listed("kamakura", "鎌倉", listOf("xn6h"))

    @Test
    fun `channels whose region the place is in, the narrowest first, and which may be told about`() {
        val near = RegionalChannels.near(lat, lon, listOf(provider("p", view(tokyo), view(kamakura), view(asakusa, ListedStatus.INSTALLED))))
        assertEquals(listOf("asakusa-guide", "tokyo-walk"), near.map { it.channel.id })
        assertTrue(near[0].notifies)
        assertTrue(near[0].installed)
        // A region of three letters leads the choice but isn't told about (D-6).
        assertFalse(near[1].notifies)
        assertFalse(near[1].installed)
    }

    @Test
    fun `channels that can't be used, lists switched off or expired, and channels without regions are left out`() {
        val noRegion = listed("anywhere", "どこでも", emptyList())
        assertTrue(RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa, ListedStatus.NEEDS_APP_UPDATE), view(noRegion)))).isEmpty())
        assertTrue(RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa), enabled = false))).isEmpty())
        assertTrue(RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa), valid = false))).isEmpty())
    }

    private class MemoryStore : RegionalNoticeStore {
        val days = mutableMapOf<String, String>()
        override fun lastNoticed(key: String) = days[key]
        override fun noticed(key: String, day: String) { days[key] = day }
    }

    @Test
    fun `a channel is told about once a day, not while in use, with how many others match`() {
        val second = listed("asakusa-food", "浅草のたべもの", listOf(here.take(6)))
        val near = RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa), view(second), view(tokyo))))
        val notices = RegionalNotices(MemoryStore())
        val first = notices.due(near, inUse = null, today = "2026-11-26")!!
        // The narrowest region's channel, and the other one that may be told about; the three-letter one doesn't count.
        assertEquals("asakusa-food", first.channel.channel.id)
        assertEquals(1, first.others)
        assertEquals("この地域には「浅草のたべもの」のチャンネルがあります。ほかに1つあります。チャンネルの選択から使えます。", first.text(AppLanguage.JA))
        notices.told(first, "2026-11-26")
        assertEquals("asakusa-guide", notices.due(near, null, "2026-11-26")!!.channel.channel.id)
        notices.told(notices.due(near, null, "2026-11-26")!!, "2026-11-26")
        assertNull(notices.due(near, null, "2026-11-26"))
        // The next day, again.
        assertEquals("asakusa-food", notices.due(near, null, "2026-11-27")!!.channel.channel.id)
        // Not the channel in use, named with its version as stations are.
        val only = RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa))))
        assertNull(notices.due(only, inUse = "p/asakusa-guide@3", today = "2026-11-28"))
    }

    @Test
    fun `one notice an outing, and the next channel on the next outing`() {
        val second = listed("asakusa-food", "浅草のたべもの", listOf(here.take(6)))
        val near = RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa), view(second))))
        val notices = RegionalNotices(MemoryStore())
        val first = notices.due(near, null, "2026-11-26", toldThisOuting = false)!!
        notices.told(first, "2026-11-26")
        assertNull(notices.due(near, null, "2026-11-26", toldThisOuting = true))
        // Another walk on the same day: the one not told of yet.
        assertEquals("asakusa-guide", notices.due(near, null, "2026-11-26", toldThisOuting = false)!!.channel.channel.id)
    }

    @Test
    fun `the notice in each of the app's languages, the channel's name as written`() {
        val near = RegionalChannels.near(lat, lon, listOf(provider("p", view(asakusa))))
        val one = RegionalNotice(near[0], 0)
        val three = RegionalNotice(near[0], 2)
        assertEquals("This area has a channel, “浅草界隈ガイド”. You can choose it from the channels.", one.text(AppLanguage.EN))
        assertEquals("This area has a channel, “浅草界隈ガイド”. There is one more. You can choose it from the channels.", RegionalNotice(near[0], 1).text(AppLanguage.EN))
        assertEquals("这一带有「浅草界隈ガイド」频道。另外还有2个。可以在频道选择中使用。", three.text(AppLanguage.ZH_HANS))
        assertEquals("이 지역에는 「浅草界隈ガイド」 채널이 있습니다. 그 밖에 2개가 더 있습니다. 채널 선택에서 사용할 수 있습니다.", three.text(AppLanguage.KO))
    }

    @Test
    fun `the channel is named in the language spoken, where it offers it`() {
        val named = listed("asakusa-guide", "浅草界隈ガイド", listOf(here.take(5)), names = mapOf("en" to "Asakusa Area Guide"))
        val notice = RegionalNotice(RegionalChannel("p", named, here.take(5), installed = false), 0)
        assertEquals("This area has a channel, “Asakusa Area Guide”. You can choose it from the channels.", notice.text(AppLanguage.EN))
        assertEquals("这一带有「浅草界隈ガイド」频道。可以在频道选择中使用。", notice.text(AppLanguage.ZH_HANS))
    }

    @Test
    fun `channels are here, anywhere or elsewhere, by any length of prefix`() {
        assertEquals(ChannelPlace(true, ChannelArea.HERE), RegionalChannels.place(listOf(here.take(5)), here))
        // Shorter than the notices allow (D-6), still here (F-17).
        assertEquals(ChannelPlace(true, ChannelArea.HERE), RegionalChannels.place(listOf("zz", here.take(2)), here))
        assertEquals(ChannelPlace(true, ChannelArea.ELSEWHERE), RegionalChannels.place(listOf("u4pru"), here))
        assertTrue(RegionalChannels.place(listOf("u4pru"), here).outside)
        assertEquals(ChannelPlace.ANYWHERE, RegionalChannels.place(emptyList(), here))
        assertEquals(ChannelPlace.ANYWHERE, RegionalChannels.place(listOf(""), here))
    }

    @Test
    fun `before the place is known, a regional channel is with the others and never outside`() {
        val p = RegionalChannels.place(listOf("u4pru"), RegionalChannels.here(null, null))
        assertEquals(ChannelPlace(true, ChannelArea.ANYWHERE), p)
        assertFalse(p.outside)
        assertEquals(here, RegionalChannels.here(lat, lon))
    }

    @Test
    fun `places of every list's channels, switched off lists too`() {
        val osaka = listed("osaka-walk", "大阪さんぽ", listOf("xn0m7"))
        val plain = listed("plain", "ふつう", emptyList())
        val places = RegionalChannels.places(
            listOf(provider("a", view(asakusa), view(plain)), provider("b", view(osaka, ListedStatus.INSTALLED), enabled = false)), here,
        )
        assertEquals(ChannelArea.HERE, places["a/asakusa-guide"]?.area)
        assertEquals(ChannelPlace.ANYWHERE, places["a/plain"])
        assertEquals(ChannelArea.ELSEWHERE, places["b/osaka-walk"]?.area)
    }
}
