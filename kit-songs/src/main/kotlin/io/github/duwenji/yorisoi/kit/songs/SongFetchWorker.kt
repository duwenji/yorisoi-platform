package io.github.duwenji.yorisoi.kit.songs

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** What the app gives the songs' background work ([SongFetchWorker]); the app's `Application` is it. */
interface SongHost {
    val songs: SongLibrary

    /** The user lets the songs play (and whatever else the app asks of it, such as chats being on). */
    fun songsWanted(): Boolean

    /** The songs the channel in use names in its cues (API-CHANNEL-PACKAGE「場所と結んだ歌」): kept in any season. */
    fun songsNamed(): Set<String> = emptySet()

    /** A walk or ride is on: nothing is fetched then (platform REQ-NEARBY-TALK AS-1). */
    fun outingOn(): Boolean

    /** Counts the season's songs kept on the device, after a fetch. */
    fun countSongs()

    /** The season's songs kept on the device, as last counted. */
    fun songsKeptNow(): Int
}

/**
 * The season's songs (platform API-SONGS): the catalog once a day and the sounds not kept yet, and
 * soon after the app starts when the device has none of the season (REQ-KOYOMI F-40). On a network that isn't metered,
 * or on any when the user lets the songs come over mobile data (REQ-NEARBY-TALK F-33, D-18); with the
 * battery not low. Never during a walk or ride (AS-1): then it tries again later.
 */
class SongFetchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val host = applicationContext as SongHost
        if (!host.songsWanted()) return Result.success()
        if (host.outingOn()) return Result.retry()
        if (!host.songs.refresh(force = host.songs.catalog == null)) return Result.retry()
        Log.i(TAG, "Fetched ${host.songs.prefetch(host.songsNamed()) { host.outingOn() }} songs")
        host.countSongs()
        // Still none of the season, or one the channel names isn't here (the network dropped, a sound didn't match): try again later.
        return if (host.songsKeptNow() > 0 && !host.songs.lacks(host.songsNamed())) Result.success() else Result.retry()
    }

    companion object {
        private const val TAG = "SongFetch"
        private const val FIRST = "yorisoi-songs-first"
        private const val DAILY = "yorisoi-songs-daily"

        /** The names the apps' own workers were asked under, before this one: their work is taken away. */
        private val OLD = listOf("songs-first", "songs-daily")

        /**
         * The work asked for at start-up waits this long before it may run (REQ-KOYOMI F-40). WorkManager starts a job
         * on the main thread, which the app's start keeps busy: a job due at once had to wait and the system called the
         * app not responding, the first start after an install above all.
         */
        const val STARTUP_DELAY_MS = 30_000L

        private fun constraints(mobileData: Boolean) = Constraints.Builder()
            .setRequiredNetworkType(if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()

        /**
         * Once a day, and once soon when [kept] (the season's songs on the device) is none, or when the
         * channel names one that isn't there ([lacksNamed]). Asked again whenever the settings change, so the network
         * waited for follows [mobileData], or the songs the channel names do.
         */
        fun schedule(context: Context, kept: Int, mobileData: Boolean, lacksNamed: Boolean = false) {
            val work = WorkManager.getInstance(context)
            OLD.forEach(work::cancelUniqueWork)
            val daily = PeriodicWorkRequestBuilder<SongFetchWorker>(1, TimeUnit.DAYS).setConstraints(constraints(mobileData))
                .setInitialDelay(STARTUP_DELAY_MS, TimeUnit.MILLISECONDS).build()
            work.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.UPDATE, daily)
            if (kept > 0 && !lacksNamed) return
            // Tried again every 15 minutes, not doubling, so a long walk or ride doesn't push the fetch far past it.
            val first = OneTimeWorkRequestBuilder<SongFetchWorker>().setConstraints(constraints(mobileData))
                .setInitialDelay(STARTUP_DELAY_MS, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES).build()
            work.enqueueUniqueWork(FIRST, ExistingWorkPolicy.REPLACE, first)
        }
    }
}
