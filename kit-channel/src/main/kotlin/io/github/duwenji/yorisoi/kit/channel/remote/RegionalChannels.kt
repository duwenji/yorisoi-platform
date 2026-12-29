package io.github.duwenji.yorisoi.kit.channel.remote

import io.github.duwenji.yorisoi.core.format.ListedChannel
import io.github.duwenji.yorisoi.core.format.material.Regions
import io.github.duwenji.yorisoi.core.text.AppLanguage

/**
 * A channel of a list the user added whose region the device is in (REQ-REGIONAL-CHANNELS F-1).
 *
 * @param prefix the longest of the channel's `regions` the place's geohash starts with
 * @param installed whether it can be switched to without taking it in first
 */
data class RegionalChannel(val providerId: String, val channel: ListedChannel, val prefix: String, val installed: Boolean) {
    /** Whether the region is narrow enough to tell the user about (D-6): five letters or more, about 5km across. */
    val notifies: Boolean get() = prefix.length >= RegionalChannels.NOTICE_MIN_PREFIX
}

/** Where a listed channel stands from the place the device is (REQ-REGIONAL-CHANNELS F-17・F-22). */
enum class ChannelArea {
    /** Its region holds the place. */
    HERE,
    /** It has no region, or the place isn't known yet. */
    ANYWHERE,
    /** It has a region, and the place is outside it. */
    ELSEWHERE,
}

/**
 * How a channel shows in the lists (REQ-REGIONAL-CHANNELS D-14・D-15).
 *
 * @param limited it has a region (「地域限定」), wherever the place is
 */
data class ChannelPlace(val limited: Boolean, val area: ChannelArea) {
    /** The place is outside its region (「範囲の外」). */
    val outside: Boolean get() = area == ChannelArea.ELSEWHERE

    companion object {
        /** A channel with no region, such as a built-in one. */
        val ANYWHERE = ChannelPlace(limited = false, area = ChannelArea.ANYWHERE)
    }
}

/**
 * Finds the regional channels for a place (REQ-REGIONAL-CHANNELS D-1・F-1・F-2): on the device, from the lists
 * already taken in, so the place isn't sent anywhere (N-1). The lists are already narrowed to this app's
 * activities ([ChannelSync.providers], D-7).
 */
object RegionalChannels {
    /** The shortest prefix the user is told about (D-6). Shorter regions only lead the choice. */
    const val NOTICE_MIN_PREFIX = 5

    /** The longest prefix a list may give (the management system takes 1–8 letters). */
    private const val PRECISION = 8

    /** Listed statuses a channel can be used from: taken in already, or to be taken in now. */
    private val USABLE = setOf(ListedStatus.AVAILABLE, ListedStatus.INSTALLED, ListedStatus.UPDATE_PENDING)

    /** The place as the geohash the regions are matched against, or null when it isn't known yet (F-22). */
    fun here(lat: Double?, lon: Double?): String? =
        if (lat == null || lon == null) null else Regions.geohash(lat, lon, PRECISION)

    /**
     * Where a channel with [regions] stands from [here] (F-17): any length of prefix counts, unlike the notices
     * (D-6). While [here] isn't known, a regional channel is with those usable anywhere, never outside (F-22).
     */
    fun place(regions: List<String>, here: String?): ChannelPlace {
        val own = regions.filter { it.isNotEmpty() }
        if (own.isEmpty()) return ChannelPlace.ANYWHERE
        val area = when {
            here == null -> ChannelArea.ANYWHERE
            own.any { here.startsWith(it) } -> ChannelArea.HERE
            else -> ChannelArea.ELSEWHERE
        }
        return ChannelPlace(limited = true, area = area)
    }

    /**
     * Where each channel of the lists stands from [here], as `providerId/channelId` (as a station in use is
     * named). Every list counts, switched off or expired too, so a channel taken in from it is still marked.
     */
    fun places(providers: List<ProviderView>, here: String?): Map<String, ChannelPlace> =
        providers.flatMap { p -> p.channels.map { v -> "${p.record.id}/${v.channel.id}" to place(v.channel.regions, here) } }.toMap()

