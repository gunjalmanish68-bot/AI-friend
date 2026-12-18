package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.local.ZyroPreferences
import com.example.system.OrderScheduler

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = ZyroPreferences(context)
        OrderScheduler(context, prefs).rescheduleAllSaved()

        if (prefs.isAlwaysOnSync() || prefs.isContinuousGuardSync()) {
            val serviceIntent = Intent(context, ZyroGuardService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }
}
