package io.github.duwenji.yorisoi.kit.geo

import android.content.Context
import android.util.Log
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

/** What the app gives the search ahead along the frequent ways ([WayPrefetchWorker]); the app's `Application` is it. */
interface WayPrefetchHost {
    val spots: SpotRepository
    val ways: FrequentWayStore

    /** A walk or ride is on: nothing is searched then. */
    fun outingOn(): Boolean
}

/**
 * Searches ahead along the frequent ways (platform REQ-FREQUENT-WAYS F-6〜F-8, D-9): once a day, and
 * once right after a walk or ride, so the way back is kept at the place gone to. Only on a network that isn't
 * metered, with the battery not low, and never during a walk or ride.
 */
class WayPrefetchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val host = applicationContext as WayPrefetchHost
        if (host.outingOn()) return Result.success()
        // The ways gone along last first: the likeliest to be gone along next.
        val ways = host.ways.ways.value.map { it.points }
        val searches = host.spots.prefetch(ways)
        Log.i(TAG, "Searched ahead $searches times along ${ways.size} ways")
        return Result.success()
    }

    companion object {
        private const val TAG = "WayPrefetch"
        private const val DAILY = "yorisoi-way-prefetch-daily"
        private const val AFTER = "yorisoi-way-prefetch-after"

        /** The names the apps' own workers were asked under, before this one: their work is taken away. */
        private val OLD = listOf("way-prefetch-daily", "way-prefetch-after-walk", "way-prefetch-after-ride")

        /** As the songs' start-up work: WorkManager starts a job on the busy main thread (REQ-KOYOMI F-40). */
        private const val STARTUP_DELAY_MS = 30_000L

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()

        /** Once a day, from the app's start on. */
        fun scheduleDaily(context: Context) {
            val work = WorkManager.getInstance(context)
            OLD.forEach(work::cancelUniqueWork)
            val request = PeriodicWorkRequestBuilder<WayPrefetchWorker>(1, TimeUnit.DAYS).setConstraints(constraints)
                .setInitialDelay(STARTUP_DELAY_MS, TimeUnit.MILLISECONDS).build()
            work.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Once, after a walk or ride, when the network allows. */
        fun afterOuting(context: Context) {
            val request = OneTimeWorkRequestBuilder<WayPrefetchWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(AFTER, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
