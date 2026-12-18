package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.ZyroAiService
import com.example.data.firebase.ZyroRepository
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.local.ZyroPreferences
import com.example.data.model.ZyroTab
import com.example.service.ScheduledOrderReceiver
import com.example.service.ZyroGuardService
import com.example.system.DeviceActionController
import com.example.system.OrderScheduler
import com.example.system.SecurityScanner
import com.example.system.ZyroVoiceEngine
import com.example.ui.AuthScreen
import com.example.ui.TriggeredOrderAlert
import com.example.ui.ZyroViewModel
import com.example.ui.components.RedAlertScreenOverlay
import com.example.ui.components.RedAlertTopBanner
import com.example.ui.components.TriggeredOrderDialog
import com.example.ui.components.VaultGateDialog
import com.example.ui.screens.AccessTab
import com.example.ui.screens.SchedulesTab
import com.example.ui.screens.ShieldTab
import com.example.ui.screens.ZyroHomeTab
import com.example.ui.screens.buildAccessPermissionItems
import com.example.ui.theme.ZyroCrimson
import com.example.ui.theme.ZyroCyan
import com.example.ui.theme.ZyroObsidian
import com.example.ui.theme.ZyroSurface
import com.example.ui.theme.ZyroTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val incomingOrderFlow = MutableStateFlow<TriggeredOrderAlert?>(null)
    private val requestedTabFlow = MutableStateFlow<ZyroTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure Firebase App Check with launch intent before setContent/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleIntentExtras(intent)

        setContent {
            ZyroTheme {
                AppContent(
                    incomingOrderFlow = incomingOrderFlow,
                    requestedTabFlow = requestedTabFlow,
                    onConsumeIncomingOrder = { incomingOrderFlow.value = null },
                    onConsumeRequestedTab = { requestedTabFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent == null) return
        val tab = intent.getStringExtra("open_tab")
        if (tab == "SHIELD") {
            requestedTabFlow.value = ZyroTab.SHIELD
        }
        val orderId = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_ORDER_ID)
        val targetName = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_TARGET_NAME)
        if (!orderId.isNullOrBlank() || !targetName.isNullOrBlank()) {
            incomingOrderFlow.value = TriggeredOrderAlert(
                orderId = orderId.orEmpty(),
                actionType = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_ACTION_TYPE) ?: "REMINDER",
                targetName = targetName ?: "Scheduled Task",
                targetContact = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_TARGET_CONTACT).orEmpty(),
                messageBody = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_MESSAGE_BODY).orEmpty()
            )
        }
    }
}

