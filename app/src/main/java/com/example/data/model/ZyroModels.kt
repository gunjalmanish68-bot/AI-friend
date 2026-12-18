package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ZyroTab(val label: String) {
    ZYRO("Zyro"),
    SCHEDULES("Schedules"),
    SHIELD("Shield"),
    ACCESS("Access")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "Commander",
    val email: String = "",
    val alwaysOnService: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val ttsEnabled: Boolean = true,
    val continuousGuardEnabled: Boolean = true,
    val vaultHasPassphrase: Boolean = false,
    val vaultPassphraseHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduledOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = "REMINDER",
    val targetName: String = "",
    val targetContact: String = "",
    val messageBody: String = "",
    val commandText: String = "",
    val triggerAtMillis: Long = 0L,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommandHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val reply: String = "",
    val actionType: String = "AI_ANSWER",
    val actionTarget: String = "",
    val status: String = "EXECUTED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AllowlistRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ruleType: String = "KEYWORD",
    val pattern: String = "",
    val label: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ThreatLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "SYSTEM",
    val severity: String = "MEDIUM",
    val target: String = "",
    val details: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ZyroActionType {
    OPEN_APP,
    CALL_CONTACT,
    SEND_SMS,
    SCHEDULE_ORDER,
    WEB_SEARCH,
    NAVIGATE_MAPS,
    TOGGLE_FLASHLIGHT,
    SET_BRIGHTNESS,
    ADJUST_VOLUME,
    SET_RINGER_MODE,
    TOGGLE_DND,
    MEDIA_CONTROL,
    SET_ALARM,
    SET_TIMER,
    DEVICE_DIAGNOSTICS,
    SECURITY_SCAN,
    AI_ANSWER
}

data class AiActionPlan(
    val actionType: ZyroActionType,
    val target: String = "",
    val secondaryValue: String = "",
    val numericValue: Int = -1,
    val scheduleDelayMinutes: Int = 0,
    val scheduleTime24h: String = "",
    val replyText: String = "",
    val requiresSensitiveConfirmation: Boolean = false
)

data class ChatFeedItem(
    val id: String,
    val prompt: String,
    val reply: String,
    val actionBadge: String,
    val actionTarget: String,
    val actionType: ZyroActionType,
    val timestampMillis: Long,
    val secondaryValue: String = ""
)

data class ActiveThreat(
    val id: String,
    val title: String,
    val category: String,
    val severity: String,
    val target: String,
    val details: String,
    val fixRoute: String,
    val detectedAtMillis: Long,
    val isIgnored: Boolean = false
)

data class ScamAnalysisResult(
    val riskLevel: String,
    val threatCategory: String,
    val summary: String,
    val redFlags: List<String>,
    val recommendedAction: String
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val networkStatus: String = "Online",
    val activeShieldCount: Int = 0,
    val lastScanTimeMillis: Long = 0L,
    val syncStatus: String = "Synced",
    val micGranted: Boolean = false,
    val callGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val bluetoothGranted: Boolean = false,
    val writeSettingsGranted: Boolean = false,
    val dndAccessGranted: Boolean = false,
    val batteryOptIgnored: Boolean = false,
    val callScreeningRoleHeld: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val exactAlarmGranted: Boolean = true
) {
    val grantedPermissionsCount: Int
        get() = listOf(
            micGranted,
            callGranted,
            contactsGranted,
            notificationsGranted,
            bluetoothGranted,
            writeSettingsGranted,
            dndAccessGranted,
            batteryOptIgnored,
            callScreeningRoleHeld,
            usageAccessGranted
        ).count { it }

    val totalPermissionsCount: Int get() = 10
}
