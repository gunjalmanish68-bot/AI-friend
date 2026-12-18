package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ZyroPreferences
import com.example.system.SecurityScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ZyroGuardService : Service() {

    companion object {
        const val CHANNEL_ID = "zyro_always_on_guard"
        const val NOTIFICATION_ID = 1042
        const val BROADCAST_THREATS_UPDATED = "com.example.zyro.BROADCAST_THREATS_UPDATED"
        const val EXTRA_ACTIVE_THREAT_COUNT = "extra_active_threat_count"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private lateinit var prefs: ZyroPreferences
    private lateinit var scanner: SecurityScanner

    override fun onCreate() {
        super.onCreate()
        prefs = ZyroPreferences(applicationContext)
        scanner = SecurityScanner(applicationContext, prefs)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildNotification(activeThreats = 0, wakeWord = prefs.isWakeWordSync())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            startForeground(NOTIFICATION_ID, initialNotification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                if (!prefs.isAlwaysOnSync() && !prefs.isContinuousGuardSync()) {
                    stopSelf()
                    break
                }

                val activeCount = if (prefs.isContinuousGuardSync()) {
                    scanner.scanDevice().count { !it.isIgnored }
                } else 0

                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(
                    NOTIFICATION_ID,
                    buildNotification(activeThreats = activeCount, wakeWord = prefs.isWakeWordSync())
                )

                val updateIntent = Intent(BROADCAST_THREATS_UPDATED).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_ACTIVE_THREAT_COUNT, activeCount)
                }
                sendBroadcast(updateIntent)

                delay(10_000L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zyro Always-On Guard & Voice",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Continuous 10-second security monitoring and Hey Zyro standby"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(activeThreats: Int, wakeWord: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (activeThreats > 0) putExtra("open_tab", "SHIELD")
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (activeThreats > 0) {
            "ZYRO RED ALERT: $activeThreats Active Threat(s)"
        } else {
            "Zyro Shield Active • Protected"
        }
        val text = buildString {
            append(if (activeThreats > 0) "Tap to inspect or ignore alerts." else "10s security guard running.")
            if (wakeWord) append(" • \"Hey Zyro\" standby ready")
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setPriority(if (activeThreats > 0) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
