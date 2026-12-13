package com.gng.gateway.worker

import android.content.Context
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
import com.gng.gateway.GngApp
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

object UploadScheduler {
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Chạy ngay khi có mạng. APPEND_OR_REPLACE để event mới đến lúc worker đang chạy vẫn được xử lý. */
    fun enqueueNow(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<NotificationUploadWorker>()
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("gng_upload_now", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Hẹn giờ cho lần retry kế tiếp (WorkManager tự giữ qua reboot/process death). */
    fun scheduleAt(ctx: Context, atMs: Long) {
        val delay = (atMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val req = OneTimeWorkRequestBuilder<NotificationUploadWorker>()
            .setConstraints(net)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("gng_upload_delayed", ExistingWorkPolicy.REPLACE, req)
    }

    /** Lưới an toàn: 15 phút/lần quét queue + dọn retention. */
    fun ensurePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<NotificationUploadWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("gng_periodic", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class NotificationUploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as GngApp).container
        return try {
            val out = c.processor.drain()
            val days = c.settings.current.retentionDays
            c.repository.cleanupSentBefore(System.currentTimeMillis() - days * 86_400_000L)
            out.nextWakeAt?.let { UploadScheduler.scheduleAt(applicationContext, it) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
