package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.TriggeredOrderAlert
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroCyanDeep
import com.example.ui.theme.ZyroElectricBlue
import com.example.ui.theme.ZyroEmerald
import com.example.ui.theme.ZyroObsidian

@Composable
fun VoiceOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    isProcessing: Boolean,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val idlePulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulse"
    )
    val rotationAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isProcessing) 1400 else 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val reactiveBoost by animateFloatAsState(
        targetValue = if (isListening) (audioLevel * 0.35f) else if (isSpeaking) 0.2f else 0f,
        animationSpec = tween(120),
        label = "audioBoost"
    )

    val primaryGlow = when {
        isListening -> ZyroEmerald
        isSpeaking -> ZyroElectricBlue
        isProcessing -> ZyroCyan
        else -> ZyroCyan
    }

    Box(
        modifier = modifier
            .size(196.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("voice_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val scale = idlePulse + reactiveBoost

            // Outer radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = if (isListening || isSpeaking) 0.42f else 0.22f),
                        primaryGlow.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // Outer orbital arc
            drawArc(
                color = primaryGlow.copy(alpha = 0.7f),
                startAngle = rotationAngle,
                sweepAngle = 110f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx()),
                topLeft = Offset(center.x - maxR * 0.78f, center.y - maxR * 0.78f),
                size = androidx.compose.ui.geometry.Size(maxR * 1.56f, maxR * 1.56f)
            )
            drawArc(
                color = ZyroElectricBlue.copy(alpha = 0.55f),
                startAngle = rotationAngle + 180f,
                sweepAngle = 95f,
                useCenter = false,
                style = Stroke(width = 2.5.dp.toPx()),
                topLeft = Offset(center.x - maxR * 0.78f, center.y - maxR * 0.78f),
                size = androidx.compose.ui.geometry.Size(maxR * 1.56f, maxR * 1.56f)
            )

            // Audio-reactive inner ring
            drawCircle(
                color = primaryGlow.copy(alpha = 0.85f),
                radius = (maxR * 0.52f * scale).coerceAtMost(maxR * 0.9f),
                center = center,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        Surface(
            shape = CircleShape,
            color = ZyroCyanDeep,
            modifier = Modifier
                .size(92.dp)
                .border(2.dp, primaryGlow, CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isListening || isSpeaking) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                    contentDescription = if (isListening) "Listening" else "Tap to Speak",
                    tint = primaryGlow,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
    }
}

/**
 * Full-screen pulsing red perimeter overlay (non-blocking to touch) rendered whenever
 * 1 or more non-ignored threats are active.
 */
@Composable
fun RedAlertScreenOverlay(
    activeThreatCount: Int
) {
    if (activeThreatCount <= 0) return

    val infinite = rememberInfiniteTransition(label = "redAlertOverlay")
    val tintAlpha by infinite.animateFloat(
        initialValue = 0.06f,
        targetValue = 0.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "redTintAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZyroCrimson.copy(alpha = tintAlpha))
            .border(width = 5.dp, color = ZyroCrimson)
            .testTag("red_threat_overlay")
    )
}

@Composable
fun RedAlertTopBanner(
    activeThreatCount: Int,
    onInspectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeThreatCount <= 0) return

    Surface(
        color = ZyroCrimson,
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onInspectClick)
            .testTag("red_alert_top_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Security Alert",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "$activeThreatCount SECURITY ALERT(S) DETECTED — TAP TO INSPECT OR IGNORE",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun TriggeredOrderDialog(
    alert: TriggeredOrderAlert,
    onCallNow: () -> Unit,
    onSendSms: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Call,
                contentDescription = null,
                tint = ZyroCyan
            )
        },
        title = { Text("Scheduled Order Triggered") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${alert.actionType}: ${alert.targetName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (alert.targetContact.isNotBlank()) {
                    Text(
                        text = "Contact: ${alert.targetContact}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (alert.messageBody.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${alert.messageBody}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCallNow,
                    colors = ButtonDefaults.buttonColors(containerColor = ZyroEmerald, contentColor = ZyroObsidian)
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Call Now")
                }
                OutlinedButton(onClick = onSendSms) {
                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send SMS")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    )
}

@Composable
fun VaultGateDialog(
    commandPreview: String,
    onVerifyAndRun: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var invalidError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = ZyroCyan) },
        title = { Text("Voice Security Vault Locked") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Confirm your Vault passphrase before executing:\n\"$commandPreview\"",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        invalidError = false
                    },
                    label = { Text("Vault Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = invalidError,
                    supportingText = if (invalidError) {
                        { Text("Incorrect passphrase. Try again.") }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ok = onVerifyAndRun(passphrase)
                    if (!ok) invalidError = true
                }
            ) {
                Text("Unlock & Execute")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
