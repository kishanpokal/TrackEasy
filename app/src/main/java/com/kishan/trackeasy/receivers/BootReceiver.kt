package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kishan.trackeasy.TrackEasyApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action in listOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                "android.intent.action.QUICKBOOT_POWERON"
            )) {
            // Re-schedule daily worker
            val app = context.applicationContext as? TrackEasyApplication
            app?.scheduleFirstDailyResetIfNeeded()
                ?: context.applicationContext.let {
                    // Fallback: just trigger via reflection or direct call
                    val workManager = androidx.work.WorkManager.getInstance(context)
                    // You can enqueue DailyResetWorker here if needed
                }
        }
    }
}