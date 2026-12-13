package com.gng.gateway.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gng.gateway.GngApp

/**
 * Sau reboot: nếu user đã bật Keep-alive thì khởi động lại FGS
 * và nhắc WorkManager xử lý queue còn trong Room.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? GngApp ?: return
        val settings = app.container.settings.current
        if (settings.keepAliveEnabled) {
            KeepAliveService.start(context.applicationContext)
        }
        UploadScheduler.ensurePeriodic(context.applicationContext)
        UploadScheduler.enqueueNow(context.applicationContext)
    }
}
