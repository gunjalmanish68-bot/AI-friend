package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ZyroPreferences

class ZyroCallScreeningService : CallScreeningService() {

    companion object {
        const val CHANNEL_ID = "zyro_scam_call_alerts"
        private val HIGH_RISK_PREFIXES = listOf("+1900", "1900", "+881", "+882", "+979", "0000")
    }

    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val handle = callDetails.handle
        val phoneNumber = handle?.schemeSpecificPart.orEmpty().trim()
        val prefs = ZyroPreferences(applicationContext)

        // 1. Skip known saved contacts immediately
        if (phoneNumber.isNotBlank() && isSavedContact(phoneNumber)) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        // 2. Skip user-allowlisted numbers
        val allowlisted = prefs.getAllowlistPatterns().any { pattern ->
            pattern.isNotBlank() && phoneNumber.contains(pattern, ignoreCase = true)
        }
        if (allowlisted) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        // 3. Evaluate caller risk: restricted/unknown presentation, STIR/SHAKEN failure, or high-risk prefix
        val reasons = mutableListOf<String>()

        if (phoneNumber.isBlank() ||
            callDetails.handlePresentation == TelecomManager.PRESENTATION_RESTRICTED ||
            callDetails.handlePresentation == TelecomManager.PRESENTATION_UNKNOWN
        ) {
            reasons.add("Restricted or hidden caller ID")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (callDetails.callerNumberVerificationStatus) {
                Connection.VERIFICATION_STATUS_FAILED -> reasons.add("STIR/SHAKEN caller verification FAILED (possible spoofing)")
                Connection.VERIFICATION_STATUS_NOT_VERIFIED -> reasons.add("Caller ID unverified by carrier")
            }
        }

        val normalized = phoneNumber.filter { it.isDigit() || it == '+' }
        if (HIGH_RISK_PREFIXES.any { normalized.startsWith(it) }) {
            reasons.add("Matches high-risk premium/satellite scam prefix")
        }
        if (normalized.length >= 6 && normalized.drop(1).all { it == normalized[1] }) {
            reasons.add("Suspicious repeated-digit spoofed pattern")
        }

        if (reasons.isNotEmpty()) {
            val summary = reasons.joinToString(" • ")
            val displayCaller = phoneNumber.ifBlank { "Restricted / Unknown Caller" }
            prefs.recordScamCallAlert(displayCaller, summary)
            postScamCallAlertNotification(displayCaller, summary)
        }

        respondToCall(callDetails, CallResponse.Builder().build())
    }

    private fun isSavedContact(phoneNumber: String): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun postScamCallAlertNotification(caller: String, reason: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zyro Scam Call Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority alerts for unverified or suspicious incoming calls"
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_tab", "SHIELD")
        }
        val pending = PendingIntent.getActivity(
            this,
            caller.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SCAM CALL SHIELD ALERT: $caller")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        nm.notify(caller.hashCode(), notification)
    }
}
