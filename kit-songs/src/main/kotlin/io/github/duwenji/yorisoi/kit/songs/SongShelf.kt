package io.github.duwenji.yorisoi.kit.songs

import io.github.duwenji.yorisoi.core.text.localized

/** The season's songs on the device now (platform REQ-KOYOMI F-40, F-41). */
object SongShelf {
    /** How many songs of the season at [now] (or of all seasons) are kept whole on the device. */
    fun keptNow(library: SongLibrary, now: Long): Int {
        val season = SongSeason.now(now)
        return library.catalog?.songs.orEmpty().count { (season in it.seasons || "all" in it.seasons) && library.fileOf(it) != null }
    }

    /** The line under the settings' switch; [mobileData]: the songs come over mobile data too (REQ-NEARBY-TALK F-33). */
    fun line(kept: Int, mobileData: Boolean = false): String = when {
        kept > 0 -> localized("今の季節の曲: $kept 曲", "Songs of this season: $kept", "当季歌曲：$kept 首", "지금 계절의 곡: ${kept}곡")
        mobileData -> localized(
            "まだ取っていません（通信できるときに取ります）", "Not fetched yet (fetched when online)", "尚未获取（可以联网时获取）", "아직 받지 않았습니다(통신할 수 있을 때 받습니다)",
        )
        else -> localized(
            "まだ取っていません（Wi-Fi のときに取ります）", "Not fetched yet (fetched on Wi-Fi)", "尚未获取（连接 Wi-Fi 时获取）", "아직 받지 않았습니다(Wi-Fi일 때 받습니다)",
        )
    }
}
