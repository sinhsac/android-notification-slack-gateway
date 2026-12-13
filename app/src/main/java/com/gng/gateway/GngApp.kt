package com.gng.gateway

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.gng.gateway.data.local.AppDatabase
import com.gng.gateway.data.preferences.SettingsStore
import com.gng.gateway.data.repository.EventRepository
import com.gng.gateway.domain.RetryPolicy
import com.gng.gateway.domain.usecase.EnqueueNotificationUseCase
import com.gng.gateway.notification.NotificationParser
import com.gng.gateway.slack.SlackClient
import com.gng.gateway.slack.SlackMessageFormatter
import com.gng.gateway.worker.DeliveryProcessor
import com.gng.gateway.worker.KeepAliveService
import com.gng.gateway.worker.UploadScheduler

class AppContainer(ctx: Context) {
    private val db = Room.databaseBuilder(ctx, AppDatabase::class.java, "gng.db").build()
    val repository = EventRepository(db.eventDao())
    val settings = SettingsStore(ctx)
    val slack = SlackClient()
    val formatter = SlackMessageFormatter()
    val processor = DeliveryProcessor(repository, slack, formatter, RetryPolicy(), { settings.current })
    val enqueue = EnqueueNotificationUseCase({ settings.current }, repository, NotificationParser(), ctx.packageName)
}

class GngApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UploadScheduler.ensurePeriodic(this)
        UploadScheduler.enqueueNow(this) // sau process death/reboot: xử lý nốt queue còn trong Room
        if (container.settings.current.keepAliveEnabled) {
            KeepAliveService.start(this)
        }
    }
}
