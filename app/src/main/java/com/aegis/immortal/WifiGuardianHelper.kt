package com.aegis.immortal

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.lang.reflect.Method

object WifiGuardianHelper {
    private const val TAG = "WifiGuardian"

    fun isWifiEnabled(context: Context): Boolean {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.isWifiEnabled == true
        } catch (e: Exception) {
            false
        }
    }

    fun openWifiSettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val panelIntent = Intent(Settings.Panel.ACTION_WIFI).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(panelIntent)
            } else {
                val settingsIntent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
            }
        } catch (e: Exception) {
            try {
                val settingsIntent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to open Wi-Fi settings", ex)
            }
        }
    }

    /**
     * Executes multi-layer strategy to turn on Wi-Fi:
     * 1. Direct API (Unrestricted when targetSdk <= 28)
     * 2. Reflection on hidden IWifiManager/WifiManager API
     * 3. Shell / Root execution (svc wifi enable / cmd connectivity set-wifi-enabled enabled)
     * 4. Floating Settings Panel fallback (if running on Android 10+ without root)
     */
    fun forceEnableWifi(context: Context, showPanelIfBlocked: Boolean = false): Boolean {
        val appContext = context.applicationContext

        if (isWifiEnabled(appContext)) {
            Log.i(TAG, "Wi-Fi is already active.")
            return true
        }

        // Layer 1: Direct WifiManager API (Permitted when targetSdk <= 28)
        try {
            @Suppress("DEPRECATION")
            val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager != null) {
                @Suppress("DEPRECATION")
                val success = wifiManager.setWifiEnabled(true)
                if (success || isWifiEnabled(appContext)) {
                    Log.i(TAG, "Layer 1: Wi-Fi enabled via direct WifiManager API")
                    return true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Layer 1 direct API failed: ${e.message}")
        }

        // Layer 2: Shell / Root commands
        try {
            val commands = listOf(
                arrayOf("su", "-c", "svc wifi enable"),
                arrayOf("su", "-c", "cmd connectivity set-wifi-enabled enabled"),
                arrayOf("svc", "wifi", "enable"),
                arrayOf("cmd", "connectivity", "set-wifi-enabled", "enabled")
            )
            for (cmd in commands) {
                try {
                    val process = Runtime.getRuntime().exec(cmd)
                    process.waitFor()
                    if (isWifiEnabled(appContext)) {
                        Log.i(TAG, "Layer 2: Wi-Fi enabled via shell command: ${cmd.joinToString(" ")}")
                        return true
                    }
                } catch (e: Exception) {}
            }
        } catch (e: Exception) {
            Log.w(TAG, "Layer 2 shell execution failed: ${e.message}")
        }

        // Layer 3: Reflection on hidden setWifiEnabled
        try {
            val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE)
            if (wifiManager != null) {
                val method: Method = wifiManager.javaClass.getMethod("setWifiEnabled", Boolean::class.javaPrimitiveType)
                method.invoke(wifiManager, true)
                if (isWifiEnabled(appContext)) {
                    Log.i(TAG, "Layer 3: Wi-Fi enabled via reflection")
                    return true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Layer 3 reflection failed: ${e.message}")
        }

        // Layer 4: Interactive Floating Panel (Android 10+)
        if (showPanelIfBlocked) {
            openWifiSettings(context)
        }

        return isWifiEnabled(appContext)
    }
}
