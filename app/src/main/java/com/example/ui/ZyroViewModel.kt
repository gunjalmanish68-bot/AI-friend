package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ZyroAiService
import com.example.data.firebase.ZyroRepository
import com.example.data.local.ZyroPreferences
import com.example.data.model.ActiveThreat
import com.example.data.model.AiActionPlan
import com.example.data.model.AllowlistRule
import com.example.data.model.ChatFeedItem
import com.example.data.model.CommandHistoryEntry
import com.example.data.model.DeviceTelemetry
import com.example.data.model.ScamAnalysisResult
import com.example.data.model.ScheduledOrder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.ZyroActionType
import com.example.system.DeviceActionController
import com.example.system.OrderScheduler
import com.example.system.SecurityScanner
import com.example.system.ZyroVoiceEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class TriggeredOrderAlert(
    val orderId: String,
    val actionType: String,
    val targetName: String,
    val targetContact: String,
    val messageBody: String
)

class ZyroViewModel(
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String,
    private val repository: ZyroRepository,
    private val aiService: ZyroAiService,
    private val prefs: ZyroPreferences,
    private val actionController: DeviceActionController,
    private val securityScanner: SecurityScanner,
    private val voiceEngine: ZyroVoiceEngine,
    private val orderScheduler: OrderScheduler,
    private val onStartGuardService: () -> Unit,
    private val onStopGuardService: () -> Unit
) : ViewModel() {

    private companion object {
        const val TAG = "ZyroViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isWakeWordListening: StateFlow<Boolean> = voiceEngine.isWakeWordListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript

    private val _profile = MutableStateFlow(
        UserProfile(
            userId = currentUserId,
            displayName = userDisplayName.ifBlank { "Commander" },
            email = userEmail,
            alwaysOnService = prefs.isAlwaysOnSync(),
            wakeWordEnabled = prefs.isWakeWordSync(),
            ttsEnabled = true,
            continuousGuardEnabled = prefs.isContinuousGuardSync(),
            vaultHasPassphrase = prefs.hasVaultPassphrase()
        )
    )
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    val scheduledOrdersState: StateFlow<UiState<List<ScheduledOrder>>> =
        repository.observeScheduledOrders(currentUserId)
            .map<List<ScheduledOrder>, UiState<List<ScheduledOrder>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing scheduled orders", root)
                emit(UiState.Error(root.message ?: "Failed to load scheduled orders"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val commandHistoryState: StateFlow<UiState<List<CommandHistoryEntry>>> =
        repository.observeCommandHistory(currentUserId)
            .map<List<CommandHistoryEntry>, UiState<List<CommandHistoryEntry>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing command history", root)
                emit(UiState.Error(root.message ?: "Failed to load history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val allowlistRulesState: StateFlow<UiState<List<AllowlistRule>>> =
        repository.observeAllowlistRules(currentUserId)
            .map<List<AllowlistRule>, UiState<List<AllowlistRule>>> { rules ->
                prefs.saveAllowlistPatterns(rules.map { it.pattern })
                UiState.Success(rules)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing allowlist", root)
                emit(UiState.Error(root.message ?: "Failed to load allowlist"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _threats = MutableStateFlow<List<ActiveThreat>>(emptyList())
    val threats: StateFlow<List<ActiveThreat>> = _threats.asStateFlow()

    private val _telemetry = MutableStateFlow(actionController.readDeviceTelemetry(0, 0L, "Syncing"))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _chatFeed = MutableStateFlow<List<ChatFeedItem>>(emptyList())
    val chatFeed: StateFlow<List<ChatFeedItem>> = _chatFeed.asStateFlow()

    private val _isProcessingCommand = MutableStateFlow(false)
    val isProcessingCommand: StateFlow<Boolean> = _isProcessingCommand.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _scamInspectorState = MutableStateFlow<UiState<ScamAnalysisResult>?>(null)
    val scamInspectorState: StateFlow<UiState<ScamAnalysisResult>?> = _scamInspectorState.asStateFlow()

    private val _triggeredOrderDialog = MutableStateFlow<TriggeredOrderAlert?>(null)
    val triggeredOrderDialog: StateFlow<TriggeredOrderAlert?> = _triggeredOrderDialog.asStateFlow()

    private val _pendingSensitiveExecution = MutableStateFlow<Pair<String, AiActionPlan>?>(null)
    val pendingSensitiveExecution: StateFlow<Pair<String, AiActionPlan>?> = _pendingSensitiveExecution.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(prefs.isVaultUnlocked())
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private var syncStatusText = "Synced"

    init {
        bootstrapUserSession()
        startTenSecondLiveLoop()
    }

    private fun bootstrapUserSession() {
        viewModelScope.launch {
            syncStatusText = "Syncing"
            val initResult = repository.ensureUserProfile(currentUserId, userDisplayName, userEmail)
            syncStatusText = if (initResult.isSuccess) "Synced" else "Sync Error"

            repository.observeProfile(currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observer error", fsError ?: error)
                    syncStatusText = "Offline"
                }
                .collect { remote ->
                    if (remote != null) {
                        _profile.value = remote
                        prefs.saveToggles(
                            alwaysOn = remote.alwaysOnService,
                            wakeWord = remote.wakeWordEnabled,
                            ttsEnabled = remote.ttsEnabled,
                            continuousGuard = remote.continuousGuardEnabled
                        )
                        if (remote.vaultHasPassphrase && remote.vaultPassphraseHash.isNotBlank()) {
                            prefs.syncVaultHashFromCloud(remote.vaultPassphraseHash)
                        } else if (!remote.vaultHasPassphrase) {
                            prefs.clearVaultPassphrase()
                        }
                        _vaultUnlocked.value = prefs.isVaultUnlocked()
                        syncStatusText = "Synced"
                        if (remote.alwaysOnService || remote.continuousGuardEnabled) {
                            onStartGuardService()
                        }
                        if (remote.wakeWordEnabled && !voiceEngine.isWakeWordListening.value && _telemetry.value.micGranted) {
                            voiceEngine.setWakeWordListening(
                                enabled = true,
                                onCommand = { cmd -> submitCommand(cmd) },
                                onError = { err -> _statusBannerMessage.value = err }
                            )
                        }
                    }
                }
        }
    }

    private fun startTenSecondLiveLoop() {
        viewModelScope.launch {
            while (isActive) {
                refreshTelemetryAndScan()
                delay(10_000L)
            }
        }
    }

    fun refreshNow() {
        viewModelScope.launch {
            refreshTelemetryAndScan()
            _statusBannerMessage.value = "Telemetry, permissions, and security scan refreshed."
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            syncStatusText = "Syncing"
            val p = _profile.value
            val result = repository.updatePreferences(
                userId = currentUserId,
                alwaysOnService = p.alwaysOnService,
                wakeWordEnabled = p.wakeWordEnabled,
                ttsEnabled = p.ttsEnabled,
                continuousGuardEnabled = p.continuousGuardEnabled
            )
            syncStatusText = if (result.isSuccess) "Synced" else "Sync Failed"
            refreshTelemetryAndScan()
            _statusBannerMessage.value = if (result.isSuccess) "Cloud profile synced." else "Cloud sync failed."
        }
    }

    private suspend fun refreshTelemetryAndScan() {
        val currentRules = (allowlistRulesState.value as? UiState.Success)?.data.orEmpty()
        val scanned = withContext(Dispatchers.Default) {
            securityScanner.scanDevice(currentRules)
        }
        _threats.value = scanned
        val activeCount = scanned.count { !it.isIgnored }
        val snap = withContext(Dispatchers.Default) {
            actionController.readDeviceTelemetry(
                activeThreatCount = activeCount,
                lastScanTimeMillis = System.currentTimeMillis(),
                syncStatus = syncStatusText
            )
        }
        _telemetry.value = snap

        // Log new active threats to Firestore
        scanned.filter { !it.isIgnored }.take(5).forEach { threat ->
            repository.upsertThreatLog(
                threatId = threat.id,
                title = threat.title,
                category = threat.category,
                severity = threat.severity,
                target = threat.target,
                details = threat.details,
                status = "ACTIVE"
            )
        }
    }

    fun startSingleVoiceCommand() {
        voiceEngine.startSingleCommandListening(
            onResult = { transcript -> submitCommand(transcript) },
            onError = { msg -> _statusBannerMessage.value = msg }
        )
    }

    fun toggleWakeWord(enabled: Boolean) {
        viewModelScope.launch {
            val updated = _profile.value.copy(wakeWordEnabled = enabled)
            _profile.value = updated
            prefs.saveToggles(
                alwaysOn = updated.alwaysOnService,
                wakeWord = enabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuard = updated.continuousGuardEnabled
            )
            repository.updatePreferences(
                userId = currentUserId,
                alwaysOnService = updated.alwaysOnService,
                wakeWordEnabled = enabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuardEnabled = updated.continuousGuardEnabled
            )
            voiceEngine.setWakeWordListening(
                enabled = enabled,
                onCommand = { cmd -> submitCommand(cmd) },
                onError = { err -> _statusBannerMessage.value = err }
            )
        }
    }

    fun toggleAlwaysOnService(enabled: Boolean) {
        viewModelScope.launch {
            val updated = _profile.value.copy(alwaysOnService = enabled)
            _profile.value = updated
            prefs.saveToggles(
                alwaysOn = enabled,
                wakeWord = updated.wakeWordEnabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuard = updated.continuousGuardEnabled
            )
            repository.updatePreferences(
                userId = currentUserId,
                alwaysOnService = enabled,
                wakeWordEnabled = updated.wakeWordEnabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuardEnabled = updated.continuousGuardEnabled
            )
            if (enabled || updated.continuousGuardEnabled) onStartGuardService() else onStopGuardService()
        }
    }

    fun toggleTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val updated = _profile.value.copy(ttsEnabled = enabled)
            _profile.value = updated
            if (!enabled) voiceEngine.stopSpeaking()
            prefs.saveToggles(
                alwaysOn = updated.alwaysOnService,
                wakeWord = updated.wakeWordEnabled,
                ttsEnabled = enabled,
                continuousGuard = updated.continuousGuardEnabled
            )
            repository.updatePreferences(
                userId = currentUserId,
                alwaysOnService = updated.alwaysOnService,
                wakeWordEnabled = updated.wakeWordEnabled,
                ttsEnabled = enabled,
                continuousGuardEnabled = updated.continuousGuardEnabled
            )
        }
    }

    fun toggleContinuousGuard(enabled: Boolean) {
        viewModelScope.launch {
            val updated = _profile.value.copy(continuousGuardEnabled = enabled)
            _profile.value = updated
            prefs.saveToggles(
                alwaysOn = updated.alwaysOnService,
                wakeWord = updated.wakeWordEnabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuard = enabled
            )
            repository.updatePreferences(
                userId = currentUserId,
                alwaysOnService = updated.alwaysOnService,
                wakeWordEnabled = updated.wakeWordEnabled,
                ttsEnabled = updated.ttsEnabled,
                continuousGuardEnabled = enabled
            )
            if (enabled || updated.alwaysOnService) onStartGuardService() else onStopGuardService()
        }
    }

    fun stopSpeaking() = voiceEngine.stopSpeaking()

    fun submitCommand(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank() || _isProcessingCommand.value) return

        viewModelScope.launch {
            _isProcessingCommand.value = true
            val nowReadable = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val installedApps = withContext(Dispatchers.Default) { actionController.getInstalledAppLabels() }
            val activeThreats = _threats.value.count { !it.isIgnored }

            val planResult = aiService.classifyCommand(
                prompt = prompt,
                nowReadable = nowReadable,
                installedAppNames = installedApps,
                activeThreatCount = activeThreats
            )

            planResult.fold(
                onSuccess = { plan ->
                    val needsVaultGate = plan.requiresSensitiveConfirmation &&
                        prefs.hasVaultPassphrase() &&
                        !prefs.isVaultUnlocked()

                    if (needsVaultGate) {
                        _pendingSensitiveExecution.value = prompt to plan
                        if (_profile.value.ttsEnabled) {
                            voiceEngine.speak("Voice security vault is locked. Enter passphrase to confirm.")
                        }
                    } else {
                        executeActionPlan(prompt, plan)
                    }
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Failed to reach Zyro AI."
                    val item = ChatFeedItem(
                        id = "err_${System.currentTimeMillis()}",
                        prompt = prompt,
                        reply = "AI Error: $errMsg",
                        actionBadge = "ERROR",
                        actionTarget = "",
                        actionType = ZyroActionType.AI_ANSWER,
                        timestampMillis = System.currentTimeMillis()
                    )
                    _chatFeed.value = listOf(item) + _chatFeed.value
                    repository.addCommandHistory(
                        CommandHistoryEntry(
                            userId = currentUserId,
                            prompt = prompt,
                            reply = item.reply,
                            actionType = "AI_ERROR",
                            actionTarget = "",
                            status = "FAILED"
                        )
                    )
                }
            )
            _isProcessingCommand.value = false
        }
    }

    fun confirmVaultAndExecutePending(passphrase: String): Boolean {
        val pending = _pendingSensitiveExecution.value ?: return false
        val ok = prefs.verifyAndUnlockVault(passphrase)
        if (ok) {
            _vaultUnlocked.value = true
            _pendingSensitiveExecution.value = null
            viewModelScope.launch { executeActionPlan(pending.first, pending.second) }
        }
        return ok
    }

    fun dismissPendingSensitiveExecution() {
        _pendingSensitiveExecution.value = null
    }

    private suspend fun executeActionPlan(prompt: String, plan: AiActionPlan) {
        var success = true
        var outcomeText = plan.replyText
        var entryStatus = "EXECUTED"

        when (plan.actionType) {
            ZyroActionType.OPEN_APP -> {
                val (ok, msg) = actionController.openApp(plan.target)
                success = ok
                outcomeText = if (ok) plan.replyText.ifBlank { msg } else msg
            }
            ZyroActionType.CALL_CONTACT -> {
                val (ok, msg) = actionController.placeCall(plan.target)
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SEND_SMS -> {
                val (ok, msg) = actionController.sendSms(plan.target, plan.secondaryValue)
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SCHEDULE_ORDER -> {
                val triggerMillis = computeTriggerMillis(plan.scheduleDelayMinutes, plan.scheduleTime24h)
                val resolvedContact = actionController.resolveContactNumber(plan.target)
                val lowerPrompt = prompt.lowercase(Locale.getDefault())
                val subAction = when {
                    lowerPrompt.contains("call") -> "CALL"
                    lowerPrompt.contains("sms") || lowerPrompt.contains("text") || lowerPrompt.contains("message") -> "SMS"
                    else -> "REMINDER"
                }
                val newOrder = ScheduledOrder(
                    userId = currentUserId,
                    actionType = subAction,
                    targetName = plan.target.ifBlank { "Scheduled Order" },
                    targetContact = resolvedContact,
                    messageBody = plan.secondaryValue,
                    commandText = prompt,
                    triggerAtMillis = triggerMillis,
                    status = "PENDING"
                )
                val addRes = repository.addScheduledOrder(newOrder)
                addRes.onSuccess { docId ->
                    orderScheduler.scheduleOrder(newOrder.copy(id = docId))
                    entryStatus = "SCHEDULED"
                    val timeFormatted = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(triggerMillis))
                    outcomeText = plan.replyText.ifBlank {
                        "Scheduled $subAction for ${newOrder.targetName} at $timeFormatted."
                    }
                }.onFailure { err ->
                    success = false
                    outcomeText = "Failed to save scheduled order: ${err.localizedMessage}"
                }
            }
            ZyroActionType.WEB_SEARCH -> {
                val (ok, msg) = actionController.openWebSearch(plan.target.ifBlank { prompt })
                success = ok
                outcomeText = if (ok) plan.replyText.ifBlank { msg } else msg
            }
            ZyroActionType.NAVIGATE_MAPS -> {
                val (ok, msg) = actionController.navigateGoogleMaps(plan.target.ifBlank { prompt })
                success = ok
                outcomeText = if (ok) plan.replyText.ifBlank { msg } else msg
            }
            ZyroActionType.TOGGLE_FLASHLIGHT -> {
                val (ok, msg) = actionController.toggleFlashlight(plan.target.ifBlank { "toggle" })
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SET_BRIGHTNESS -> {
                val (ok, msg) = actionController.setBrightness(plan.numericValue, plan.target)
                success = ok
                outcomeText = msg
            }
            ZyroActionType.ADJUST_VOLUME -> {
                val (ok, msg) = actionController.adjustVolume(plan.numericValue, plan.target)
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SET_RINGER_MODE -> {
                val (ok, msg) = actionController.setRingerMode(plan.target.ifBlank { "normal" })
                success = ok
                outcomeText = msg
            }
            ZyroActionType.TOGGLE_DND -> {
                val (ok, msg) = actionController.toggleDnd(plan.target.ifBlank { "on" })
                success = ok
                outcomeText = msg
            }
            ZyroActionType.MEDIA_CONTROL -> {
                val (ok, msg) = actionController.controlMedia(plan.target.ifBlank { "play_pause" })
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SET_ALARM -> {
                val parts = plan.scheduleTime24h.split(":")
                val hr = parts.getOrNull(0)?.toIntOrNull() ?: 7
                val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val (ok, msg) = actionController.setSystemAlarm(hr, min, plan.target)
                success = ok
                outcomeText = msg
            }
            ZyroActionType.SET_TIMER -> {
                val mins = if (plan.numericValue > 0) plan.numericValue else 5
                val (ok, msg) = actionController.setSystemTimer(mins, plan.secondaryValue.ifBlank { plan.target })
                success = ok
                outcomeText = msg
            }
            ZyroActionType.DEVICE_DIAGNOSTICS -> {
                refreshTelemetryAndScan()
                outcomeText = actionController.buildDiagnosticsReport(_telemetry.value)
                entryStatus = "INFO"
            }
            ZyroActionType.SECURITY_SCAN -> {
                refreshTelemetryAndScan()
                val active = _threats.value.count { !it.isIgnored }
                outcomeText = if (active == 0) {
                    "Security scan complete. No active threats detected across apps, accessibility, admins, or network."
                } else {
                    "Security alert: $active active threat(s) detected. Open the Shield tab to inspect or ignore."
                }
                entryStatus = "INFO"
            }
            ZyroActionType.AI_ANSWER -> {
                outcomeText = plan.replyText.ifBlank { "Ready." }
                entryStatus = "INFO"
            }
        }

        if (!success) entryStatus = "FAILED"

        val feedItem = ChatFeedItem(
            id = "chat_${System.currentTimeMillis()}",
            prompt = prompt,
            reply = outcomeText,
            actionBadge = plan.actionType.name,
            actionTarget = plan.target,
            actionType = plan.actionType,
            timestampMillis = System.currentTimeMillis(),
            secondaryValue = plan.secondaryValue
        )
        _chatFeed.value = listOf(feedItem) + _chatFeed.value

        repository.addCommandHistory(
            CommandHistoryEntry(
                userId = currentUserId,
                prompt = prompt,
                reply = outcomeText,
                actionType = plan.actionType.name,
                actionTarget = plan.target,
                status = entryStatus
            )
        )

        if (_profile.value.ttsEnabled) {
            voiceEngine.speak(outcomeText)
        }
    }

    private fun computeTriggerMillis(delayMinutes: Int, time24h: String): Long {
        if (delayMinutes > 0) {
            return System.currentTimeMillis() + delayMinutes * 60_000L
        }
        val parts = time24h.trim().split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()
        val minute = parts.getOrNull(1)?.toIntOrNull()
        if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= System.currentTimeMillis()) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        return System.currentTimeMillis() + 5 * 60_000L
    }

    fun executeQuickCall(target: String) {
        val (_, msg) = actionController.placeCall(target)
        _statusBannerMessage.value = msg
    }

    fun executeQuickSms(target: String, body: String) {
        val (_, msg) = actionController.sendSms(target, body)
        _statusBannerMessage.value = msg
    }

    fun cancelScheduledOrder(orderId: String) {
        orderScheduler.cancelOrder(orderId)
        viewModelScope.launch {
            repository.updateScheduledOrderStatus(orderId, "CANCELLED")
        }
    }

    fun deleteScheduledOrder(orderId: String) {
        orderScheduler.cancelOrder(orderId)
        viewModelScope.launch {
            repository.deleteScheduledOrder(orderId)
        }
    }

    fun deleteHistoryEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteCommandHistoryEntry(entryId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _chatFeed.value = emptyList()
            repository.clearCommandHistory()
        }
    }

    fun scheduleCustomOrder(actionType: String, targetName: String, messageBody: String, delayMinutes: Int) {
        viewModelScope.launch {
            val triggerAt = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
            val resolved = actionController.resolveContactNumber(targetName)
            val order = ScheduledOrder(
                userId = currentUserId,
                actionType = actionType,
                targetName = targetName.ifBlank { "Task" },
                targetContact = resolved,
                messageBody = messageBody,
                commandText = "$actionType $targetName in ${delayMinutes}m",
                triggerAtMillis = triggerAt,
                status = "PENDING"
            )
            repository.addScheduledOrder(order).onSuccess { id ->
                orderScheduler.scheduleOrder(order.copy(id = id))
                _statusBannerMessage.value = "Scheduled $actionType for ${order.targetName}."
            }
        }
    }

    fun ignoreThreat(threat: ActiveThreat) {
        prefs.addIgnoredThreatId(threat.id)
        viewModelScope.launch {
            repository.upsertThreatLog(
                threatId = threat.id,
                title = threat.title,
                category = threat.category,
                severity = threat.severity,
                target = threat.target,
                details = threat.details,
                status = "IGNORED"
            )
            refreshTelemetryAndScan()
        }
    }

    fun restoreThreat(threat: ActiveThreat) {
        prefs.removeIgnoredThreatId(threat.id)
        viewModelScope.launch {
            repository.upsertThreatLog(
                threatId = threat.id,
                title = threat.title,
                category = threat.category,
                severity = threat.severity,
                target = threat.target,
                details = threat.details,
                status = "ACTIVE"
            )
            refreshTelemetryAndScan()
        }
    }

    fun inspectOrFixThreat(threat: ActiveThreat) {
        when (threat.fixRoute) {
            "APP_INFO" -> actionController.openAppDetails(threat.target)
            "ACCESSIBILITY" -> actionController.openAccessibilitySettings()
            "DEVICE_ADMIN" -> actionController.openDeviceAdminSettings()
            "DEVELOPER" -> actionController.openDeveloperSettings()
            "SECURITY" -> actionController.openSecuritySettings()
            "CALL_SCREEN" -> {
                prefs.removeScamCallAlert(threat.id)
                viewModelScope.launch { refreshTelemetryAndScan() }
            }
            else -> actionController.openSecuritySettings()
        }
    }

    fun addAllowlistRule(ruleType: String, pattern: String, label: String) {
        if (pattern.isBlank()) return
        viewModelScope.launch {
            repository.addAllowlistRule(ruleType, pattern, label).onSuccess {
                refreshTelemetryAndScan()
                _statusBannerMessage.value = "Added allowlist rule for \"$pattern\"."
            }
        }
    }

    fun deleteAllowlistRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteAllowlistRule(ruleId).onSuccess {
                refreshTelemetryAndScan()
            }
        }
    }

    fun inspectScamArtifact(input: String) {
        if (input.isBlank()) return
        viewModelScope.launch {
            _scamInspectorState.value = UiState.Loading
            val res = aiService.analyzeThreat(input.trim())
            _scamInspectorState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "Failed to analyze artifact.") }
            )
        }
    }

    fun setVaultPassphrase(passphrase: String) {
        if (passphrase.length < 4) {
            _statusBannerMessage.value = "Passphrase must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            val hash = prefs.saveVaultPassphrase(passphrase)
            _vaultUnlocked.value = false
            _profile.value = _profile.value.copy(vaultHasPassphrase = true, vaultPassphraseHash = hash)
            repository.updateVaultPassphrase(currentUserId, true, hash)
            _statusBannerMessage.value = "Voice Security Vault passphrase saved and locked."
        }
    }

    fun toggleVaultLock(passphraseAttempt: String?) {
        if (!prefs.hasVaultPassphrase()) return
        if (prefs.isVaultUnlocked()) {
            prefs.lockVault()
            _vaultUnlocked.value = false
            _statusBannerMessage.value = "Voice Security Vault locked."
        } else if (!passphraseAttempt.isNullOrBlank()) {
            val ok = prefs.verifyAndUnlockVault(passphraseAttempt)
            _vaultUnlocked.value = ok
            _statusBannerMessage.value = if (ok) "Vault unlocked." else "Incorrect passphrase."
        }
    }

    fun clearVaultPassphrase() {
        viewModelScope.launch {
            prefs.clearVaultPassphrase()
            _vaultUnlocked.value = true
            _profile.value = _profile.value.copy(vaultHasPassphrase = false, vaultPassphraseHash = "")
            repository.updateVaultPassphrase(currentUserId, false, "")
            _statusBannerMessage.value = "Voice Security Vault passphrase removed."
        }
    }

    fun showTriggeredOrder(alert: TriggeredOrderAlert) {
        _triggeredOrderDialog.value = alert
        if (alert.orderId.isNotBlank()) {
            viewModelScope.launch {
                repository.updateScheduledOrderStatus(alert.orderId, "TRIGGERED")
            }
        }
    }

    fun dismissTriggeredOrder(markCompleted: Boolean) {
        val current = _triggeredOrderDialog.value
        _triggeredOrderDialog.value = null
        if (markCompleted && current != null && current.orderId.isNotBlank()) {
            viewModelScope.launch {
                repository.updateScheduledOrderStatus(current.orderId, "COMPLETED")
            }
        }
    }

    fun clearBanner() {
        _statusBannerMessage.value = null
    }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }
}
