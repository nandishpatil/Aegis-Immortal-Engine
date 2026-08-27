package com.aegis.immortal

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class ImmortalForegroundService : Service() {

    companion object {
        private const val TAG = "ImmortalService"
        private const val CHANNEL_ID = "aegis_watchdog_channel"
        private const val NOTIFICATION_ID = 1337
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private var isRunning = false
    private var screenReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        // 1. Promote to Foreground Service immediately to satisfy AppOps foreground UID requirement
        try {
            val notification = createNotification()
            startForeground(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "startForeground error in onCreate: ${e.message}")
        }

        // 2. Safely acquire package-scoped partial WakeLock for screen-off execution
        acquireWakeLock()
        registerScreenAndWifiReceiver()
        WatchdogAlarmReceiver.scheduleNextWatchdog(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notification = createNotification()
            startForeground(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "startForeground error in onStartCommand: ${e.message}")
        }

        // Re-verify WakeLock and Wi-Fi status on every start command
        acquireWakeLock()
        ensureWifiActive()

        if (!isRunning) {
            isRunning = true
            startHeartbeatLoop()
        }

        // Reschedule watchdog alarm continually
        WatchdogAlarmReceiver.scheduleNextWatchdog(this)

        // START_STICKY instructs Android to recreate this service if killed by OS
        return START_STICKY
    }

    /**
     * Partial WakeLock ensures CPU stays alive even when device screen is turned off or locked.
     * Uses package-namespaced tag and defensive 10-minute lease window re-armed on heartbeats.
     */
    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "com.aegis.immortal:ImmortalScreenOffWakeLock"
                ).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                // 10-minute timeout lease prevents Android AppOps from flagging stuck wakelocks
                wakeLock?.acquire(10 * 60 * 1000L)
                Log.i(TAG, "Screen-off CPU WakeLock active")
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquisition handled: ${e.message}")
        }
    }

    /**
     * Automatically turn on Wi-Fi if turned off
     */
    fun ensureWifiActive() {
        WifiGuardianHelper.forceEnableWifi(this, showPanelIfBlocked = false)
    }

    private fun registerScreenAndWifiReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
            addAction("android.intent.action.PHONE_STATE")
        }

        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == Intent.ACTION_SCREEN_OFF) {
                    // Screen turned off: Re-acquire WakeLock to guarantee uninterrupted background execution
                    acquireWakeLock()
                    WatchdogAlarmReceiver.scheduleNextWatchdog(this@ImmortalForegroundService)
                } else if (action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
                    ensureWifiActive()
                } else if (action == TelephonyManager.ACTION_PHONE_STATE_CHANGED || action == "android.intent.action.PHONE_STATE") {
                    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                    if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                        if (CallGuardianHelper.isAutoAnswerEnabled(this@ImmortalForegroundService)) {
                            CallGuardianHelper.answerRingingCall(this@ImmortalForegroundService)
                        }
                    } else if (state == TelephonyManager.EXTRA_STATE_OFFHOOK) {
                        if (CallGuardianHelper.isAutoSpeakerEnabled(this@ImmortalForegroundService)) {
                            CallGuardianHelper.scheduleSpeakerphoneEnforcement(this@ImmortalForegroundService)
                        }
                    }
                }
            }
        }
        registerReceiver(screenReceiver, filter)
    }

    private fun startHeartbeatLoop() {
        serviceScope.launch {
            var tick = 0
            while (isActive) {
                // Background Keep-Alive Heartbeat tick every 5 seconds
                delay(5000)
                tick++

                // Re-arm WakeLock to ensure lock does not lapse
                acquireWakeLock()

                // Ensure Wi-Fi remains ON continuously
                ensureWifiActive()

                // Every 15 seconds, refresh the exact alarm resurrection trigger
                if (tick % 3 == 0) {
                    WatchdogAlarmReceiver.scheduleNextWatchdog(this@ImmortalForegroundService)
                }

                // Update notification text with live background indicator, screen-off keepalive and runtime uptime
                val mins = (tick * 5) / 60
                val secs = (tick * 5) % 60
                val uptimeStr = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"

                try {
                    val notification = createNotification("Active • Wi-Fi Guard ON • Screen-Off Safe (Uptime: $uptimeStr) #$tick")
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, notification)
                } catch (e: Exception) {}
            }
        }
    }

    // Auto-Resurrect Hook: If user swipes app from recents or task manager, schedule instant revival
    override fun onTaskRemoved(rootIntent: Intent?) {
        WatchdogAlarmReceiver.scheduleNextWatchdog(this)

        val restartServiceIntent = Intent(applicationContext, ImmortalForegroundService::class.java).apply {
            setPackage(packageName)
        }
        val restartPendingIntent = PendingIntent.getService(
            this,
            1,
            restartServiceIntent,
            PendingIntent.FLAG_ONE_SHOT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 1000,
                    restartPendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 1000,
                    restartPendingIntent
                )
            }
        } catch (e: Exception) {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 1000,
                restartPendingIntent
            )
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        try {
            screenReceiver?.let { unregisterReceiver(it) }
        } catch (e: Exception) {}
        try {
            wakeLock?.release()
        } catch (e: Exception) {}
        serviceScope.cancel()

        // When destroyed, arm the alarm receiver for immediate respawn
        WatchdogAlarmReceiver.scheduleNextWatchdog(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(statusText: String = "🟢 Immortal Sentinel Active • Wi-Fi Guard Armed"): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        )

        val largeIcon = try {
            BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        } catch (e: Exception) {
            null
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🛡️ Aegis Immortal Engine Active")
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_notification)
            .apply {
                if (largeIcon != null) setLargeIcon(largeIcon)
            }
            .setColor(ContextCompat.getColor(this, R.color.primary))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Aegis Immortal Engine Sentinel Service",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows live background active status, Wi-Fi protection and persistence heartbeat for Aegis Immortal Engine"
                setShowBadge(true)
                enableLights(true)
                lightColor = Color.GREEN
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}
