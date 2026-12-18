package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneLocked
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceTelemetry
import com.example.data.model.UserProfile
import com.example.ui.theme.ZyroAmber
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroCyanDeep
import com.example.ui.theme.ZyroEmerald
import com.example.ui.theme.ZyroObsidian
import com.example.ui.theme.ZyroOutline
import com.example.ui.theme.ZyroSurface

data class PermissionControlItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean?,
    val actionLabel: String,
    val onAction: () -> Unit
)

@Composable
fun AccessTab(
    profile: UserProfile,
    telemetry: DeviceTelemetry,
    vaultUnlocked: Boolean,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onToggleAlwaysOn: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onSetVaultPassphrase: (String) -> Unit,
    onToggleVaultLock: (String?) -> Unit,
    onClearVaultPassphrase: () -> Unit,
    permissionItems: List<PermissionControlItem>
) {
    var showVaultDialog by remember { mutableStateOf(false) }
    var showUnlockDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Google Account & Cloud Sync Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                border = BorderStroke(1.dp, ZyroOutline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ZyroCyanDeep,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = profile.displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ZyroCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName.ifBlank { "Commander" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = profile.email.ifBlank { "Google Account Connected" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(color = ZyroCyanDeep, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = telemetry.syncStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = ZyroCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSyncNow,
                            colors = ButtonDefaults.buttonColors(containerColor = ZyroCyan, contentColor = ZyroObsidian),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_now_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // Always-On, Wake Word & TTS Toggles
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                border = BorderStroke(1.dp, ZyroOutline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Voice & Background Automation",
                        style = MaterialTheme.typography.titleMedium,
                        color = ZyroCyan,
                        fontWeight = FontWeight.Bold
                    )

                    ToggleRow(
                        title = "Always-On Background Service",
                        subtitle = "Keep Zyro Guard active across other apps & boot",
                        checked = profile.alwaysOnService,
                        onCheckedChange = onToggleAlwaysOn,
                        testTag = "always_on_switch"
                    )
                    ToggleRow(
                        title = "In-App \"Hey Zyro\" Wake Word",
                        subtitle = "Hands-free voice activation while Zyro is open",
                        checked = profile.wakeWordEnabled,
                        onCheckedChange = onToggleWakeWord,
                        testTag = "wake_word_switch"
                    )
                    ToggleRow(
                        title = "Spoken Replies (Text-to-Speech)",
                        subtitle = "Speak AI answers and confirmations aloud",
                        checked = profile.ttsEnabled,
                        onCheckedChange = onToggleTts,
                        testTag = "tts_switch"
                    )
                }
            }
        }

        // Voice Security Vault Passphrase
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                border = BorderStroke(1.dp, ZyroOutline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (vaultUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = if (vaultUnlocked) ZyroEmerald else ZyroAmber
                            )
                            Column {
                                Text(
                                    text = "Voice Security Vault",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        !profile.vaultHasPassphrase -> "No passphrase set (confirmation gate off)"
                                        vaultUnlocked -> "Unlocked — sensitive commands permitted"
                                        else -> "Locked — passphrase required before sensitive actions"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showVaultDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("set_vault_passphrase_button")
                        ) {
                            Text(if (profile.vaultHasPassphrase) "Change Passphrase" else "Set Passphrase")
                        }
                        if (profile.vaultHasPassphrase) {
                            OutlinedButton(
                                onClick = {
                                    if (vaultUnlocked) onToggleVaultLock(null) else showUnlockDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (vaultUnlocked) "Lock Vault" else "Unlock Vault")
                            }
                        }
                    }
                    if (profile.vaultHasPassphrase) {
                        TextButton(onClick = onClearVaultPassphrase) {
                            Text("Remove Vault Passphrase", color = ZyroCrimson)
                        }
                    }
                }
            }
        }

        // Direct Permission & System Settings Cards
        item {
            Text(
                text = "Permissions & System Controls (${telemetry.grantedPermissionsCount}/${telemetry.totalPermissionsCount})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        items(permissionItems, key = { it.id }) { item ->
            PermissionSettingCard(item = item)
        }
    }

    if (showVaultDialog) {
        PassphraseDialog(
            title = "Set Vault Passphrase",
            confirmLabel = "Save & Lock",
            onDismiss = { showVaultDialog = false },
            onConfirm = { pass ->
                onSetVaultPassphrase(pass)
                showVaultDialog = false
            }
        )
    }

    if (showUnlockDialog) {
        PassphraseDialog(
            title = "Unlock Voice Security Vault",
            confirmLabel = "Unlock",
            onDismiss = { showUnlockDialog = false },
            onConfirm = { pass ->
                onToggleVaultLock(pass)
                showUnlockDialog = false
            }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionSettingCard(item: PermissionControlItem) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
        border = BorderStroke(1.dp, ZyroOutline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = when (item.granted) {
                    true -> ZyroEmerald
                    false -> ZyroAmber
                    null -> ZyroCyan
                },
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.granted == true) {
                Surface(color = ZyroEmerald.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ZyroEmerald, modifier = Modifier.size(16.dp))
                        Text("Active", style = MaterialTheme.typography.labelMedium, color = ZyroEmerald)
                    }
                }
            } else {
                OutlinedButton(onClick = item.onAction) {
                    Text(item.actionLabel)
                }
            }
        }
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pass,
                onValueChange = { pass = it },
                label = { Text("Passphrase (min 4 chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pass) },
                enabled = pass.length >= 4
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun buildAccessPermissionItems(
    telemetry: DeviceTelemetry,
    onRequestMic: () -> Unit,
    onRequestCall: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenDefaultAssistant: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onOpenMessagesAndEmail: () -> Unit
): List<PermissionControlItem> = listOf(
    PermissionControlItem("mic", "Microphone", "Voice Orb & \"Hey Zyro\" commands", Icons.Filled.Mic, telemetry.micGranted, "Grant", onRequestMic),
    PermissionControlItem("phone", "Phone Calls", "Immediate calls & phone state", Icons.Filled.Call, telemetry.callGranted, "Grant", onRequestCall),
    PermissionControlItem("contacts", "Contacts", "Resolve contact names & skip known callers", Icons.Filled.Contacts, telemetry.contactsGranted, "Grant", onRequestContacts),
    PermissionControlItem("notif", "Notifications", "Threat alerts & scheduled order reminders", Icons.Filled.Notifications, telemetry.notificationsGranted, "Grant", onRequestNotifications),
    PermissionControlItem("bt", "Bluetooth", "Hands-free audio & Bluetooth device control", Icons.Filled.Bluetooth, telemetry.bluetoothGranted, "Grant", onRequestBluetooth),
    PermissionControlItem("write", "Modify System Settings", "Adjust screen brightness directly", Icons.Filled.Settings, telemetry.writeSettingsGranted, "Open", onOpenWriteSettings),
    PermissionControlItem("dnd", "Do Not Disturb Access", "Toggle DND & silent ringer mode", Icons.Filled.DoNotDisturbOn, telemetry.dndAccessGranted, "Open", onOpenDndSettings),
    PermissionControlItem("battery", "Battery Optimization Exemption", "Keep 10s Guard reliable in background", Icons.Filled.BatterySaver, telemetry.batteryOptIgnored, "Exempt", onRequestBatteryExemption),
    PermissionControlItem("assist", "Default Assistant", "Set Zyro as system digital assistant", Icons.Filled.RecordVoiceOver, null, "Settings", onOpenDefaultAssistant),
    PermissionControlItem("call_screen", "Call Screening Role", "Real-time STIR/SHAKEN scam call shield", Icons.Filled.PhoneLocked, telemetry.callScreeningRoleHeld, "Enable", onRequestCallScreeningRole),
    PermissionControlItem("usage", "Usage Access", "App usage & security behavior insights", Icons.Filled.QueryStats, telemetry.usageAccessGranted, "Open", onOpenUsageAccess),
    PermissionControlItem("security", "Device Security Settings", "Screen lock, encryption & admin controls", Icons.Filled.Security, null, "Open", onOpenSecuritySettings),
    PermissionControlItem("msg_email", "Messages & Email Shortcuts", "Open default SMS or email apps quickly", Icons.Filled.Email, null, "Messages", onOpenMessagesAndEmail)
)