@Composable
fun AppContent(
    incomingOrderFlow: MutableStateFlow<TriggeredOrderAlert?>,
    requestedTabFlow: MutableStateFlow<ZyroTab?>,
    onConsumeIncomingOrder: () -> Unit,
    onConsumeRequestedTab: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            ZyroMainShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Commander",
                userEmail = user.email.orEmpty(),
                incomingOrderFlow = incomingOrderFlow,
                requestedTabFlow = requestedTabFlow,
                onConsumeIncomingOrder = onConsumeIncomingOrder,
                onConsumeRequestedTab = onConsumeRequestedTab,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@SuppressLint("UnspecifiedRegisterReceiverFlag")
@Composable
fun ZyroMainShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    incomingOrderFlow: MutableStateFlow<TriggeredOrderAlert?>,
    requestedTabFlow: MutableStateFlow<ZyroTab?>,
    onConsumeIncomingOrder: () -> Unit,
    onConsumeRequestedTab: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val actionController = remember(appContext) { DeviceActionController(appContext) }

    val viewModel: ZyroViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val prefs = ZyroPreferences(app)
                val repo = ZyroRepository(app)
                val ai = ZyroAiService()
                val controller = DeviceActionController(app)
                val scanner = SecurityScanner(app, prefs)
                val voice = ZyroVoiceEngine(app)
                val scheduler = OrderScheduler(app, prefs)
                ZyroViewModel(
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    repository = repo,
                    aiService = ai,
                    prefs = prefs,
                    actionController = controller,
                    securityScanner = scanner,
                    voiceEngine = voice,
                    orderScheduler = scheduler,
                    onStartGuardService = {
                        runCatching {
                            ContextCompat.startForegroundService(
                                app,
                                Intent(app, ZyroGuardService::class.java)
                            )
                        }
                    },
                    onStopGuardService = {
                        app.stopService(Intent(app, ZyroGuardService::class.java))
                    }
                )
            }
        }
    )

    var selectedTab by rememberSaveable { mutableStateOf(ZyroTab.ZYRO) }

    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val threats by viewModel.threats.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isWakeWordListening by viewModel.isWakeWordListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessingCommand.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val chatFeed by viewModel.chatFeed.collectAsStateWithLifecycle()
    val scheduledOrdersState by viewModel.scheduledOrdersState.collectAsStateWithLifecycle()
    val commandHistoryState by viewModel.commandHistoryState.collectAsStateWithLifecycle()
    val allowlistRulesState by viewModel.allowlistRulesState.collectAsStateWithLifecycle()
    val scamInspectorState by viewModel.scamInspectorState.collectAsStateWithLifecycle()
    val triggeredOrder by viewModel.triggeredOrderDialog.collectAsStateWithLifecycle()
    val pendingSensitive by viewModel.pendingSensitiveExecution.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBannerMessage.collectAsStateWithLifecycle()

    val incomingOrder by incomingOrderFlow.collectAsStateWithLifecycle()
    val requestedTab by requestedTabFlow.collectAsStateWithLifecycle()

    LaunchedEffect(incomingOrder) {
        incomingOrder?.let {
            viewModel.showTriggeredOrder(it)
            onConsumeIncomingOrder()
        }
    }

    LaunchedEffect(requestedTab) {
        requestedTab?.let {
            selectedTab = it
            onConsumeRequestedTab()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Listen to local service broadcasts for triggered orders and 10s scan updates
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    ScheduledOrderReceiver.BROADCAST_IN_APP_ORDER -> {
                        viewModel.showTriggeredOrder(
                            TriggeredOrderAlert(
                                orderId = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_ORDER_ID).orEmpty(),
                                actionType = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_ACTION_TYPE) ?: "REMINDER",
                                targetName = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_TARGET_NAME) ?: "Order",
                                targetContact = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_TARGET_CONTACT).orEmpty(),
                                messageBody = intent.getStringExtra(ScheduledOrderReceiver.EXTRA_MESSAGE_BODY).orEmpty()
                            )
                        )
                    }
                    ZyroGuardService.BROADCAST_THREATS_UPDATED -> {
                        viewModel.refreshNow()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ScheduledOrderReceiver.BROADCAST_IN_APP_ORDER)
            addAction(ZyroGuardService.BROADCAST_THREATS_UPDATED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshNow() }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshNow() }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshNow() }

    val requestCallScreeningRole = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            } else {
                viewModel.refreshNow()
            }
        }
    }

    val grantFullProtection = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        multiPermissionLauncher.launch(perms.toTypedArray())
        requestCallScreeningRole()
    }

    val activeThreatCount = remember(threats) { threats.count { !it.isIgnored } }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = ZyroObsidian,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = ZyroSurface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            ZyroTab.entries.forEach { tab ->
                                val icon = tabIcon(tab)
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            icon = icon,
                                            activeThreatCount = activeThreatCount
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = ZyroSurface) {
                            ZyroTab.entries.forEach { tab ->
                                val icon = tabIcon(tab)
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            icon = icon,
                                            activeThreatCount = activeThreatCount
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (activeThreatCount > 0) {
                            RedAlertTopBanner(
                                activeThreatCount = activeThreatCount,
                                onInspectClick = { selectedTab = ZyroTab.SHIELD },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }

                        when (selectedTab) {
                            ZyroTab.ZYRO -> ZyroHomeTab(
                                telemetry = telemetry,
                                isListening = isListening,
                                isWakeWordListening = isWakeWordListening,
                                isSpeaking = isSpeaking,
                                isProcessing = isProcessing,
                                audioLevel = audioLevel,
                                partialTranscript = partialTranscript,
                                chatFeed = chatFeed,
                                onOrbClick = {
                                    if (!telemetry.micGranted) {
                                        singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        viewModel.startSingleVoiceCommand()
                                    }
                                },
                                onToggleWakeWord = { enabled ->
                                    if (enabled && !telemetry.micGranted) {
                                        singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        viewModel.toggleWakeWord(enabled)
                                    }
                                },
                                onStopSpeaking = { viewModel.stopSpeaking() },
                                onRefreshClick = { viewModel.refreshNow() },
                                onSubmitCommand = { viewModel.submitCommand(it) },
                                onQuickCall = { viewModel.executeQuickCall(it) },
                                onQuickSms = { target, body -> viewModel.executeQuickSms(target, body) }
                            )

                            ZyroTab.SCHEDULES -> SchedulesTab(
                                scheduledOrdersState = scheduledOrdersState,
                                commandHistoryState = commandHistoryState,
                                onScheduleNew = { type, target, body, mins ->
                                    viewModel.scheduleCustomOrder(type, target, body, mins)
                                },
                                onCallTarget = { viewModel.executeQuickCall(it) },
                                onSmsTarget = { target, body -> viewModel.executeQuickSms(target, body) },
                                onCancelOrder = { viewModel.cancelScheduledOrder(it) },
                                onDeleteOrder = { viewModel.deleteScheduledOrder(it) },
                                onReplayCommand = {
                                    selectedTab = ZyroTab.ZYRO
                                    viewModel.submitCommand(it)
                                },
                                onDeleteHistoryEntry = { viewModel.deleteHistoryEntry(it) },
                                onClearHistory = { viewModel.clearAllHistory() }
                            )

                            ZyroTab.SHIELD -> ShieldTab(
                                threats = threats,
                                allowlistRulesState = allowlistRulesState,
                                continuousGuardEnabled = profile.continuousGuardEnabled,
                                callScreeningHeld = telemetry.callScreeningRoleHeld,
                                scamInspectorState = scamInspectorState,
                                onScanNow = { viewModel.refreshNow() },
                                onToggleContinuousGuard = { viewModel.toggleContinuousGuard(it) },
                                onRequestCallScreeningRole = requestCallScreeningRole,
                                onGrantFullProtection = grantFullProtection,
                                onInspectOrFixThreat = { viewModel.inspectOrFixThreat(it) },
                                onIgnoreThreat = { viewModel.ignoreThreat(it) },
                                onRestoreThreat = { viewModel.restoreThreat(it) },
                                onAddAllowlistRule = { type, pattern, label ->
                                    viewModel.addAllowlistRule(type, pattern, label)
                                },
                                onDeleteAllowlistRule = { viewModel.deleteAllowlistRule(it) },
                                onInspectArtifact = { viewModel.inspectScamArtifact(it) }
                            )

                            ZyroTab.ACCESS -> AccessTab(
                                profile = profile,
                                telemetry = telemetry,
                                vaultUnlocked = vaultUnlocked,
                                onSyncNow = { viewModel.syncNow() },
                                onSignOut = {
                                    viewModel.toggleWakeWord(false)
                                    onSignOut()
                                },
                                onToggleAlwaysOn = { viewModel.toggleAlwaysOnService(it) },
                                onToggleWakeWord = { enabled ->
                                    if (enabled && !telemetry.micGranted) {
                                        singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        viewModel.toggleWakeWord(enabled)
                                    }
                                },
                                onToggleTts = { viewModel.toggleTtsEnabled(it) },
                                onSetVaultPassphrase = { viewModel.setVaultPassphrase(it) },
                                onToggleVaultLock = { viewModel.toggleVaultLock(it) },
                                onClearVaultPassphrase = { viewModel.clearVaultPassphrase() },
                                permissionItems = buildAccessPermissionItems(
                                    telemetry = telemetry,
                                    onRequestMic = { singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onRequestCall = {
                                        multiPermissionLauncher.launch(
                                            arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)
                                        )
                                    },
                                    onRequestContacts = { singlePermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                    onRequestNotifications = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onRequestBluetooth = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            singlePermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                        }
                                    },
                                    onOpenWriteSettings = { actionController.openWriteSettings() },
                                    onOpenDndSettings = { actionController.openDndSettings() },
                                    onRequestBatteryExemption = { actionController.requestBatteryExemption() },
                                    onOpenDefaultAssistant = { actionController.openVoiceAssistantSettings() },
                                    onRequestCallScreeningRole = requestCallScreeningRole,
                                    onOpenUsageAccess = { actionController.openUsageAccessSettings() },
                                    onOpenSecuritySettings = { actionController.openSecuritySettings() },
                                    onOpenMessagesAndEmail = { actionController.openDefaultSmsApp() }
                                )
                            )
                        }
                    }
                }
            }
        }

        // Non-blocking full-screen red tint + perimeter border when >= 1 active threat
        RedAlertScreenOverlay(activeThreatCount = activeThreatCount)
    }

    triggeredOrder?.let { alert ->
        TriggeredOrderDialog(
            alert = alert,
            onCallNow = {
                viewModel.executeQuickCall(alert.targetContact.ifBlank { alert.targetName })
                viewModel.dismissTriggeredOrder(markCompleted = true)
            },
            onSendSms = {
                viewModel.executeQuickSms(alert.targetContact.ifBlank { alert.targetName }, alert.messageBody)
                viewModel.dismissTriggeredOrder(markCompleted = true)
            },
            onDismiss = {
                viewModel.dismissTriggeredOrder(markCompleted = false)
            }
        )
    }

    pendingSensitive?.let { (cmd, _) ->
        VaultGateDialog(
            commandPreview = cmd,
            onVerifyAndRun = { pass -> viewModel.confirmVaultAndExecutePending(pass) },
            onDismiss = { viewModel.dismissPendingSensitiveExecution() }
        )
    }
}

private fun tabIcon(tab: ZyroTab) = when (tab) {
    ZyroTab.ZYRO -> Icons.Filled.GraphicEq
    ZyroTab.SCHEDULES -> Icons.Filled.Schedule
    ZyroTab.SHIELD -> Icons.Filled.Shield
    ZyroTab.ACCESS -> Icons.Filled.AdminPanelSettings
}

@Composable
private fun TabIconWithBadge(
    tab: ZyroTab,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    activeThreatCount: Int
) {
    if (tab == ZyroTab.SHIELD && activeThreatCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = ZyroCrimson) {
                    Text(activeThreatCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
