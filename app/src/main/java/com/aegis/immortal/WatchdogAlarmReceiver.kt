package com.aegis.immortal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

class WatchdogAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Log.i("AegisWatchdog", "Watchdog Resurrection Heartbeat Triggered")

        // 1. Ensure Wi-Fi is enabled via Multi-layer Guardian
        WifiGuardianHelper.forceEnableWifi(context, showPanelIfBlocked = false)

        // 2. Ensure Foreground Service is running (with screen-off wake support)
        val serviceIntent = Intent(context, ImmortalForegroundService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e("AegisWatchdog", "Failed to start service from alarm receiver", e)
        }

        // 3. Reschedule Next Watchdog Alarm in 15 seconds (Continuous Infallible Loop)
        scheduleNextWatchdog(context)
    }

    companion object {
        fun scheduleNextWatchdog(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, WatchdogAlarmReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pendingIntent = PendingIntent.getBroadcast(context, 9901, intent, flags)

            val triggerTime = System.currentTimeMillis() + 15000 // 15 seconds
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
            } catch (e: SecurityException) {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        }
    }
}
