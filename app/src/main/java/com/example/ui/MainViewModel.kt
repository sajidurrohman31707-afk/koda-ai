package com.example.ui

import android.app.Application
import android.media.AudioManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CommandLogEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.RoutineEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.local.TrustedDeviceEntity
import com.example.data.local.UserPrefs
import com.example.data.local.VaultDatabase
import com.example.data.local.VaultNoteEntity
import com.example.data.local.VaultRepository
import com.example.engine.BridgeState
import com.example.engine.DeviceController
import com.example.engine.DeviceSnapshot
import com.example.engine.LaunchableApp
import com.example.engine.LocalBridgeServer
import com.example.engine.LocalCommandEngine
import com.example.engine.OrbState
import com.example.engine.RingerModeState
import com.example.engine.VoiceAssistantManager
import com.example.security.AcousticSampleFeatures
import com.example.security.AdminSessionManager
import com.example.security.AdminSessionMode
import com.example.security.AdminSessionSnapshot
import com.example.security.BiometricAuthHelper
import com.example.security.DeviceSecurityState
import com.example.security.EnrolledVoiceTemplate
import com.example.security.KeystoreProtectionStatus
import com.example.security.KeystoreVault
import com.example.security.PendingSensitiveRequest
import com.example.security.SensitiveActionGuard
import com.example.security.SensitiveActionType
import com.example.security.VoiceBiometricsEngine
import com.example.security.VoiceVerificationStatus
import com.example.voice.KodaEmotionStyle
import com.example.voice.KodaSpeechPace
import com.example.voice.NeuralSpeechEngine
import com.example.voice.SpeechPlaybackState
import com.example.voice.VoiceBenchmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val database = VaultDatabase.getInstance(context)
    val repository = VaultRepository(database)
    private val prefsRepository = PreferencesRepository(context)
    val deviceController = DeviceController(context)
    private val commandEngine = LocalCommandEngine(deviceController, repository)

    private val keystoreVault = KeystoreVault(context)
    private val sessionManager = AdminSessionManager()

    private var enrolledTemplate: EnrolledVoiceTemplate? = null
    private val recentReplaySignatures = LinkedHashSet<String>()
    private val recentVectors = ArrayDeque<DoubleArray>()
    private val enrollmentSamples = mutableListOf<AcousticSampleFeatures>()

    private val _sessionSnapshot = MutableStateFlow(sessionManager.state)
    val sessionSnapshot: StateFlow<AdminSessionSnapshot> = _sessionSnapshot.asStateFlow()

    private val _sessionSecondsLeft = MutableStateFlow(0L)
    val sessionSecondsLeft: StateFlow<Long> = _sessionSecondsLeft.asStateFlow()

    private val _keystoreStatus = MutableStateFlow(keystoreVault.inspectProtectionStatus())
    val keystoreStatus: StateFlow<KeystoreProtectionStatus> = _keystoreStatus.asStateFlow()

    private val _deviceSecurityState = MutableStateFlow(BiometricAuthHelper.inspectDeviceSecurity(context))
    val deviceSecurityState: StateFlow<DeviceSecurityState> = _deviceSecurityState.asStateFlow()

    private val _auditChainValid = MutableStateFlow(true)
    val auditChainValid: StateFlow<Boolean> = _auditChainValid.asStateFlow()

    private val _isVoiceBusy = MutableStateFlow(false)
    val isVoiceBusy: StateFlow<Boolean> = _isVoiceBusy.asStateFlow()

    private val _enrollmentProgress = MutableStateFlow(0) // 0..3
    val enrollmentProgress: StateFlow<Int> = _enrollmentProgress.asStateFlow()

    private val _pendingSensitiveRequest = MutableStateFlow<PendingSensitiveRequest?>(null)
    val pendingSensitiveRequest: StateFlow<PendingSensitiveRequest?> = _pendingSensitiveRequest.asStateFlow()

    private val _vaultUnlockedThisSession = MutableStateFlow(false)
    val vaultUnlockedThisSession: StateFlow<Boolean> = _vaultUnlockedThisSession.asStateFlow()

    private val _lastInput = MutableStateFlow("")
    val lastInput: StateFlow<String> = _lastInput.asStateFlow()

    private val _lastReply = MutableStateFlow(
        "Koda AI is locked. Say \"Koda, I am here.\" to start authentication, or verify with Android Biometrics."
    )
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _installedApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val installedApps: StateFlow<List<LaunchableApp>> = _installedApps.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val prefs: StateFlow<UserPrefs> = prefsRepository.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPrefs(),
    )

    val deviceSnapshot: StateFlow<DeviceSnapshot> = deviceController.snapshot

    val recentLogs: StateFlow<List<CommandLogEntity>> = repository.recentLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val notes: StateFlow<List<VaultNoteEntity>> = repository.notes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val routines: StateFlow<List<RoutineEntity>> = repository.routines.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val trustedDevices: StateFlow<List<TrustedDeviceEntity>> = repository.trustedDevices.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val securityEvents: StateFlow<List<SecurityEventEntity>> = repository.securityEvents.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val voiceManager = VoiceAssistantManager(
        context = context,
        onResult = { spoken ->
            runCommand(spoken, source = "VOICE")
        },
        onErrorMessage = { err ->
            _lastReply.value = err
            emitMessage(err)
        },
    )

    val orbState: StateFlow<OrbState> = voiceManager.orbState
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val audioLevel: StateFlow<Float> = voiceManager.audioLevel

    val neuralSpeechEngine = NeuralSpeechEngine()
    val speechPlaybackState: StateFlow<SpeechPlaybackState> = neuralSpeechEngine.playbackState
    val voiceBenchmarks: StateFlow<Map<String, VoiceBenchmark>> = neuralSpeechEngine.benchmarks

    val bridgeServer = LocalBridgeServer(
        deviceController = deviceController,
        isRemoteAllowed = {
            !prefs.value.emergencyStopEngaged &&
                !prefs.value.agentPermissionsRevoked &&
                _sessionSnapshot.value.isAdminActive
        },
        onSpeakFromPc = { message ->
            viewModelScope.launch(Dispatchers.Main) {
                if (prefs.value.speakReplies) {
                    speakNeural(message)
                }
                _lastReply.value = "PC message: \"$message\""
            }
        },
        onNoteFromPc = { text ->
            repository.addNote(
                title = "From PC (LAN)",
                content = text,
                isReminder = false,
            )
            emitMessage("Saved private note received from PC")
        },
        onClientSeen = { ip ->
            repository.touchTrustedDevice(ip)
        },
        onLogCommand = { input, reply, ok ->
            repository.addLog(
                CommandLogEntity(
                    inputText = input,
                    responseText = reply,
                    actionTag = "PC_LAN",
                    source = "PC_LAN",
                    success = ok,
                )
            )
        },
        onSecurityEvent = { severity, type, detail ->
            recordSecurityEvent(severity, type, "PC_LAN", detail)
        },
    )

    val bridgeState: StateFlow<BridgeState> = bridgeServer.state

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.seedStarterRoutinesIfNeeded()
            _installedApps.value = deviceController.getLaunchableApps()
            keystoreVault.loadDecryptedTemplate()?.let { raw ->
                enrolledTemplate = EnrolledVoiceTemplate.fromJsonString(raw)
            }
            _auditChainValid.value = repository.verifySecurityChain()
        }

        // Sync persisted security prefs into AdminSessionManager
        viewModelScope.launch {
            prefs.collect { p ->
                sessionManager.configureWakePhrase(p.wakePhrase)
                sessionManager.configureTimeoutMinutes(p.adminTimeoutMinutes)
                if (p.emergencyStopEngaged && sessionManager.state.mode != AdminSessionMode.EMERGENCY_STOPPED) {
                    sessionManager.activateEmergencyStop()
                    _vaultUnlockedThisSession.value = false
                }
                _sessionSnapshot.value = sessionManager.state
            }
        }

        // Sync neural speech playback status into OrbState for instant barge-in UI
        viewModelScope.launch {
            neuralSpeechEngine.playbackState.collect { state ->
                when (state) {
                    is SpeechPlaybackState.Streaming -> voiceManager.setSpeaking(true)
                    SpeechPlaybackState.Idle,
                    is SpeechPlaybackState.Completed,
                    is SpeechPlaybackState.Error,
                    -> voiceManager.setSpeaking(false)
                    is SpeechPlaybackState.Loading -> {}
                }
            }
        }

        // Live session expiration ticker
        viewModelScope.launch {
            while (isActive) {
                val expired = sessionManager.refreshExpiry()
                if (expired) {
                    _sessionSnapshot.value = sessionManager.state
                    _vaultUnlockedThisSession.value = false
                    if (sessionManager.state.mode == AdminSessionMode.LOCKED) {
                        recordSecurityEvent("INFO", "SESSION_EXPIRED", "SYSTEM", "Admin Mode session expired automatically")
                        _lastReply.value = "Admin Mode expired automatically. Please re-authenticate."
                    }
                }
                val now = System.currentTimeMillis()
                _sessionSecondsLeft.value = when (sessionManager.state.mode) {
                    AdminSessionMode.ADMIN_ACTIVE -> sessionManager.state.remainingSeconds(now)
                    AdminSessionMode.COOLDOWN_LOCKED -> sessionManager.state.cooldownRemainingSeconds(now)
                    else -> 0L
                }
                delay(1000)
            }
        }
    }

    private fun recordSecurityEvent(severity: String, eventType: String, actor: String, detail: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.logSecurityEvent(severity, eventType, actor, detail)
            _auditChainValid.value = repository.verifySecurityChain()
        }
    }

    private fun isDeviceLocked(): Boolean {
        val state = BiometricAuthHelper.inspectDeviceSecurity(context)
        _deviceSecurityState.value = state
        return state.isDeviceLocked
    }

    fun refreshDevice() {
        deviceController.refreshSnapshot()
        bridgeServer.refreshIp()
        _deviceSecurityState.value = BiometricAuthHelper.inspectDeviceSecurity(context)
        _keystoreStatus.value = keystoreVault.inspectProtectionStatus()
        viewModelScope.launch(Dispatchers.IO) {
            _auditChainValid.value = repository.verifySecurityChain()
        }
    }

    fun onAppBackgrounded() {
        if (sessionManager.state.mode == AdminSessionMode.ADMIN_ACTIVE ||
            sessionManager.state.mode == AdminSessionMode.AUTHENTICATING ||
            sessionManager.state.mode == AdminSessionMode.WAKE_DETECTED
        ) {
            sessionManager.onSessionInterrupted("App left foreground; session locked for safety.")
            _sessionSnapshot.value = sessionManager.state
            _vaultUnlockedThisSession.value = false
            voiceManager.stopListening()
            neuralSpeechEngine.interrupt()
            recordSecurityEvent("INFO", "SESSION_INTERRUPTED", "SYSTEM", "App backgrounded — Admin Mode locked")
        }
    }

    fun startListening() {
        if (prefs.value.microphoneDisabled) {
            emitMessage("Microphone is disabled by owner security switch.")
            _lastReply.value = "Microphone disabled. Re-enable it in Security settings."
            return
        }
        if (prefs.value.emergencyStopEngaged) {
            emitMessage("Emergency Stop active. Verify with Android Biometrics to recover.")
            return
        }
        if (isDeviceLocked()) {
            emitMessage("Device is locked. Unlock your phone using Android's lock screen first.")
            recordSecurityEvent("WARN", "LOCKED_DEVICE_BLOCK", "SYSTEM", "Blocked listening while Android lock screen is active")
            return
        }
        // Instant barge-in: silence neural playback immediately before capturing speech
        neuralSpeechEngine.interrupt()
        voiceManager.startListening(prefs.value.replyLanguage)
    }

    fun stopListening() {
        voiceManager.stopListening()
    }

    fun stopSpeaking() {
        neuralSpeechEngine.interrupt()
        voiceManager.stopSpeaking()
    }

    fun interruptSpeech() {
        stopSpeaking()
    }

    private fun speakNeural(text: String) {
        val currentPrefs = prefs.value
        neuralSpeechEngine.speak(
            text = text,
            voiceId = currentPrefs.selectedVoiceId,
            emotion = KodaEmotionStyle.fromId(currentPrefs.selectedEmotionStyle),
            pace = KodaSpeechPace.fromId(currentPrefs.selectedPace),
            onStarted = {
                voiceManager.setProcessing(false)
                voiceManager.setSpeaking(true)
            },
            onFinished = {
                voiceManager.setSpeaking(false)
            },
            onError = { err ->
                voiceManager.setProcessing(false)
                voiceManager.setSpeaking(false)
                emitMessage("Neural voice unavailable: $err")
            },
        )
    }

    fun previewVoice(voiceId: String, text: String) {
        val currentPrefs = prefs.value
        neuralSpeechEngine.speak(
            text = text,
            voiceId = voiceId,
            emotion = KodaEmotionStyle.fromId(currentPrefs.selectedEmotionStyle),
            pace = KodaSpeechPace.fromId(currentPrefs.selectedPace),
            onStarted = { voiceManager.setSpeaking(true) },
            onFinished = { voiceManager.setSpeaking(false) },
            onError = { err ->
                voiceManager.setSpeaking(false)
                emitMessage("Preview failed: $err")
            },
        )
    }

    fun selectVoicePersona(voiceId: String) {
        viewModelScope.launch {
            prefsRepository.setSelectedVoiceId(voiceId)
            emitMessage("Koda voice set to $voiceId")
        }
    }

    fun selectEmotionStyle(styleId: String) {
        viewModelScope.launch {
            prefsRepository.setSelectedEmotionStyle(styleId)
        }
    }

    fun selectSpeechPace(paceId: String) {
        viewModelScope.launch {
            prefsRepository.setSelectedPace(paceId)
        }
    }

    // ---- Wake Phrase & Voice Identity Enrollment / Verification ----

    fun triggerWakePhraseAuth() {
        if (isDeviceLocked()) {
            _lastReply.value = "Device is locked. Unlock Android first before starting Admin authentication."
            recordSecurityEvent("WARN", "LOCKED_DEVICE_BLOCK", "SYSTEM", "Wake blocked on locked device")
            return
        }
        val next = sessionManager.onWakePhraseDetected()
        _sessionSnapshot.value = next
        if (next.mode == AdminSessionMode.WAKE_DETECTED) {
            _lastReply.value = "Wake phrase detected. Starting verification session — Admin Mode is NOT active yet. Challenge: \"${next.livenessChallenge}\"."
            recordSecurityEvent("INFO", "WAKE_DETECTED", "VOICE", "Wake phrase activated pending auth session")
        } else {
            _lastReply.value = next.lastDenialReason ?: "Authentication unavailable."
        }
    }

    fun enrollVoiceSample() {
        if (prefs.value.microphoneDisabled) {
            emitMessage("Enable Microphone first to record your owner voice profile.")
            return
        }
        if (_isVoiceBusy.value) return
        _isVoiceBusy.value = true
        viewModelScope.launch {
            val pcm = VoiceBiometricsEngine.recordPcmSample(durationMs = 2600)
            if (pcm == null) {
                emitMessage("Microphone capture unavailable here. You can still use Android Biometrics!")
                _isVoiceBusy.value = false
                return@launch
            }
            val features = VoiceBiometricsEngine.extractFeatures(pcm)
            if (features.rmsEnergy < 0.008 || features.silenceRatio > 0.92) {
                emitMessage("Sample too quiet. Speak clearly and try again.")
                _isVoiceBusy.value = false
                return@launch
            }
            enrollmentSamples.add(features)
            _enrollmentProgress.value = enrollmentSamples.size.coerceAtMost(3)
            if (enrollmentSamples.size >= 3) {
                val template = VoiceBiometricsEngine.buildTemplate(enrollmentSamples)
                if (template != null) {
                    val saved = keystoreVault.saveEncryptedTemplate(template.toJsonString())
                    if (saved) {
                        enrolledTemplate = template
                        prefsRepository.setVoiceEnrollmentMeta(true, template.enrolledAt, template.sampleCount)
                        recordSecurityEvent("INFO", "VOICE_ENROLLED", "OWNER", "Encrypted owner voice profile stored in Android Keystore")
                        emitMessage("Owner voice profile enrolled & encrypted in Keystore!")
                    } else {
                        emitMessage("Keystore encryption failed; voice template was not saved.")
                    }
                }
                enrollmentSamples.clear()
                _enrollmentProgress.value = 0
            } else {
                emitMessage("Captured sample ${enrollmentSamples.size}/3. Record next sample.")
            }
            _isVoiceBusy.value = false
        }
    }

    fun clearVoiceProfileWithAuth() {
        requestSensitiveAction(
            SensitiveActionType.CHANGE_SECURITY,
            "Remove enrolled owner voice profile from Keystore",
        ) {
            keystoreVault.clearTemplate()
            enrolledTemplate = null
            enrollmentSamples.clear()
            _enrollmentProgress.value = 0
            viewModelScope.launch {
                prefsRepository.setVoiceEnrollmentMeta(false, 0L, 0)
            }
            recordSecurityEvent("WARN", "VOICE_CLEARED", "OWNER", "Owner voice profile deleted from Keystore")
            emitMessage("Owner voice profile removed.")
        }
    }

    fun verifyVoiceLive() {
        if (prefs.value.microphoneDisabled) {
            emitMessage("Microphone is disabled.")
            return
        }
        if (isDeviceLocked()) {
            emitMessage("Unlock your phone's lock screen first.")
            return
        }
        if (_isVoiceBusy.value) return
        _isVoiceBusy.value = true
        sessionManager.beginAuthenticating()
        _sessionSnapshot.value = sessionManager.state

        viewModelScope.launch {
            val pcm = VoiceBiometricsEngine.recordPcmSample(durationMs = 2600)
            if (pcm == null) {
                sessionManager.onAuthenticationFailed("Microphone audio capture unavailable. Use Android Biometrics.")
                _sessionSnapshot.value = sessionManager.state
                _lastReply.value = "Audio capture unavailable — please use Android Biometrics / Device Credential fallback."
                _isVoiceBusy.value = false
                return@launch
            }
            val candidate = VoiceBiometricsEngine.extractFeatures(pcm)
            val result = VoiceBiometricsEngine.verifySpeaker(
                template = enrolledTemplate,
                candidate = candidate,
                recentReplaySignatures = recentReplaySignatures,
                recentVectors = recentVectors.toList(),
            )
            // Keep bounded replay cache
            recentReplaySignatures.add(candidate.replaySignature)
            if (recentReplaySignatures.size > 12) {
                recentReplaySignatures.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
            recentVectors.addLast(candidate.vector)
            while (recentVectors.size > 10) recentVectors.removeFirst()

            if (result.isVerified) {
                sessionManager.onAuthenticationSucceeded("Local Voice Profile (${(result.similarityScore * 100).toInt()}%)")
                _sessionSnapshot.value = sessionManager.state
                _lastReply.value = "Admin Mode activated. ${result.message}"
                recordSecurityEvent("INFO", "AUTH_OK", "VOICE", result.message)
                emitMessage("Admin Mode active")
            } else {
                val suspicious = result.status == VoiceVerificationStatus.REJECTED_REPLAY_SUSPECTED
                sessionManager.onAuthenticationFailed(result.message, suspiciousReplay = suspicious)
                _sessionSnapshot.value = sessionManager.state
                _lastReply.value = result.message
                recordSecurityEvent(
                    if (suspicious) "CRITICAL" else "WARN",
                    if (suspicious) "REPLAY_BLOCK" else "AUTH_FAIL",
                    "VOICE",
                    result.message,
                )
                emitMessage(result.message)
            }
            _isVoiceBusy.value = false
        }
    }

    fun onBiometricAdminSuccess() {
        val wasEmergency = sessionManager.state.mode == AdminSessionMode.EMERGENCY_STOPPED ||
            prefs.value.emergencyStopEngaged
        if (wasEmergency) {
            viewModelScope.launch {
                prefsRepository.setEmergencyStopEngaged(false)
            }
            sessionManager.clearEmergencyStopWithBiometric()
            recordSecurityEvent("INFO", "EMERGENCY_CLEARED", "OWNER", "Emergency Stop cleared via Android Biometrics")
            _lastReply.value = "Emergency Stop cleared. Admin Mode active."
            emitMessage("Emergency Stop cleared — Admin Mode active")
        } else {
            sessionManager.onAuthenticationSucceeded("Android Biometric / Device Credential")
            recordSecurityEvent("INFO", "AUTH_OK", "OWNER", "Admin Mode unlocked via Android BiometricPrompt")
            _lastReply.value = "Identity verified via Android Biometrics. Admin Mode is now active."
            emitMessage("Admin Mode active")
        }
        _sessionSnapshot.value = sessionManager.state
    }

    fun onBiometricAdminFailed(message: String) {
        sessionManager.onAuthenticationFailed("Biometric verification failed: $message")
        _sessionSnapshot.value = sessionManager.state
        recordSecurityEvent("WARN", "AUTH_FAIL", "OWNER", "Biometric verification cancelled/failed: $message")
        emitMessage(message)
    }

    // ---- Sensitive Action Step-Up Gate ----

    fun requestSensitiveAction(
        type: SensitiveActionType,
        summary: String,
        onApproved: () -> Unit,
    ) {
        if (isDeviceLocked()) {
            emitMessage("Phone is locked. Unlock Android lock screen first.")
            recordSecurityEvent("WARN", "LOCKED_DEVICE_BLOCK", "SYSTEM", "Sensitive action blocked on locked device: ${type.name}")
            return
        }
        _pendingSensitiveRequest.value = PendingSensitiveRequest(
            type = type,
            summary = summary,
            onApproved = onApproved,
        )
    }

    fun approvePendingSensitiveAction() {
        val req = _pendingSensitiveRequest.value ?: return
        _pendingSensitiveRequest.value = null
        recordSecurityEvent("INFO", "SENSITIVE_APPROVED", "OWNER", "${req.type.name}: ${req.summary}")
        req.onApproved()
    }

    fun cancelPendingSensitiveAction(reason: String = "Owner cancelled sensitive confirmation") {
        val req = _pendingSensitiveRequest.value ?: return
        _pendingSensitiveRequest.value = null
        recordSecurityEvent("WARN", "SENSITIVE_DENIED", "OWNER", "${req.type.name}: $reason")
        emitMessage("Action blocked — confirmation required.")
    }

    fun unlockPrivateVaultSession() {
        requestSensitiveAction(
            SensitiveActionType.ACCESS_SENSITIVE,
            "Reveal private notes and reminders",
        ) {
            _vaultUnlockedThisSession.value = true
            emitMessage("Private Vault unlocked for this session")
        }
    }

    // ---- Emergency & Manual Security Controls ----

    fun emergencyStop() {
        voiceManager.stopListening()
        neuralSpeechEngine.interrupt()
        voiceManager.stopSpeaking()
        bridgeServer.stop()
        bridgeServer.regeneratePin()
        sessionManager.activateEmergencyStop()
        _sessionSnapshot.value = sessionManager.state
        _vaultUnlockedThisSession.value = false
        viewModelScope.launch {
            prefsRepository.setEmergencyStopEngaged(true)
            prefsRepository.setMicrophoneDisabled(true)
            prefsRepository.setAgentPermissionsRevoked(true)
        }
        recordSecurityEvent(
            "CRITICAL",
            "EMERGENCY_STOP",
            "OWNER",
            "Emergency Stop engaged: Admin locked, mic disabled, PC bridge stopped, PIN rotated",
        )
        _lastReply.value = "EMERGENCY STOP ACTIVE. All controls locked, mic disabled, and remote sessions revoked."
        emitMessage("Emergency Stop activated!")
    }

    fun lockAdminSession() {
        sessionManager.lockSession("Locked manually by owner.")
        _sessionSnapshot.value = sessionManager.state
        _vaultUnlockedThisSession.value = false
        voiceManager.stopListening()
        recordSecurityEvent("INFO", "MANUAL_LOCK", "OWNER", "Owner manually locked Admin Mode")
        _lastReply.value = "Admin Mode locked. Authentication required for device controls."
        emitMessage("Admin Mode locked")
    }

    fun setMicrophoneDisabled(disabled: Boolean) {
        if (!disabled) {
            requestSensitiveAction(
                SensitiveActionType.CHANGE_SECURITY,
                "Re-enable microphone access for Koda AI",
            ) {
                viewModelScope.launch { prefsRepository.setMicrophoneDisabled(false) }
                recordSecurityEvent("INFO", "MIC_ENABLED", "OWNER", "Microphone re-enabled after verification")
                emitMessage("Microphone enabled")
            }
        } else {
            voiceManager.stopListening()
            viewModelScope.launch { prefsRepository.setMicrophoneDisabled(true) }
            recordSecurityEvent("WARN", "MIC_DISABLED", "OWNER", "Microphone kill-switch activated")
            emitMessage("Microphone disabled")
        }
    }

    fun revokeAgentPermissions() {
        bridgeServer.stop()
        bridgeServer.regeneratePin()
        viewModelScope.launch {
            prefsRepository.setAgentPermissionsRevoked(true)
        }
        recordSecurityEvent("WARN", "PERMISSION_REVOKE", "OWNER", "Revoked agent remote control permissions & rotated LAN PIN")
        emitMessage("Agent permissions revoked & PC PIN rotated")
    }

    fun restoreAgentPermissionsWithAuth() {
        requestSensitiveAction(
            SensitiveActionType.CHANGE_SECURITY,
            "Restore local PC bridge agent permissions",
        ) {
            viewModelScope.launch { prefsRepository.setAgentPermissionsRevoked(false) }
            recordSecurityEvent("INFO", "PERMISSION_RESTORE", "OWNER", "Restored local PC agent permissions")
            emitMessage("Agent permissions restored")
        }
    }

    fun signOutAllAgentSessions() {
        voiceManager.stopListening()
        neuralSpeechEngine.interrupt()
        voiceManager.stopSpeaking()
        bridgeServer.stop()
        bridgeServer.regeneratePin()
        sessionManager.lockSession("Signed out of all agent sessions.")
        _sessionSnapshot.value = sessionManager.state
        _vaultUnlockedThisSession.value = false
        viewModelScope.launch {
            repository.clearAllTrustedDevices()
        }
        recordSecurityEvent("WARN", "SIGNOUT_ALL", "OWNER", "Signed out all local & PC agent sessions; cleared trusted PCs")
        emitMessage("Signed out of all agent sessions")
    }

    fun updateWakePhrase(phrase: String) {
        requestSensitiveAction(
            SensitiveActionType.CHANGE_SECURITY,
            "Update Admin wake phrase to \"$phrase\"",
        ) {
            viewModelScope.launch { prefsRepository.setWakePhrase(phrase) }
            sessionManager.configureWakePhrase(phrase)
            _sessionSnapshot.value = sessionManager.state
            recordSecurityEvent("INFO", "WAKE_UPDATED", "OWNER", "Custom wake phrase updated")
            emitMessage("Custom wake phrase saved")
        }
    }

    fun updateTimeoutMinutes(minutes: Int) {
        requestSensitiveAction(
            SensitiveActionType.CHANGE_SECURITY,
            "Change Admin auto-expire timeout to $minutes min",
        ) {
            viewModelScope.launch { prefsRepository.setAdminTimeoutMinutes(minutes) }
            sessionManager.configureTimeoutMinutes(minutes)
            _sessionSnapshot.value = sessionManager.state
            recordSecurityEvent("INFO", "TIMEOUT_UPDATED", "OWNER", "Session timeout set to $minutes min")
            emitMessage("Auto-lock set to $minutes min")
        }
    }

    // ---- Protected Command Execution ----

    fun runCommand(rawInput: String, source: String = "TEXT") {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        _lastInput.value = trimmed

        // Check Android lock screen first
        if (isDeviceLocked()) {
            val msg = "Device is locked. Unlock your phone using Android's lock screen first."
            _lastReply.value = msg
            recordSecurityEvent("WARN", "LOCKED_DEVICE_BLOCK", source, "Blocked command while device locked")
            emitMessage(msg)
            return
        }

        // Check wake phrase FIRST — never grants Admin Mode!
        if (sessionManager.matchesWakePhrase(trimmed)) {
            triggerWakePhraseAuth()
            return
        }

        // Check Admin Mode session expiry & gate
        sessionManager.refreshExpiry()
        _sessionSnapshot.value = sessionManager.state
        if (!_sessionSnapshot.value.isAdminActive) {
            val denial = when (_sessionSnapshot.value.mode) {
                AdminSessionMode.EMERGENCY_STOPPED ->
                    "Emergency Stop is active. Verify with Android Biometrics to recover."
                AdminSessionMode.COOLDOWN_LOCKED ->
                    "Locked due to suspicious/failed attempts. Use Android Biometrics or wait."
                else ->
                    "Authentication required. Say \"${_sessionSnapshot.value.wakePhrase}\" or tap Verify with Biometrics to unlock Admin Mode."
            }
            _lastReply.value = denial
            viewModelScope.launch {
                repository.addLog(
                    CommandLogEntity(
                        inputText = trimmed,
                        responseText = "BLOCKED — $denial",
                        actionTag = "DENIED",
                        source = source,
                        success = false,
                    )
                )
            }
            recordSecurityEvent("WARN", "UNAUTHORIZED_CMD", source, "Blocked command while locked: ${trimmed.take(40)}")
            emitMessage("Authentication required")
            return
        }

        // Check sensitive command step-up gate
        val sensitive = SensitiveActionGuard.classifyCommand(trimmed)
        if (sensitive != null) {
            requestSensitiveAction(
                type = sensitive,
                summary = "Command: \"$trimmed\"",
            ) {
                executeAuthorizedCommand(trimmed, source)
            }
            return
        }

        executeAuthorizedCommand(trimmed, source)
    }

    private fun executeAuthorizedCommand(trimmed: String, source: String) {
        voiceManager.setProcessing(true)
        viewModelScope.launch {
            val result = commandEngine.execute(
                rawInput = trimmed,
                bridgeUrlProvider = { bridgeState.value.accessUrl },
                languageMode = prefs.value.replyLanguage,
            )
            _lastReply.value = result.responseText
            repository.addLog(
                CommandLogEntity(
                    inputText = trimmed,
                    responseText = result.responseText,
                    actionTag = result.actionTag,
                    source = source,
                    success = result.success,
                )
            )
            voiceManager.setProcessing(false)
            if (prefs.value.speakReplies) {
                speakNeural(result.responseText)
            }
            deviceController.refreshSnapshot()
        }
    }

    private fun requireAdminForControl(actionLabel: String, block: () -> Unit) {
        if (isDeviceLocked()) {
            emitMessage("Unlock Android lock screen first.")
            return
        }
        sessionManager.refreshExpiry()
        _sessionSnapshot.value = sessionManager.state
        if (!_sessionSnapshot.value.isAdminActive) {
            emitMessage("Admin authentication required to $actionLabel.")
            recordSecurityEvent("WARN", "UNAUTHORIZED_CTRL", "OWNER", "Blocked control ($actionLabel) while locked")
            return
        }
        block()
    }

    fun runRoutine(routine: RoutineEntity) = requireAdminForControl("run routine") {
        val steps = routine.commandsDelimited.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (steps.isEmpty()) return@requireAdminForControl
        viewModelScope.launch {
            val summaryLines = mutableListOf<String>()
            for (step in steps) {
                val res = commandEngine.execute(
                    rawInput = step,
                    bridgeUrlProvider = { bridgeState.value.accessUrl },
                    languageMode = prefs.value.replyLanguage,
                )
                summaryLines.add(res.responseText)
                delay(180)
            }
            val summary = summaryLines.joinToString(" • ")
            _lastInput.value = "Routine: ${routine.name}"
            _lastReply.value = summary
            repository.markRoutineRun(routine)
            repository.addLog(
                CommandLogEntity(
                    inputText = "Routine: ${routine.name}",
                    responseText = summary,
                    actionTag = "ROUTINE",
                    source = "ROUTINE",
                    success = true,
                )
            )
            emitMessage("Ran routine: ${routine.name}")
            deviceController.refreshSnapshot()
        }
    }

    fun addRoutine(name: String, description: String, iconKey: String, commandsText: String) =
        requireAdminForControl("create routine") {
            val commands = commandsText.split(",", "|", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (name.isBlank() || commands.isEmpty()) {
                emitMessage("Enter a routine name and at least one command.")
                return@requireAdminForControl
            }
            viewModelScope.launch {
                repository.addRoutine(name, description.ifBlank { commands.joinToString(" → ") }, iconKey, commands)
                emitMessage("Saved local routine: $name")
            }
        }

    fun deleteRoutine(routine: RoutineEntity) {
        requestSensitiveAction(
            SensitiveActionType.DELETE_DATA,
            "Delete routine \"${routine.name}\"",
        ) {
            viewModelScope.launch {
                repository.deleteRoutine(routine)
                emitMessage("Deleted routine: ${routine.name}")
            }
        }
    }

    fun toggleTorch() = requireAdminForControl("toggle flashlight") {
        val (ok, msg) = deviceController.toggleTorch()
        _lastReply.value = msg
        emitMessage(msg)
        viewModelScope.launch {
            repository.addLog(
                CommandLogEntity(
                    inputText = "Toggle Flashlight",
                    responseText = msg,
                    actionTag = "TORCH",
                    source = "TEXT",
                    success = ok,
                )
            )
        }
    }

    fun setVolume(stream: Int, percent: Int) = requireAdminForControl("adjust volume") {
        deviceController.setStreamVolumePercent(stream, percent)
    }

    fun setRingerMode(mode: RingerModeState) = requireAdminForControl("change sound mode") {
        val (ok, msg) = deviceController.setRingerMode(mode)
        _lastReply.value = msg
        emitMessage(msg)
        viewModelScope.launch {
            repository.addLog(
                CommandLogEntity(
                    inputText = "Sound mode: ${mode.label}",
                    responseText = msg,
                    actionTag = "AUDIO",
                    source = "TEXT",
                    success = ok,
                )
            )
        }
    }

    fun openSettings(action: String) = requireAdminForControl("open system settings") {
        deviceController.openSettings(action)
    }

    fun launchBuiltIn(target: String) {
        if (target == "messages") {
            requestSensitiveAction(
                SensitiveActionType.SEND_MESSAGE,
                "Open Messages app",
            ) {
                val (_, msg) = deviceController.launchBuiltInAction(target)
                emitMessage(msg)
            }
            return
        }
        requireAdminForControl("open $target") {
            val (_, msg) = deviceController.launchBuiltInAction(target)
            emitMessage(msg)
        }
    }

    fun launchApp(app: LaunchableApp) = requireAdminForControl("open ${app.label}") {
        val ok = deviceController.launchAppByPackage(app.packageName)
        emitMessage(if (ok) "Opening ${app.label}" else "Could not launch ${app.label}")
    }

    fun toggleBridgeServer(enabled: Boolean) {
        if (enabled) {
            if (prefs.value.emergencyStopEngaged || prefs.value.agentPermissionsRevoked) {
                emitMessage("Restore agent permissions first in Security tab.")
                return
            }
            requestSensitiveAction(
                SensitiveActionType.CHANGE_SECURITY,
                "Start local PC Wi-Fi Bridge server",
            ) {
                bridgeServer.start()
                recordSecurityEvent("INFO", "BRIDGE_START", "OWNER", "Local PC bridge started on port ${bridgeState.value.port}")
                emitMessage("Local PC Bridge started on ${bridgeState.value.accessUrl}")
            }
        } else {
            bridgeServer.stop()
            recordSecurityEvent("INFO", "BRIDGE_STOP", "OWNER", "Local PC bridge stopped")
            emitMessage("Local PC Bridge stopped")
        }
    }

    fun regenerateBridgePin() {
        bridgeServer.regeneratePin()
        recordSecurityEvent("INFO", "PIN_ROTATED", "OWNER", "PC bridge pairing PIN rotated")
        emitMessage("Generated new local 6-digit pairing PIN")
    }

    fun addTrustedDevice(label: String, ipAddress: String) {
        requestSensitiveAction(
            SensitiveActionType.CHANGE_SECURITY,
            "Add trusted local PC \"$label\" ($ipAddress)",
        ) {
            viewModelScope.launch {
                repository.addTrustedDevice(label, ipAddress)
                emitMessage("Saved trusted local device: $label")
            }
        }
    }

    fun deleteTrustedDevice(device: TrustedDeviceEntity) {
        viewModelScope.launch { repository.deleteTrustedDevice(device) }
    }

    fun addNote(title: String, content: String, isReminder: Boolean) =
        requireAdminForControl("save note") {
            if (content.isBlank()) {
                emitMessage("Note text cannot be empty.")
                return@requireAdminForControl
            }
            viewModelScope.launch {
                repository.addNote(title, content, isReminder = isReminder)
                emitMessage("Saved locally to Vault")
            }
        }

    fun toggleNoteDone(note: VaultNoteEntity) = requireAdminForControl("update reminder") {
        viewModelScope.launch { repository.updateNote(note.copy(isDone = !note.isDone)) }
    }

    fun toggleNotePinned(note: VaultNoteEntity) = requireAdminForControl("pin note") {
        viewModelScope.launch { repository.updateNote(note.copy(isPinned = !note.isPinned)) }
    }

    fun deleteNote(note: VaultNoteEntity) {
        requestSensitiveAction(
            SensitiveActionType.DELETE_DATA,
            "Delete private note \"${note.title}\"",
        ) {
            viewModelScope.launch {
                repository.deleteNote(note)
                emitMessage("Deleted local note")
            }
        }
    }

    fun deleteLog(id: Long) {
        requestSensitiveAction(
            SensitiveActionType.DELETE_DATA,
            "Delete command history entry",
        ) {
            viewModelScope.launch { repository.deleteLog(id) }
        }
    }

    fun clearHistory() {
        requestSensitiveAction(
            SensitiveActionType.DELETE_DATA,
            "Clear all command history",
        ) {
            viewModelScope.launch {
                repository.clearLogs()
                emitMessage("Cleared local command history")
            }
        }
    }

    fun copyText(label: String, text: String) {
        deviceController.copyToClipboard(label, text)
        emitMessage("Copied $label to clipboard")
    }

    fun setSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setSpeakReplies(enabled) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setDarkTheme(enabled) }
    }

    fun setReplyLanguage(lang: String) {
        viewModelScope.launch { prefsRepository.setReplyLanguage(lang) }
    }

    fun formatNotesForExport(list: List<VaultNoteEntity>): String = buildString {
        appendLine("Koda AI Local Notes Export")
        appendLine("==========================")
        list.forEach { note ->
            val tag = when {
                note.isReminder && note.isDone -> "[DONE]"
                note.isReminder -> "[REMINDER]"
                else -> "[NOTE]"
            }
            appendLine("$tag ${note.title}")
            appendLine(note.content)
            appendLine()
        }
    }

    fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        bridgeServer.stop()
        neuralSpeechEngine.release()
        voiceManager.release()
        deviceController.release()
    }
}
