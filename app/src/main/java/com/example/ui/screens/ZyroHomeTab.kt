package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatFeedItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.ZyroActionType
import com.example.ui.components.VoiceOrb
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroCyanDeep
import com.example.ui.theme.ZyroEmerald
import com.example.ui.theme.ZyroObsidian
import com.example.ui.theme.ZyroOutline
import com.example.ui.theme.ZyroSurface
import com.example.ui.theme.ZyroSurfaceHigh

@Composable
fun ZyroHomeTab(
    telemetry: DeviceTelemetry,
    isListening: Boolean,
    isWakeWordListening: Boolean,
    isSpeaking: Boolean,
    isProcessing: Boolean,
    audioLevel: Float,
    partialTranscript: String,
    chatFeed: List<ChatFeedItem>,
    onOrbClick: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onStopSpeaking: () -> Unit,
    onRefreshClick: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onQuickCall: (String) -> Unit,
    onQuickSms: (String, String) -> Unit
) {
    var composerText by rememberSaveable { mutableStateOf("") }

    val quickPrompts = listOf(
        "Scan device",
        "Device diagnostics",
        "Toggle flashlight",
        "Call Rahul at 4:00 and say How are you",
        "Navigate to nearest coffee shop",
        "Set timer for 5 minutes"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Telemetry & Live Status Bar
        Surface(
            color = ZyroSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ZyroOutline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryPill(
                        icon = if (telemetry.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                        label = "${telemetry.batteryPercent}%",
                        tint = if (telemetry.batteryPercent <= 20) ZyroCrimson else ZyroEmerald
                    )
                    TelemetryPill(
                        icon = Icons.Filled.CloudDone,
                        label = telemetry.syncStatus,
                        tint = ZyroCyan
                    )
                    TelemetryPill(
                        icon = Icons.Filled.Shield,
                        label = if (telemetry.activeShieldCount > 0) "${telemetry.activeShieldCount} Alert" else "Shield OK",
                        tint = if (telemetry.activeShieldCount > 0) ZyroCrimson else ZyroEmerald
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.testTag("home_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh telemetry and security scan",
                        tint = ZyroCyan
                    )
                }
            }
        }

        // Conversation + Orb feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    VoiceOrb(
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isProcessing = isProcessing,
                        audioLevel = audioLevel,
                        onClick = onOrbClick
                    )

                    val orbStatus = when {
                        isProcessing -> "Thinking with Gemini..."
                        partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                        isListening -> "Listening to your command..."
                        isWakeWordListening -> "Standby: say \"Hey Zyro\"..."
                        isSpeaking -> "Speaking reply..."
                        else -> "Tap orb to speak or type below"
                    }

                    Text(
                        text = orbStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = isWakeWordListening,
                            onClick = { onToggleWakeWord(!isWakeWordListening) },
                            label = { Text(if (isWakeWordListening) "Hey Zyro: ON" else "Hey Zyro: OFF") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Hearing,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ZyroCyanDeep,
                                selectedLabelColor = ZyroCyan,
                                selectedLeadingIconColor = ZyroCyan
                            ),
                            modifier = Modifier.testTag("hey_zyro_toggle_chip")
                        )

                        if (isSpeaking) {
                            Button(
                                onClick = onStopSpeaking,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ZyroCrimson,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("stop_speaking_button")
                            ) {
                                Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop Speaking")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick Prompt Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPrompts.forEach { sample ->
                            AssistChip(
                                onClick = { onSubmitCommand(sample) },
                                label = { Text(sample, style = MaterialTheme.typography.labelLarge) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = ZyroSurfaceHigh,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }
            }

            if (chatFeed.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                        border = BorderStroke(1.dp, ZyroOutline),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Zyro Command Center Ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = ZyroCyan
                            )
                            Text(
                                text = "Try asking Zyro to open an app, call or text someone, schedule a timed order, toggle flashlight, set alarms, or scan your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(chatFeed, key = { it.id }) { item ->
                    CommandFeedCard(
                        item = item,
                        onReplay = { onSubmitCommand(item.prompt) },
                        onQuickCall = onQuickCall,
                        onQuickSms = onQuickSms
                    )
                }
            }
        }

        // Bottom Command Text Composer + Mic Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = composerText,
                onValueChange = { composerText = it },
                placeholder = { Text("Type an order or question...") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZyroCyan,
                    unfocusedBorderColor = ZyroOutline,
                    focusedContainerColor = ZyroSurface,
                    unfocusedContainerColor = ZyroSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (composerText.isNotBlank()) {
                            onSubmitCommand(composerText)
                            composerText = ""
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_composer_input")
            )

            Surface(
                shape = CircleShape,
                color = if (isListening) ZyroEmerald else ZyroSurfaceHigh,
                border = BorderStroke(1.dp, if (isListening) ZyroEmerald else ZyroOutline),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onOrbClick,
                    modifier = Modifier.testTag("composer_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = "Speak command",
                        tint = if (isListening) ZyroObsidian else ZyroCyan
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = ZyroCyan,
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = {
                        if (composerText.isNotBlank()) {
                            onSubmitCommand(composerText)
                            composerText = ""
                        }
                    },
                    enabled = !isProcessing && composerText.isNotBlank(),
                    modifier = Modifier.testTag("composer_send_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = ZyroObsidian,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send command",
                            tint = ZyroObsidian
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun CommandFeedCard(
    item: ChatFeedItem,
    onReplay: () -> Unit,
    onQuickCall: (String) -> Unit,
    onQuickSms: (String, String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
        border = BorderStroke(1.dp, ZyroOutline),
        shape = RoundedCornerShape(18.dp),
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
                Surface(
                    color = ZyroCyanDeep,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = item.actionBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = ZyroCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = item.actionTarget.take(24),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "You: ${item.prompt}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZyroSurfaceHigh, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = item.reply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onReplay) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run Again")
                }
                if (item.actionTarget.isNotBlank() &&
                    (item.actionType == ZyroActionType.CALL_CONTACT || item.actionType == ZyroActionType.SCHEDULE_ORDER)
                ) {
                    TextButton(onClick = { onQuickCall(item.actionTarget) }) {
                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Call")
                    }
                    TextButton(onClick = { onQuickSms(item.actionTarget, item.secondaryValue) }) {
                        Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SMS")
                    }
                }
            }
        }
    }
}
