package com.ahmad.esp32alarm.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.ahmad.esp32alarm.service.AlarmSocketService
import com.ahmad.esp32alarm.storage.SecurePreferences

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        val currentAction = intent.action
        Log.i("BootReceiver", "Received action: $currentAction")

        val allowedActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )

        if (currentAction !in allowedActions) {
            return
        }

        // STRICT CHECK: Only auto-restart if the user explicitly left monitoring ACTIVE
        val serviceStatePrefs = context.getSharedPreferences("service_state", Context.MODE_PRIVATE)
        val isMonitoringActive = serviceStatePrefs.getBoolean("is_monitoring", false)

        if (!isMonitoringActive) {
            Log.i("BootReceiver", "Monitoring was manually stopped by user. Skipping auto-restart.")
            return
        }

        val config = SecurePreferences(context).load()

        if (config == null) {
            Log.w("BootReceiver", "No saved ESP32 configuration")
            return
        }

        val serviceIntent = Intent(
            context,
            AlarmSocketService::class.java
        ).apply {
            action = AlarmSocketService.ACTION_START
        }

        try {
            ContextCompat.startForegroundService(
                context,
                serviceIntent
            )
            Log.i("BootReceiver", "Alarm service restart requested after $currentAction")
        } catch (e: Exception) {
            Log.e(
                "BootReceiver",
                "Could not restart alarm service",
                e
            )
        }
    }
}
