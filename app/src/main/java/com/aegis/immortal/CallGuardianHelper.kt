package com.aegis.immortal

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.lang.reflect.Method

object CallGuardianHelper {
    private const val TAG = "CallGuardian"
    private const val PREFS_NAME = "aegis_call_prefs"
    private const val KEY_AUTO_ANSWER = "auto_answer_enabled"
    private const val KEY_AUTO_SPEAKER = "auto_speaker_enabled"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isAutoAnswerEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AUTO_ANSWER, true)
    }

    fun setAutoAnswerEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_ANSWER, enabled).apply()
        Log.i(TAG, "Auto-answer phone calls set to: $enabled")
    }

    fun isAutoSpeakerEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AUTO_SPEAKER, true)
    }

    fun setAutoSpeakerEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_SPEAKER, enabled).apply()
    }

    /**
     * Executes robust multi-tier strategy to accept incoming ringing phone calls
     */
    fun answerRingingCall(context: Context): Boolean {
        val appContext = context.applicationContext
        Log.i(TAG, "Incoming ringing call detected! Initiating auto-answer sequence...")

        // Tier 1: Official TelecomManager.acceptRingingCall (Android 8.0+ / API 26+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    val telecomManager = appContext.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    if (telecomManager != null) {
                        telecomManager.acceptRingingCall()
                        Log.i(TAG, "Tier 1: Call accepted via TelecomManager.acceptRingingCall()")
                        scheduleSpeakerphoneEnforcement(appContext)
                        return true
                    }
                } else {
                    Log.w(TAG, "ANSWER_PHONE_CALLS permission not granted yet, trying media key hook")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Tier 1 TelecomManager failed: ${e.message}")
            }
        }

        // Tier 2: Headset Hook Media Button Event Injection
        try {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                val downEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HEADSETHOOK)
                val upEvent = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HEADSETHOOK)
                audioManager.dispatchMediaKeyEvent(downEvent)
                audioManager.dispatchMediaKeyEvent(upEvent)
                Log.i(TAG, "Tier 2: Dispatched KEYCODE_HEADSETHOOK media key events")
                scheduleSpeakerphoneEnforcement(appContext)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Tier 2 MediaKey injection failed: ${e.message}")
        }

        // Tier 3: Shell / Root Input KeyEvents (KEYCODE_CALL = 5, KEYCODE_HEADSETHOOK = 79)
        try {
            val shellCommands = listOf(
                arrayOf("su", "-c", "input keyevent 5"),
                arrayOf("su", "-c", "input keyevent 79"),
                arrayOf("input", "keyevent", "5"),
                arrayOf("input", "keyevent", "79")
            )
            for (cmd in shellCommands) {
                try {
                    val proc = Runtime.getRuntime().exec(cmd)
                    proc.waitFor()
                } catch (e: Exception) {}
            }
            Log.i(TAG, "Tier 3: Dispatched shell input keyevents")
            scheduleSpeakerphoneEnforcement(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Tier 3 Shell failed: ${e.message}")
        }

        // Tier 4: Legacy ITelephony Reflection
        try {
            val tm = appContext.getSystemService(Context.TELEPHONY_SERVICE)
            if (tm != null) {
                val m: Method = tm.javaClass.getDeclaredMethod("getITelephony")
                m.isAccessible = true
                val iTelephony = m.invoke(tm)
                val answerMethod = iTelephony?.javaClass?.getDeclaredMethod("answerRingingCall")
                answerMethod?.isAccessible = true
                answerMethod?.invoke(iTelephony)
                Log.i(TAG, "Tier 4: Answered via ITelephony reflection")
                scheduleSpeakerphoneEnforcement(appContext)
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Tier 4 ITelephony reflection failed: ${e.message}")
        }

        scheduleSpeakerphoneEnforcement(appContext)
        return true
    }

    /**
     * Staggered retries to force audio routing to Built-In Speakerphone mode.
     * Telecom audio stream requires 400ms-1500ms after off-hook to negotiate stream routing.
     */
    fun scheduleSpeakerphoneEnforcement(context: Context) {
        val appContext = context.applicationContext
        val delays = longArrayOf(400L, 900L, 1600L, 2500L, 4000L)
        val handler = Handler(Looper.getMainLooper())

        for (delay in delays) {
            handler.postDelayed({
                enableSpeakerphone(appContext)
            }, delay)
        }
    }

    fun enableSpeakerphone(context: Context): Boolean {
        return try {
            val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false

            // 1. Set mode to In-Call
            audioManager.mode = AudioManager.MODE_IN_CALL

            // 2. Turn on legacy speakerphone flag
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true

            // 3. Android 12+ (API 31+) Modern Audio Communication Device Routing
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speakerDevice = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speakerDevice != null) {
                    val routed = audioManager.setCommunicationDevice(speakerDevice)
                    Log.i(TAG, "Routed to Built-in Speakerphone via setCommunicationDevice: $routed")
                }
            }

            // 4. Boost in-call stream volume to max for clear hands-free speaker audio
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, maxVol, 0)

            Log.i(TAG, "Speakerphone mode enforced (isSpeakerphoneOn=${audioManager.isSpeakerphoneOn})")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enable speakerphone: ${e.message}")
            false
        }
    }
}
