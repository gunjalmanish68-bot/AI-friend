package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ZyroPreferences
import com.example.data.model.ScheduledOrder
import com.example.service.ScheduledOrderReceiver

class OrderScheduler(
    private val context: Context,
    private val prefs: ZyroPreferences
) {
    fun scheduleOrder(order: ScheduledOrder) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val orderId = order.id.ifBlank { "order_${order.triggerAtMillis}" }

        prefs.savePendingAlarmMeta(
            ZyroPreferences.LocalScheduledAlarmMeta(
                orderId = orderId,
                actionType = order.actionType,
                targetName = order.targetName,
                targetContact = order.targetContact,
                messageBody = order.messageBody,
                triggerAtMillis = order.triggerAtMillis
            )
        )

        val intent = Intent(context, ScheduledOrderReceiver::class.java).apply {
            action = ScheduledOrderReceiver.ACTION_ORDER_TRIGGERED
            putExtra(ScheduledOrderReceiver.EXTRA_ORDER_ID, orderId)
            putExtra(ScheduledOrderReceiver.EXTRA_ACTION_TYPE, order.actionType)
            putExtra(ScheduledOrderReceiver.EXTRA_TARGET_NAME, order.targetName)
            putExtra(ScheduledOrderReceiver.EXTRA_TARGET_CONTACT, order.targetContact)
            putExtra(ScheduledOrderReceiver.EXTRA_MESSAGE_BODY, order.messageBody)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAt = order.triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 2_000L)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else true

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancelOrder(orderId: String) {
        prefs.removePendingAlarmMeta(orderId)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledOrderReceiver::class.java).apply {
            action = ScheduledOrderReceiver.ACTION_ORDER_TRIGGERED
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            orderId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun rescheduleAllSaved() {
        val now = System.currentTimeMillis()
        prefs.getPendingAlarmMetas().forEach { meta ->
            if (meta.triggerAtMillis > now - 60_000L) {
                scheduleOrder(
                    ScheduledOrder(
                        id = meta.orderId,
                        actionType = meta.actionType,
                        targetName = meta.targetName,
                        targetContact = meta.targetContact,
                        messageBody = meta.messageBody,
                        commandText = meta.targetName,
                        triggerAtMillis = meta.triggerAtMillis,
                        status = "PENDING"
                    )
                )
            }
        }
    }
}
