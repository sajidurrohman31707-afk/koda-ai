package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SecurityEventEntity
import com.example.data.local.UserPrefs
import com.example.security.AdminSessionMode
import com.example.security.AdminSessionSnapshot
import com.example.security.DeviceSecurityState
import com.example.security.KeystoreProtectionStatus
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.VaultCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalVaultColors

@Composable
fun SecurityScreen(
    session: AdminSessionSnapshot,
    secondsLeft: Long,
    prefs: UserPrefs,
    keystoreStatus: KeystoreProtectionStatus,
    deviceSecurity: DeviceSecurityState,
    isVoiceBusy: Boolean,
    enrollmentProgress: Int,
    auditChainValid: Boolean,
    securityEvents: List<SecurityEventEntity>,
    onAuthenticateBiometric: () -> Unit,
    onTriggerWakePhrase: () -> Unit,
    onVerifyVoice: () -> Unit,
    onEnrollVoiceSample: () -> Unit,
    onClearVoiceProfile: () -> Unit,
    onUpdateWakePhrase: (String) -> Unit,
    onUpdateTimeoutMinutes: (Int) -> Unit,
    onEmergencyStop: () -> Unit,
    onLockAdminSession: () -> Unit,
    onSetMicDisabled: (Boolean) -> Unit,
    onRevokeAgentPermissions: () -> Unit,
    onRestoreAgentPermissions: () -> Unit,
    onSignOutAllSessions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var wakeInput by remember(prefs.wakePhrase) { mutableStateOf(prefs.wakePhrase) }
    val extended = LocalVaultColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Admin Identity & Security",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Owner authentication, anti-replay voice checks, and kill switches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Live Admin Session Status Card
            item {
                val accent = when (session.mode) {
                    AdminSessionMode.ADMIN_ACTIVE -> MaterialTheme.colorScheme.primary
                    AdminSessionMode.EMERGENCY_STOPPED -> MaterialTheme.colorScheme.error
                    AdminSessionMode.COOLDOWN_LOCKED -> MaterialTheme.colorScheme.error
                    AdminSessionMode.WAKE_DETECTED, AdminSessionMode.AUTHENTICATING -> MaterialTheme.colorScheme.tertiary
                    AdminSessionMode.LOCKED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                VaultCard(
                    containerColor = accent.copy(alpha = 0.08f),
                    borderColor = accent.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = when (session.mode) {
                                    AdminSessionMode.ADMIN_ACTIVE -> Icons.Filled.VerifiedUser
                                    AdminSessionMode.EMERGENCY_STOPPED -> Icons.Filled.Emergency
                                    else -> Icons.Filled.Lock
                                },
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(28.dp),
                            )
                            Column {
                                Text(
                                    text = when (session.mode) {
                                        AdminSessionMode.ADMIN_ACTIVE -> "Admin Mode Active"
                                        AdminSessionMode.WAKE_DETECTED -> "Wake Detected — Verify Identity"
                                        AdminSessionMode.AUTHENTICATING -> "Verifying Owner..."
                                        AdminSessionMode.COOLDOWN_LOCKED -> "Security Cooldown Lock"
                                        AdminSessionMode.EMERGENCY_STOPPED -> "Emergency Stop Active"
                                        AdminSessionMode.LOCKED -> "Admin Mode Locked"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = when {
                                        session.isAdminActive -> "Expires in ${formatCountdown(secondsLeft)} • ${session.authMethodUsed}"
                                        session.mode == AdminSessionMode.COOLDOWN_LOCKED -> "Wait ${secondsLeft}s or verify via Android Biometrics"
                                        else -> session.lastDenialReason ?: "Privileged controls blocked until verified"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        StatusChip(
                            text = if (session.isAdminActive) "ACTIVE" else session.mode.name,
                            color = accent,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onAuthenticateBiometric,
                            modifier = Modifier.weight(1f).testTag("security_biometric_button"),
                        ) {
                            Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (session.mode == AdminSessionMode.EMERGENCY_STOPPED) "Recover" else "Biometric Auth")
                        }
                        if (session.isAdminActive) {
                            OutlinedButton(
                                onClick = onLockAdminSession,
                                modifier = Modifier.testTag("lock_admin_button"),
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Lock")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onTriggerWakePhrase,
                                modifier = Modifier.testTag("start_wake_session_button"),
                            ) {
                                Text("Wake")
                            }
                        }
                    }
                }
            }

            // Emergency Security Controls
            item {
                SectionHeader(
                    title = "Emergency Controls",
                    subtitle = "Manual owner override — always available",
                )
            }
            item {
                VaultCard(
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                ) {
                    Button(
                        onClick = onEmergencyStop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("emergency_stop_button"),
                    ) {
                        Icon(Icons.Filled.Emergency, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("EMERGENCY STOP", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (prefs.microphoneDisabled) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = null,
                                tint = if (prefs.microphoneDisabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text("Microphone Kill-Switch", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (prefs.microphoneDisabled) "Disabled — no voice capture allowed" else "Active when listening",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = prefs.microphoneDisabled,
                            onCheckedChange = { onSetMicDisabled(it) },
                            modifier = Modifier.testTag("disable_mic_switch"),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = if (prefs.agentPermissionsRevoked) onRestoreAgentPermissions else onRevokeAgentPermissions,
                            modifier = Modifier.weight(1f).testTag("revoke_permissions_button"),
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (prefs.agentPermissionsRevoked) "Restore PC" else "Revoke PC", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onSignOutAllSessions,
                            modifier = Modifier.weight(1f).testTag("sign_out_all_button"),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Sign Out All", maxLines = 1)
                        }
                    }
                }
            }

            // Voice Identity Enrollment & Verification
            item {
                SectionHeader(
                    title = "Voice Identity Profile",
                    subtitle = "Encrypted on-device template • never stores raw audio",
                )
            }
            item {
                VaultCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column {
                                Text(
                                    text = if (prefs.voiceEnrolled) "Owner Voice Enrolled" else "Not Enrolled Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = if (prefs.voiceEnrolled) {
                                        "${prefs.voiceSampleCount} samples • ${formatRelativeTime(prefs.voiceEnrolledAt)}"
                                    } else {
                                        "Record 3 live samples to enable speaker matching"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (prefs.voiceEnrolled) {
                            IconButton(
                                onClick = onClearVoiceProfile,
                                modifier = Modifier.testTag("clear_voice_profile_button"),
                            ) {
                                Icon(
                                    Icons.Filled.DeleteForever,
                                    contentDescription = "Remove voice profile",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (enrollmentProgress > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { enrollmentProgress / 3f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            strokeCap = StrokeCap.Round,
                        )
                        Text(
                            text = "Enrollment progress: $enrollmentProgress / 3 live samples captured",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (session.livenessChallenge.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Live challenge phrase: “${session.livenessChallenge}”",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onEnrollVoiceSample,
                            enabled = !isVoiceBusy,
                            modifier = Modifier.weight(1f).testTag("enroll_voice_button"),
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isVoiceBusy) "Recording..." else "Enroll (${enrollmentProgress}/3)", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onVerifyVoice,
                            enabled = !isVoiceBusy && prefs.voiceEnrolled,
                            modifier = Modifier.weight(1f).testTag("verify_voice_button"),
                        ) {
                            Text("Verify Voice", maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Anti-replay defenses check dynamic range, clipping, and duplicate acoustic signatures. For highest assurance, pair with Android Biometrics — wake phrase alone never unlocks Admin Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.mutedText,
                    )
                }
            }

            // Wake Phrase & Session Timeout
            item {
                SectionHeader(title = "Wake Phrase & Session Policy", subtitle = "Protected by step-up authentication")
            }
            item {
                VaultCard {
                    OutlinedTextField(
                        value = wakeInput,
                        onValueChange = { wakeInput = it },
                        label = { Text("Custom Admin Wake Phrase") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wake_phrase_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onUpdateWakePhrase(wakeInput) },
                        modifier = Modifier.testTag("save_wake_phrase_button"),
                    ) {
                        Text("Update Wake Phrase")
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Auto-Expire Admin Session",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(1, 5, 15, 30)
                        options.forEachIndexed { idx, mins ->
                            SegmentedButton(
                                selected = prefs.adminTimeoutMinutes == mins,
                                onClick = { onUpdateTimeoutMinutes(mins) },
                                shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                                label = { Text("${mins}m") },
                                modifier = Modifier.testTag("timeout_${mins}m"),
                            )
                        }
                    }
                }
            }

            // Hardware & Lock Screen Posture
            item {
                VaultCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Platform Security Posture", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SecurityPostureRow("Keystore Protection", keystoreStatus.description, keystoreStatus.keystoreAvailable)
                    SecurityPostureRow("Android Lock Screen", if (deviceSecurity.isLockScreenSecure) "Secured by Android OS (never bypassed)" else "No OS lock screen configured", deviceSecurity.isLockScreenSecure)
                    SecurityPostureRow("Biometric / Credential", deviceSecurity.biometricCapability, deviceSecurity.canAuthenticate)
                    SecurityPostureRow("Audit Log Hash Chain", if (auditChainValid) "Integrity verified (SHA-256 chain)" else "Tampering detected in log chain!", auditChainValid)
                }
            }

            // Security Activity Log
            item {
                SectionHeader(
                    title = "Security Activity Log",
                    subtitle = "${securityEvents.size} tamper-evident events",
                )
            }
            if (securityEvents.isEmpty()) {
                item {
                    VaultCard {
                        Text(
                            text = "No security events recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(securityEvents.take(40), key = { it.id }) { event ->
                    SecurityEventRow(event)
                }
            }
        }
    }
}

@Composable
private fun SecurityPostureRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(value, style = MaterialTheme.typography.bodySmall, color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
        }
        Icon(
            imageVector = if (ok) Icons.Filled.Shield else Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SecurityEventRow(event: SecurityEventEntity) {
    val color = when (event.severity) {
        "CRITICAL" -> MaterialTheme.colorScheme.error
        "WARN" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalVaultColors.current.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusChip(text = event.severity, color = color)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${event.eventType} • ${event.actor}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatRelativeTime(event.timestamp)} • #${event.entryHash.take(8)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalVaultColors.current.mutedText,
                )
            }
        }
    }
}

fun formatCountdown(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val m = safe / 60
    val s = safe % 60
    return "%d:%02d".format(m, s)
}
