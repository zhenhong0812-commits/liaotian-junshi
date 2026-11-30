package com.hoozhenhong.junshi.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hoozhenhong.junshi.ai.Junshi
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.notif.Notifier
import java.util.Calendar
import java.util.concurrent.TimeUnit

object Schedules {
    const val RETENTION_DAYS = 30

    fun ensure(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(
            "cleanup", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            "weekly_review", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReviewWorker>(7, TimeUnit.DAYS)
                .setInitialDelay(msUntilSundayNight(), TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    /** 下一个星期日晚上 9 点 */
    private fun msUntilSundayNight(): Long {
        val now = Calendar.getInstance()
        val next = (now.clone() as Calendar).apply {
            set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
            set(Calendar.HOUR_OF_DAY, 21); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.WEEK_OF_YEAR, 1)
        }
        return next.timeInMillis - now.timeInMillis
    }

    /** 这一周的起点（星期一 0 点） */
    fun weekStart(at: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
        timeInMillis = at
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis > at) add(Calendar.WEEK_OF_YEAR, -1)
    }.timeInMillis
}

class CleanupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Db.get(applicationContext).deleteOlderThan(System.currentTimeMillis() - Schedules.RETENTION_DAYS * 86_400_000L)
        return Result.success()
    }
}

class ReviewWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val start = Schedules.weekStart()
        val end = start + 7 * 86_400_000L
        val msgs = Db.get(applicationContext).messagesBetween(start, end)
        if (msgs.isEmpty()) return Result.success()
        return runCatching {
            Junshi.weeklyReview(applicationContext, start, end)
            Notifier.showReviewReady(applicationContext)
            Result.success()
        }.getOrElse { if (runAttemptCount < 2) Result.retry() else Result.success() }
    }
}
