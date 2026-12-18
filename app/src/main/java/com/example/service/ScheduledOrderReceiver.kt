package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ZyroPreferences

class ScheduledOrderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ORDER_TRIGGERED = "com.example.zyro.ACTION_ORDER_TRIGGERED"
        const val BROADCAST_IN_APP_ORDER = "com.example.zyro.BROADCAST_IN_APP_ORDER"
        const val CHANNEL_ID = "zyro_scheduled_orders"
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_ACTION_TYPE = "extra_action_type"
        const val EXTRA_TARGET_NAME = "extra_target_name"
        const val EXTRA_TARGET_CONTACT = "extra_target_contact"
        const val EXTRA_MESSAGE_BODY = "extra_message_body"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val orderId = intent.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        val actionType = intent.getStringExtra(EXTRA_ACTION_TYPE) ?: "REMINDER"
        val targetName = intent.getStringExtra(EXTRA_TARGET_NAME) ?: "Scheduled Task"
        val targetContact = intent.getStringExtra(EXTRA_TARGET_CONTACT).orEmpty()
        val messageBody = intent.getStringExtra(EXTRA_MESSAGE_BODY).orEmpty()

        ZyroPreferences(context).removePendingAlarmMeta(orderId)

        // Notify active MainActivity if in foreground
        val inAppIntent = Intent(BROADCAST_IN_APP_ORDER).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_ORDER_ID, orderId)
            putExtra(EXTRA_ACTION_TYPE, actionType)
            putExtra(EXTRA_TARGET_NAME, targetName)
            putExtra(EXTRA_TARGET_CONTACT, targetContact)
            putExtra(EXTRA_MESSAGE_BODY, messageBody)
        }
        context.sendBroadcast(inAppIntent)

        // Post high-priority notification with Call Now / Send SMS / Open Zyro actions
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zyro Scheduled Orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Triggered voice and scheduled action reminders"
            }
            nm.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ORDER_ID, orderId)
            putExtra(EXTRA_ACTION_TYPE, actionType)
            putExtra(EXTRA_TARGET_NAME, targetName)
            putExtra(EXTRA_TARGET_CONTACT, targetContact)
            putExtra(EXTRA_MESSAGE_BODY, messageBody)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            orderId.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dialTarget = targetContact.ifBlank { targetName }
        val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(dialTarget)}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val callPending = PendingIntent.getActivity(
            context,
            (orderId + "_call").hashCode(),
            callIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(dialTarget)}")).apply {
            putExtra("sms_body", messageBody)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val smsPending = PendingIntent.getActivity(
            context,
            (orderId + "_sms").hashCode(),
            smsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = buildString {
            append("$actionType: $targetName")
            if (messageBody.isNotBlank()) append(" — \"$messageBody\"")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Zyro Scheduled Order Triggered")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .addAction(0, "Call Now", callPending)
            .addAction(0, "Send SMS", smsPending)

        nm.notify(orderId.hashCode(), builder.build())
    }
}
