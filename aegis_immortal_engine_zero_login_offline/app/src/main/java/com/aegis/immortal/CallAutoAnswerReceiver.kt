package com.aegis.immortal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log

class CallAutoAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        if (action == TelephonyManager.ACTION_PHONE_STATE_CHANGED || action == "android.intent.action.PHONE_STATE") {
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: "Unknown"

            Log.i("CallGuardian", "Phone State Broadcast: $state | Incoming: $incomingNumber")

            if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                if (CallGuardianHelper.isAutoAnswerEnabled(context)) {
                    Log.i("CallGuardian", "Incoming call ringing from $incomingNumber. Auto-answering on speakerphone!")
                    CallGuardianHelper.answerRingingCall(context)
                }
            } else if (state == TelephonyManager.EXTRA_STATE_OFFHOOK) {
                // Call connected: enforce speakerphone routing
                if (CallGuardianHelper.isAutoSpeakerEnabled(context)) {
                    CallGuardianHelper.scheduleSpeakerphoneEnforcement(context)
                }
            }
        }
    }
}
