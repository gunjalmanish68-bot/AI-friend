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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneLocked
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ActiveThreat
import com.example.data.model.AllowlistRule
import com.example.data.model.ScamAnalysisResult
import com.example.data.model.UiState
import com.example.ui.theme.ZyroAmber
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCrimsonDeep
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroCyanDeep
import com.example.ui.theme.ZyroEmerald
import com.example.ui.theme.ZyroEmeraldDeep
import com.example.ui.theme.ZyroObsidian
import com.example.ui.theme.ZyroOutline
import com.example.ui.theme.ZyroSurface
import com.example.ui.theme.ZyroSurfaceHigh

@Composable
fun ShieldTab(
    threats: List<ActiveThreat>,
    allowlistRulesState: UiState<List<AllowlistRule>>,
    continuousGuardEnabled: Boolean,
    callScreeningHeld: Boolean,
    scamInspectorState: UiState<ScamAnalysisResult>?,
    onScanNow: () -> Unit,
    onToggleContinuousGuard: (Boolean) -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onGrantFullProtection: () -> Unit,
    onInspectOrFixThreat: (ActiveThreat) -> Unit,
    onIgnoreThreat: (ActiveThreat) -> Unit,
    onRestoreThreat: (ActiveThreat) -> Unit,
    onAddAllowlistRule: (String, String, String) -> Unit,
    onDeleteAllowlistRule: (String) -> Unit,
    onInspectArtifact: (String) -> Unit
) {
    val activeThreats = remember(threats) { threats.filter { !it.isIgnored } }
    val ignoredThreats = remember(threats) { threats.filter { it.isIgnored } }

    var inspectorInput by rememberSaveable { mutableStateOf("") }
    var ruleType by rememberSaveable { mutableStateOf("KEYWORD") }
    var rulePattern by rememberSaveable { mutableStateOf("") }
    var ruleLabel by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Shield Status Hero Card
        item {
            val isAlert = activeThreats.isNotEmpty()
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isAlert) ZyroCrimsonDeep else ZyroEmeraldDeep
                ),
                border = BorderStroke(1.5.dp, if (isAlert) ZyroCrimson else ZyroEmerald),
                shape = RoundedCornerShape(20.dp),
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
                        Icon(
                            imageVector = if (isAlert) Icons.Filled.Warning else Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (isAlert) ZyroCrimson else ZyroEmerald,
                            modifier = Modifier.size(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAlert) "RED THREAT ALERT (${activeThreats.size})" else "DEVICE SHIELD SECURE",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isAlert) {
                                    "Active security threats detected. Inspect, fix, or ignore trusted tools below."
                                } else {
                                    "No active app, accessibility, admin, ADB, network, or scam call threats."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onScanNow,
                            colors = ButtonDefaults.buttonColors(containerColor = ZyroCyan, contentColor = ZyroObsidian),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shield_scan_now_button")
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Now")
                        }
                        OutlinedButton(
                            onClick = onRequestCallScreeningRole,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scam_shield_role_button")
                        ) {
                            Icon(Icons.Filled.PhoneLocked, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (callScreeningHeld) "Scam Shield ON" else "Scam Shield")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Continuous 10s Background Guard",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Scans apps, admins, ADB & network every 10s",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = continuousGuardEnabled,
                            onCheckedChange = onToggleContinuousGuard,
                            modifier = Modifier.testTag("continuous_guard_switch")
                        )
                    }

                    Button(
                        onClick = onGrantFullProtection,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ZyroSurfaceHigh,
                            contentColor = ZyroCyan
                        ),
                        border = BorderStroke(1.dp, ZyroCyan.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grant_full_protection_button")
                    ) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Grant Full Phone Protection Permissions")
                    }
                }
            }
        }

        // AI Scam & Virus Inspector Card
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
                    Text(
                        text = "AI Scam & Virus Inspector",
                        style = MaterialTheme.typography.titleMedium,
                        color = ZyroCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Paste a suspicious phone number, URL, SMS text, or app package name for instant Gemini threat analysis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = inspectorInput,
                        onValueChange = { inspectorInput = it },
                        placeholder = { Text("e.g. +19005551234 or http://bank-verify-login.xyz") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scam_inspector_input")
                    )
                    Button(
                        onClick = { onInspectArtifact(inspectorInput) },
                        enabled = inspectorInput.isNotBlank() && scamInspectorState !is UiState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = ZyroCyan, contentColor = ZyroObsidian),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scam_inspector_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Analyze with Gemini AI")
                    }

                    when (scamInspectorState) {
                        is UiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ZyroCyan, strokeWidth = 2.dp)
                                Text("Running deep threat inspection...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is UiState.Error -> {
                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = scamInspectorState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        is UiState.Success -> {
                            val result = scamInspectorState.data
                            val riskColor = when (result.riskLevel) {
                                "SAFE" -> ZyroEmerald
                                "SUSPICIOUS" -> ZyroAmber
                                else -> ZyroCrimson
                            }
                            Surface(
                                color = ZyroSurfaceHigh,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, riskColor)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(color = riskColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = result.riskLevel,
                                                color = riskColor,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = result.threatCategory,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(text = result.summary, style = MaterialTheme.typography.bodySmall)
                                    result.redFlags.forEach { flag ->
                                        Text(
                                            text = "• $flag",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Action: ${result.recommendedAction}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ZyroCyan
                                    )
                                }
                            }
                        }
                        null -> Unit
                    }
                }
            }
        }

        // Active Threat Alerts
        item {
            Text(
                text = "Active Threats (${activeThreats.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (activeThreats.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ZyroSurface),
                    border = BorderStroke(1.dp, ZyroOutline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ZyroEmerald)
                        Text(
                            text = "All scanned security vectors are currently clear.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(activeThreats, key = { it.id }) { threat ->
                ThreatAlertCard(
                    threat = threat,
                    onInspectFix = { onInspectOrFixThreat(threat) },
                    onIgnore = { onIgnoreThreat(threat) }
                )
            }
        }

        // Ignore Rules & Allowlist Section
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
                    Text(
                        text = "Ignore Rules & Allowlist",
                        style = MaterialTheme.typography.titleMedium,
                        color = ZyroCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Allowlist trusted package names, keywords (e.g. \"adb\", \"vpn\"), or phone numbers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("KEYWORD", "PACKAGE", "PHONE").forEach { type ->
                            FilterChip(
                                selected = ruleType == type,
                                onClick = { ruleType = type },
                                label = { Text(type) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = rulePattern,
                        onValueChange = { rulePattern = it },
                        label = { Text("Pattern (e.g. adb, vpn, com.trusted.app)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("allowlist_pattern_input")
                    )
                    OutlinedTextField(
                        value = ruleLabel,
                        onValueChange = { ruleLabel = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onAddAllowlistRule(ruleType, rulePattern, ruleLabel)
                            rulePattern = ""
                            ruleLabel = ""
                        },
                        enabled = rulePattern.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_allowlist_rule_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Allowlist Rule")
                    }

                    when (allowlistRulesState) {
                        is UiState.Success -> {
                            allowlistRulesState.data.forEach { rule ->
                                Surface(
                                    color = ZyroSurfaceHigh,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${rule.ruleType}: ${rule.pattern}",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            if (rule.label.isNotBlank()) {
                                                Text(
                                                    text = rule.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteAllowlistRule(rule.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove rule", tint = ZyroCrimson)
                                        }
                                    }
                                }
                            }
                        }
                        is UiState.Error -> {
                            Text(text = allowlistRulesState.message, color = ZyroCrimson, style = MaterialTheme.typography.bodySmall)
                        }
                        is UiState.Loading -> {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ZyroCyan)
                            }
                        }
                    }
                }
            }
        }

        if (ignoredThreats.isNotEmpty()) {
            item {
                Text(
                    text = "Ignored Alerts (${ignoredThreats.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(ignoredThreats, key = { "ignored_${it.id}" }) { threat ->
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = threat.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = threat.target,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onRestoreThreat(threat) }) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore Alert")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreatAlertCard(
    threat: ActiveThreat,
    onInspectFix: () -> Unit,
    onIgnore: () -> Unit
) {
    val sevColor = when (threat.severity) {
        "CRITICAL", "HIGH" -> ZyroCrimson
        else -> ZyroAmber
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = ZyroSurface),
        border = BorderStroke(1.5.dp, sevColor),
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
                Surface(color = sevColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "${threat.severity} • ${threat.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = sevColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = threat.target.take(28),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(text = threat.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = threat.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onInspectFix,
                    colors = ButtonDefaults.buttonColors(containerColor = sevColor),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect / Fix")
                }
                OutlinedButton(
                    onClick = onIgnore,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ignore Alert")
                }
            }
        }
    }
}