    /** The regional channels at [lat], [lon], the narrowest region first, then by name (D-8). */
    fun near(lat: Double, lon: Double, providers: List<ProviderView>): List<RegionalChannel> {
        val here = Regions.geohash(lat, lon, PRECISION)
        return providers.filter { it.record.enabled && it.listValid }.flatMap { p ->
            p.channels.filter { it.status in USABLE }.mapNotNull { v ->
                v.channel.regions.filter { it.isNotEmpty() && here.startsWith(it) }.maxByOrNull { it.length }
                    ?.let { RegionalChannel(p.record.id, v.channel, it, v.installed != null) }
            }
        }.sortedWith(compareByDescending<RegionalChannel> { it.prefix.length }.thenBy { it.channel.name })
    }
}

/** Where the days the user was told of each channel are kept (REQ-REGIONAL-CHANNELS F-10). */
interface RegionalNoticeStore {
    /** The day ([java.time.LocalDate] as text) the user was last told of [key], or null. */
    fun lastNoticed(key: String): String?
    fun noticed(key: String, day: String)
}

/** What to tell when entering a region (REQ-REGIONAL-CHANNELS F-8・F-9): one channel, and how many others match. */
data class RegionalNotice(val channel: RegionalChannel, val others: Int) {
    /**
     * The fixed line in [language], shown on a card and read out (D-9, REQ-LANGUAGES F-11): no AI, and nothing
     * the publisher wrote but the name, in [language] too where the channel offers it.
     */
    fun text(language: AppLanguage): String {
        val name = channel.channel.name(language.tag)
        return when (language) {
            AppLanguage.JA -> "この地域には「$name」のチャンネルがあります。" +
                (if (others > 0) "ほかに${others}つあります。" else "") + "チャンネルの選択から使えます。"
            AppLanguage.EN -> "This area has a channel, “$name”." +
                (if (others == 1) " There is one more." else if (others > 1) " There are $others more." else "") +
                " You can choose it from the channels."
            AppLanguage.ZH_HANS -> "这一带有「$name」频道。" +
                (if (others > 0) "另外还有${others}个。" else "") + "可以在频道选择中使用。"
            AppLanguage.KO -> "이 지역에는 「$name」 채널이 있습니다." +
                (if (others > 0) " 그 밖에 ${others}개가 더 있습니다." else "") + " 채널 선택에서 사용할 수 있습니다."
        }
    }
}

/**
 * Decides when to tell the user of a regional channel (REQ-REGIONAL-CHANNELS D-3・D-6・D-8・F-8・F-10): once a day
 * a channel and one an outing (a walk or a ride), only for narrow regions, never for the channel in use.
 */
class RegionalNotices(private val store: RegionalNoticeStore) {
    /**
     * What to tell now, or null: the narrowest region's channel not told of today and not in use, among [near].
     *
     * @param inUse the station in use, as `providerId/channelId` (a version after `@` is ignored), or null for a built-in one
     * @param today the device's date, as [java.time.LocalDate] text
     * @param toldThisOuting a notice was already given on this walk or ride; the next channel waits for the next one
     */
    fun due(near: List<RegionalChannel>, inUse: String?, today: String, toldThisOuting: Boolean = false): RegionalNotice? {
        if (toldThisOuting) return null
        val using = inUse?.substringBefore('@')
        val candidates = near.filter { it.notifies && key(it) != using }
        val first = candidates.firstOrNull { store.lastNoticed(key(it)) != today } ?: return null
        return RegionalNotice(first, candidates.size - 1)
    }

    /** Remembers that [notice] was given on [today], so its channel isn't told again that day (F-10). */
    fun told(notice: RegionalNotice, today: String) = store.noticed(key(notice.channel), today)

    companion object {
        /** A regional channel as `providerId/channelId`, as a station in use is named. */
        fun key(c: RegionalChannel): String = "${c.providerId}/${c.channel.id}"
    }
}
