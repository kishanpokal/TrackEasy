package com.kishan.trackeasy.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kishan.trackeasy.notifications.DailyNotificationWorker

/**
 * BootReceiver
 *
 * Re-schedules notification workers after reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action in listOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                "android.intent.action.QUICKBOOT_POWERON"
            )
        ) {
            Log.d("BootReceiver", "Reboot / update detected")

            // 🔁 Re-schedule DAILY notifications only
            DailyNotificationWorker.schedule(context)
        }
    }
}
