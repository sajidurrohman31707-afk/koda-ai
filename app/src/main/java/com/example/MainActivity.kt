package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.OrbState
import com.example.security.BiometricAuthHelper
import com.example.security.SensitiveActionType
import com.example.security.configureAppCheck
import com.example.ui.MainViewModel
import com.example.ui.components.PrivacyAuditDialog
import com.example.ui.components.SensitiveActionDialog
import com.example.ui.screens.AssistScreen
import com.example.ui.screens.BridgeScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.SecurityScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.VoiceLabScreen
import com.example.ui.theme.VaultAssistTheme

private enum class KodaDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    ASSIST("assist", "Koda", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    CONTROLS("controls", "Controls", Icons.Filled.Tune, Icons.Outlined.Tune),
    BRIDGE("bridge", "PC Link", Icons.Filled.LaptopMac, Icons.Outlined.LaptopMac),
    SECURITY("security", "Security", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings),
    VAULT("vault", "Vault", Icons.Filled.Shield, Icons.Outlined.Shield),
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            KodaAiApp(activity = this)
        }
    }
}

@Composable
fun KodaAiApp(
    activity: FragmentActivity,
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val snapshot by viewModel.deviceSnapshot.collectAsStateWithLifecycle()
    val logs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val trustedDevices by viewModel.trustedDevices.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val bridgeState by viewModel.bridgeState.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val lastInput by viewModel.lastInput.collectAsStateWithLifecycle()
    val lastReply by viewModel.lastReply.collectAsStateWithLifecycle()

    val session by viewModel.sessionSnapshot.collectAsStateWithLifecycle()
    val secondsLeft by viewModel.sessionSecondsLeft.collectAsStateWithLifecycle()
    val keystoreStatus by viewModel.keystoreStatus.collectAsStateWithLifecycle()
    val deviceSecurity by viewModel.deviceSecurityState.collectAsStateWithLifecycle()
    val auditChainValid by viewModel.auditChainValid.collectAsStateWithLifecycle()
    val securityEvents by viewModel.securityEvents.collectAsStateWithLifecycle()
    val isVoiceBusy by viewModel.isVoiceBusy.collectAsStateWithLifecycle()
    val enrollmentProgress by viewModel.enrollmentProgress.collectAsStateWithLifecycle()
    val pendingSensitive by viewModel.pendingSensitiveRequest.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlockedThisSession.collectAsStateWithLifecycle()
    val speechPlaybackState by viewModel.speechPlaybackState.collectAsStateWithLifecycle()
    val voiceBenchmarks by viewModel.voiceBenchmarks.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(KodaDestination.ASSIST) }
    var showVoiceLab by remember { mutableStateOf(false) }
    var showPrivacyAudit by remember { mutableStateOf(false) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    // Lock Admin Mode when app is interrupted / sent to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.refreshDevice()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
        if (granted) {
            viewModel.startListening()
        } else {
            viewModel.emitMessage("Mic permission denied. You can still control via text or Biometrics.")
        }
    }

    val runBiometricAdminUnlock: () -> Unit = {
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = "Koda AI Admin Verification",
            subtitle = "Authenticate to unlock Admin Mode",
            onSuccess = { viewModel.onBiometricAdminSuccess() },
            onError = { err -> viewModel.onBiometricAdminFailed(err) },
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(currentDestination) {
        if (currentDestination != KodaDestination.ASSIST) {
            viewModel.refreshDevice()
        }
    }

    BackHandler(enabled = showVoiceLab) {
        showVoiceLab = false
    }

    BackHandler(enabled = !showVoiceLab && currentDestination != KodaDestination.ASSIST) {
        currentDestination = KodaDestination.ASSIST
    }

    val handleOrbTap: () -> Unit = {
        when (orbState) {
            OrbState.LISTENING -> viewModel.stopListening()
            OrbState.SPEAKING -> viewModel.stopSpeaking()
            else -> {
                if (prefs.microphoneDisabled) {
                    viewModel.emitMessage("Microphone disabled by owner switch in Security.")
                } else if (micGranted) {
                    viewModel.startListening()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    VaultAssistTheme(darkTheme = prefs.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail && !showVoiceLab) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                        ) {
                            KodaDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail && !showVoiceLab) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            KodaDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}"),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (showVoiceLab) {
                            VoiceLabScreen(
                                selectedVoiceId = prefs.selectedVoiceId,
                                selectedEmotionId = prefs.selectedEmotionStyle,
                                selectedPaceId = prefs.selectedPace,
                                playbackState = speechPlaybackState,
                                benchmarks = voiceBenchmarks,
                                onBack = { showVoiceLab = false },
                                onPreviewVoice = viewModel::previewVoice,
                                onInterrupt = viewModel::interruptSpeech,
                                onSelectVoice = viewModel::selectVoicePersona,
                                onSelectEmotion = viewModel::selectEmotionStyle,
                                onSelectPace = viewModel::selectSpeechPace,
                            )
                        } else {
                        Crossfade(targetState = currentDestination, label = "screen_crossfade") { dest ->
                            when (dest) {
                                KodaDestination.ASSIST -> AssistScreen(
                                    orbState = orbState,
                                    audioLevel = audioLevel,
                                    partialTranscript = partialTranscript,
                                    lastInput = lastInput,
                                    lastReply = lastReply,
                                    speakReplies = prefs.speakReplies,
                                    selectedVoiceId = prefs.selectedVoiceId,
                                    session = session,
                                    secondsLeft = secondsLeft,
                                    voiceEnrolled = prefs.voiceEnrolled,
                                    isVoiceBusy = isVoiceBusy,
                                    logs = logs,
                                    onOrbTap = handleOrbTap,
                                    onInterruptSpeech = viewModel::interruptSpeech,
                                    onOpenVoiceLab = { showVoiceLab = true },
                                    onSubmitCommand = { viewModel.runCommand(it, source = "TEXT") },
                                    onToggleSpeakReplies = { viewModel.setSpeakReplies(!prefs.speakReplies) },
                                    onOpenPrivacyAudit = { showPrivacyAudit = true },
                                    onAuthenticateBiometric = runBiometricAdminUnlock,
                                    onVerifyVoice = viewModel::verifyVoiceLive,
                                    onLockAdmin = viewModel::lockAdminSession,
                                    onDeleteLog = viewModel::deleteLog,
                                    onClearHistory = viewModel::clearHistory,
                                )

                                KodaDestination.CONTROLS -> ControlsScreen(
                                    snapshot = snapshot,
                                    routines = routines,
                                    installedApps = installedApps,
                                    onRefresh = viewModel::refreshDevice,
                                    onToggleTorch = viewModel::toggleTorch,
                                    onSetRingerMode = viewModel::setRingerMode,
                                    onSetVolume = viewModel::setVolume,
                                    onOpenSettings = viewModel::openSettings,
                                    onLaunchBuiltIn = viewModel::launchBuiltIn,
                                    onLaunchApp = viewModel::launchApp,
                                    onRunRoutine = viewModel::runRoutine,
                                    onAddRoutine = { name, desc, cmds ->
                                        viewModel.addRoutine(name, desc, "work", cmds)
                                    },
                                    onDeleteRoutine = viewModel::deleteRoutine,
                                )

                                KodaDestination.BRIDGE -> BridgeScreen(
                                    bridgeState = bridgeState,
                                    trustedDevices = trustedDevices,
                                    onToggleServer = viewModel::toggleBridgeServer,
                                    onRegeneratePin = viewModel::regenerateBridgePin,
                                    onCopyText = viewModel::copyText,
                                    onAddTrustedDevice = viewModel::addTrustedDevice,
                                    onDeleteTrustedDevice = viewModel::deleteTrustedDevice,
                                )

                                KodaDestination.SECURITY -> SecurityScreen(
                                    session = session,
                                    secondsLeft = secondsLeft,
                                    prefs = prefs,
                                    keystoreStatus = keystoreStatus,
                                    deviceSecurity = deviceSecurity,
                                    isVoiceBusy = isVoiceBusy,
                                    enrollmentProgress = enrollmentProgress,
                                    auditChainValid = auditChainValid,
                                    securityEvents = securityEvents,
                                    onAuthenticateBiometric = runBiometricAdminUnlock,
                                    onTriggerWakePhrase = viewModel::triggerWakePhraseAuth,
                                    onVerifyVoice = viewModel::verifyVoiceLive,
                                    onEnrollVoiceSample = {
                                        if (micGranted) viewModel.enrollVoiceSample()
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    onClearVoiceProfile = viewModel::clearVoiceProfileWithAuth,
                                    onUpdateWakePhrase = viewModel::updateWakePhrase,
                                    onUpdateTimeoutMinutes = viewModel::updateTimeoutMinutes,
                                    onEmergencyStop = viewModel::emergencyStop,
                                    onLockAdminSession = viewModel::lockAdminSession,
                                    onSetMicDisabled = viewModel::setMicrophoneDisabled,
                                    onRevokeAgentPermissions = viewModel::revokeAgentPermissions,
                                    onRestoreAgentPermissions = viewModel::restoreAgentPermissionsWithAuth,
                                    onSignOutAllSessions = viewModel::signOutAllAgentSessions,
                                )

                                KodaDestination.VAULT -> VaultScreen(
                                    notes = notes,
                                    prefs = prefs,
                                    micGranted = micGranted,
                                    bridgeRunning = bridgeState.isRunning,
                                    vaultUnlocked = vaultUnlocked,
                                    onUnlockVault = viewModel::unlockPrivateVaultSession,
                                    onExportNotes = {
                                        viewModel.requestSensitiveAction(
                                            SensitiveActionType.SHARE_PRIVATE,
                                            "Export ${notes.size} private note(s) outside Koda AI",
                                        ) {
                                            val export = viewModel.formatNotesForExport(notes)
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Koda AI Notes")
                                                putExtra(Intent.EXTRA_TEXT, export)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Export notes locally"))
                                        }
                                    },
                                    onAddNote = viewModel::addNote,
                                    onToggleDone = viewModel::toggleNoteDone,
                                    onTogglePin = viewModel::toggleNotePinned,
                                    onDeleteNote = viewModel::deleteNote,
                                    onCopyText = viewModel::copyText,
                                    onSetSpeakReplies = viewModel::setSpeakReplies,
                                    onSetDarkTheme = viewModel::setDarkTheme,
                                    onSetReplyLanguage = viewModel::setReplyLanguage,
                                    onOpenVoiceLab = { showVoiceLab = true },
                                    onClearHistory = viewModel::clearHistory,
                                    formatExport = viewModel::formatNotesForExport,
                                )
                            }
                        }
                        }
                    }
                }
            }

            if (showPrivacyAudit) {
                PrivacyAuditDialog(
                    micGranted = micGranted,
                    bridgeRunning = bridgeState.isRunning,
                    onDismiss = { showPrivacyAudit = false },
                )
            }

            pendingSensitive?.let { req ->
                SensitiveActionDialog(
                    title = req.type.title,
                    reason = req.type.promptReason,
                    summary = req.summary,
                    onConfirmWithBiometric = {
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            title = req.type.title,
                            subtitle = req.type.promptReason,
                            onSuccess = { viewModel.approvePendingSensitiveAction() },
                            onError = { err -> viewModel.cancelPendingSensitiveAction(err) },
                        )
                    },
                    onCancel = { viewModel.cancelPendingSensitiveAction() },
                )
            }
        }
    }
}
