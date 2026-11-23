package com.safedrive.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires when a manual Drive Mode's time limit is reached. Not exported: only our own alarm sends it. */
class DriveModeTimeoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DriveModeController.onTimeoutAlarm(context)
    }

    companion object {
        /** Inexact but works in Doze; a few minutes late is fine. No exact-alarm permission needed. */
        fun schedule(context: Context, at: Long) {
            context.getSystemService(AlarmManager::class.java)
                ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context))
        }

        fun cancel(context: Context) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
        }

        private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, DriveModeTimeoutReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
