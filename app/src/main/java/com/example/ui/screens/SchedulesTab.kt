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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CommandHistoryEntry
import com.example.data.model.ScheduledOrder
import com.example.data.model.UiState
import com.example.ui.theme.ZyroAmber
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroCyanDeep
import com.example.ui.theme.ZyroEmerald
import com.example.ui.theme.ZyroObsidian
import com.example.ui.theme.ZyroOutline
import com.example.ui.theme.ZyroSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SchedulesTab(
    scheduledOrdersState: UiState<List<ScheduledOrder>>,
    commandHistoryState: UiState<List<CommandHistoryEntry>>,
    onScheduleNew: (String, String, String, Int) -> Unit,
    onCallTarget: (String) -> Unit,
    onSmsTarget: (String, String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onDeleteOrder: (String) -> Unit,
    onReplayCommand: (String) -> Unit,
    onDeleteHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Scheduled Orders",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Timed calls, SMS & exact alarm actions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ZyroCyan, contentColor = ZyroObsidian),
                    modifier = Modifier.testTag("new_schedule_button")
                ) {
                    Icon(Icons.Filled.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Schedule")
                }
            }
        }

        when (scheduledOrdersState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ZyroCyan)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
                        Text(
                            text = scheduledOrdersState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val orders = scheduledOrdersState.data
                if (orders.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                            border = BorderStroke(1.dp, ZyroOutline),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = ZyroCyan)
                                Text(
                                    text = "No scheduled orders yet. Tap Schedule or tell Zyro \"Call Rahul at 4:00 and say How are you\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(orders, key = { it.id }) { order ->
                        ScheduledOrderCard(
                            order = order,
                            onCall = { onCallTarget(order.targetContact.ifBlank { order.targetName }) },
                            onSms = { onSmsTarget(order.targetContact.ifBlank { order.targetName }, order.messageBody) },
                            onCancel = { onCancelOrder(order.id) },
                            onDelete = { onDeleteOrder(order.id) }
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = ZyroCyan)
                    Text(
                        text = "Command History",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onClearHistory,
                    modifier = Modifier.testTag("clear_history_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear History")
                }
            }
        }

        when (commandHistoryState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ZyroCyan)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp)) {
                        Text(
                            text = commandHistoryState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val history = commandHistoryState.data
                if (history.isEmpty()) {
                    item {
                        Text(
                            text = "No command history recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(history, key = { it.id }) { entry ->
                        HistoryEntryCard(
                            entry = entry,
                            onReplay = { onReplayCommand(entry.prompt) },
                            onDelete = { onDeleteHistoryEntry(entry.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateScheduleDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { type, target, body, mins ->
                onScheduleNew(type, target, body, mins)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun ScheduledOrderCard(
    order: ScheduledOrder,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val timeText = remember(order.triggerAtMillis) {
        SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()).format(Date(order.triggerAtMillis))
    }
    val statusColor = when (order.status) {
        "PENDING" -> ZyroCyan
        "TRIGGERED" -> ZyroAmber
        "COMPLETED" -> ZyroEmerald
        else -> ZyroCrimson
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
        border = BorderStroke(1.dp, ZyroOutline),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = ZyroCyanDeep, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = order.actionType,
                            style = MaterialTheme.typography.labelSmall,
                            color = ZyroCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = order.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = order.targetName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (order.messageBody.isNotBlank()) {
                Text(
                    text = "\"${order.messageBody}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCall) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Call")
                }
                TextButton(onClick = onSms) {
                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SMS")
                }
                if (order.status == "PENDING") {
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete order", tint = ZyroCrimson)
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: CommandHistoryEntry,
    onReplay: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
        border = BorderStroke(1.dp, ZyroOutline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = ZyroCyanDeep, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = entry.actionType,
                        style = MaterialTheme.typography.labelSmall,
                        color = ZyroCyan,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                Row {
                    IconButton(onClick = onReplay) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Replay command", tint = ZyroCyan)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete history entry", tint = ZyroCrimson)
                    }
                }
            }
            Text(text = entry.prompt, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = entry.reply,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CreateScheduleDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Int) -> Unit
) {
    var actionType by remember { mutableStateOf("CALL") }
    var target by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var delayMinutes by remember { mutableStateOf("5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Scheduled Order") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CALL", "SMS", "REMINDER").forEach { type ->
                        FilterChip(
                            selected = actionType == type,
                            onClick = { actionType = type },
                            label = { Text(type) }
                        )
                    }
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Contact Name or Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Message / Say Note") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = delayMinutes,
                    onValueChange = { delayMinutes = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Trigger in (minutes)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(actionType, target, message, delayMinutes.toIntOrNull() ?: 5)
                },
                enabled = target.isNotBlank()
            ) {
                Text("Schedule Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
