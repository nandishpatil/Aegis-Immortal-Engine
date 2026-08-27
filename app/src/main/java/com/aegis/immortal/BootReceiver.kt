package com.aegis.immortal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.i("AegisWatchdog", "System Broadcast Intercepted: $action")

        // 1. If Wi-Fi state changed and was turned off, auto-enable it
        if (action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
            val wifiState = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
            if (wifiState == WifiManager.WIFI_STATE_DISABLED || wifiState == WifiManager.WIFI_STATE_DISABLING) {
                WifiGuardianHelper.forceEnableWifi(context, showPanelIfBlocked = false)
            }
        }

        // 2. Immediate revival on Boot, Unlock, Screen On/Off, or Watchdog Ping
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_SCREEN_OFF ||
            action == Intent.ACTION_SCREEN_ON ||
            action == Intent.ACTION_USER_PRESENT ||
            action == "com.aegis.immortal.WATCHDOG_PING") {

            // Ensure Wi-Fi is on
            WifiGuardianHelper.forceEnableWifi(context, showPanelIfBlocked = false)

            // Launch Sticky Foreground Service
            val serviceIntent = Intent(context, ImmortalForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    context.startForegroundService(serviceIntent)
                } catch (e: Exception) {
                    context.startService(serviceIntent)
                }
            } else {
                context.startService(serviceIntent)
            }
        }
    }
}
