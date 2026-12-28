package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CommandLogEntity
import com.example.engine.OrbState
import com.example.security.AdminSessionMode
import com.example.security.AdminSessionSnapshot
import com.example.ui.components.LocalOnlyPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.VaultCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalVaultColors

private data class QuickPrompt(
    val label: String,
    val command: String,
    val icon: ImageVector,
)

@Composable
fun AssistScreen(
    orbState: OrbState,
    audioLevel: Float,
    partialTranscript: String,
    lastInput: String,
    lastReply: String,
    speakReplies: Boolean,
    selectedVoiceId: String,
    session: AdminSessionSnapshot,
    secondsLeft: Long,
    voiceEnrolled: Boolean,
    isVoiceBusy: Boolean,
    logs: List<CommandLogEntity>,
    onOrbTap: () -> Unit,
    onInterruptSpeech: () -> Unit,
    onOpenVoiceLab: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onToggleSpeakReplies: () -> Unit,
    onOpenPrivacyAudit: () -> Unit,
    onAuthenticateBiometric: () -> Unit,
    onVerifyVoice: () -> Unit,
    onLockAdmin: () -> Unit,
    onDeleteLog: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var commandText by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val extended = LocalVaultColors.current

    val quickPrompts = remember {
        listOf(
            QuickPrompt("Torch", "torch toggle", Icons.Filled.FlashlightOn),
            QuickPrompt("Battery", "battery", Icons.Filled.BatteryChargingFull),
            QuickPrompt("Volume 70%", "volume 70", Icons.AutoMirrored.Filled.VolumeUp),
            QuickPrompt("Vibrate", "vibrate", Icons.AutoMirrored.Filled.VolumeOff),
            QuickPrompt("Wi-Fi", "wifi", Icons.Filled.Wifi),
            QuickPrompt("Alarm 7 AM", "alarm 7:00 am", Icons.Filled.Alarm),
            QuickPrompt("Camera", "open camera", Icons.Filled.CameraAlt),
            QuickPrompt("Storage", "storage", Icons.Filled.Storage),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.background,
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Koda AI",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (session.isAdminActive) {
                                "Admin Mode • ${formatCountdown(secondsLeft)} left"
                            } else {
                                "Locked • Say \"${session.wakePhrase}\""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (session.isAdminActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = onOpenVoiceLab,
                            modifier = Modifier.testTag("assist_voice_lab_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = stringResource(R.string.cd_voice_lab),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        IconButton(
                            onClick = onToggleSpeakReplies,
                            modifier = Modifier.testTag("toggle_tts_button"),
                        ) {
                            Icon(
                                imageVector = if (speakReplies) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = stringResource(R.string.cd_speak_reply),
                                tint = if (speakReplies) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        LocalOnlyPill(onClick = onOpenPrivacyAudit)
                    }
                }
            }

            // Admin Auth Strip
            item {
                val accent = when (session.mode) {
                    AdminSessionMode.ADMIN_ACTIVE -> MaterialTheme.colorScheme.primary
                    AdminSessionMode.EMERGENCY_STOPPED, AdminSessionMode.COOLDOWN_LOCKED -> MaterialTheme.colorScheme.error
                    AdminSessionMode.WAKE_DETECTED, AdminSessionMode.AUTHENTICATING -> MaterialTheme.colorScheme.tertiary
                    AdminSessionMode.LOCKED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (session.isAdminActive) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (session.mode) {
                                    AdminSessionMode.ADMIN_ACTIVE -> "ADMIN ACTIVE"
                                    AdminSessionMode.WAKE_DETECTED -> "PENDING VERIFICATION"
                                    AdminSessionMode.AUTHENTICATING -> "VERIFYING..."
                                    AdminSessionMode.COOLDOWN_LOCKED -> "COOLDOWN LOCK (${secondsLeft}s)"
                                    AdminSessionMode.EMERGENCY_STOPPED -> "EMERGENCY STOP"
                                    AdminSessionMode.LOCKED -> "AUTH REQUIRED"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                            if (session.livenessChallenge.isNotBlank()) {
                                Text(
                                    text = "Say challenge: “${session.livenessChallenge}”",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        if (session.isAdminActive) {
                            TextButton(
                                onClick = onLockAdmin,
                                modifier = Modifier.testTag("assist_lock_admin_button"),
                            ) {
                                Text("Lock", color = accent)
                            }
                        } else {
                            if (voiceEnrolled && session.mode == AdminSessionMode.WAKE_DETECTED) {
                                TextButton(
                                    onClick = onVerifyVoice,
                                    enabled = !isVoiceBusy,
                                    modifier = Modifier.testTag("assist_verify_voice_button"),
                                ) {
                                    Text(if (isVoiceBusy) "..." else "Voice", color = accent)
                                }
                            }
                            TextButton(
                                onClick = onAuthenticateBiometric,
                                modifier = Modifier.testTag("assist_biometric_button"),
                            ) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Verify", color = accent)
                            }
                        }
                    }
                }
            }

            // Centerpiece Assistant Orb
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    InteractiveAssistantOrb(
                        orbState = orbState,
                        audioLevel = audioLevel,
                        onClick = onOrbTap,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val stateLabel = when (orbState) {
                        OrbState.IDLE -> "Tap orb • Neural Voice: $selectedVoiceId"
                        OrbState.LISTENING -> "Listening locally..."
                        OrbState.PROCESSING -> "Running on device..."
                        OrbState.SPEAKING -> "Speaking ($selectedVoiceId) • Tap to interrupt"
                    }
                    val stateColor = when (orbState) {
                        OrbState.LISTENING -> MaterialTheme.colorScheme.secondary
                        OrbState.PROCESSING -> MaterialTheme.colorScheme.tertiary
                        OrbState.SPEAKING -> MaterialTheme.colorScheme.primary
                        OrbState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = when (orbState) {
                                OrbState.LISTENING -> Icons.Filled.GraphicEq
                                OrbState.SPEAKING -> Icons.AutoMirrored.Filled.VolumeUp
                                else -> Icons.Filled.Mic
                            },
                            contentDescription = null,
                            tint = stateColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = stateColor,
                        )
                    }
                    AnimatedVisibility(visible = orbState == OrbState.SPEAKING) {
                        TextButton(
                            onClick = onInterruptSpeech,
                            modifier = Modifier.testTag("assist_interrupt_speech_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.cd_interrupt_speech),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Interrupt Speech", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Live Reply / Transcript Card
            item {
                VaultCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = when (orbState) {
                        OrbState.LISTENING -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                        OrbState.SPEAKING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else -> extended.borderSubtle
                    },
                ) {
                    AnimatedVisibility(visible = partialTranscript.isNotBlank() || lastInput.isNotBlank()) {
                        Column {
                            Text(
                                text = if (partialTranscript.isNotBlank()) "“$partialTranscript”" else "“$lastInput”",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    Text(
                        text = lastReply,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Command Input Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input"),
                        placeholder = {
                            Text(
                                text = "Try \"torch on\", \"note likho ...\"",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = extended.borderSubtle,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank()) {
                                    onSubmitCommand(commandText)
                                    commandText = ""
                                    keyboard?.hide()
                                }
                            }
                        ),
                    )
                    FilledIconButton(
                        onClick = {
                            if (commandText.isNotBlank()) {
                                onSubmitCommand(commandText)
                                commandText = ""
                                keyboard?.hide()
                            } else {
                                onOrbTap()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("send_command_button"),
                    ) {
                        Icon(
                            imageVector = if (commandText.isNotBlank()) {
                                Icons.AutoMirrored.Filled.Send
                            } else if (orbState == OrbState.LISTENING) {
                                Icons.Filled.MicOff
                            } else {
                                Icons.Filled.Mic
                            },
                            contentDescription = stringResource(R.string.cd_send_command),
                        )
                    }
                }
            }

            // Quick Command Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(quickPrompts) { prompt ->
                        Surface(
                            onClick = { onSubmitCommand(prompt.command) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, extended.borderSubtle),
                            modifier = Modifier.testTag("quick_chip_${prompt.label.lowercase().replace(" ", "_")}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = prompt.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = prompt.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // History Header
            item {
                SectionHeader(
                    title = "Local Activity",
                    subtitle = "Stored solely in on-device SQLite",
                    trailing = if (logs.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_history_button"),
                            ) {
                                Text("Clear", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else null,
                )
            }

            if (logs.isEmpty()) {
                item {
                    VaultCard(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "No commands yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Tap the orb, pick a quick chip, or type a command in English or Hinglish.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(logs.take(25), key = { it.id }) { log ->
                    CommandHistoryItem(
                        log = log,
                        onRerun = { onSubmitCommand(log.inputText) },
                        onDelete = { onDeleteLog(log.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveAssistantOrb(
    orbState: OrbState,
    audioLevel: Float,
    onClick: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbState.LISTENING -> 1200
                    OrbState.PROCESSING -> 900
                    OrbState.SPEAKING -> 1000
                    OrbState.IDLE -> 3200
                },
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    val ringColor = when (orbState) {
        OrbState.LISTENING -> MaterialTheme.colorScheme.secondary
        OrbState.PROCESSING -> MaterialTheme.colorScheme.tertiary
        OrbState.SPEAKING -> MaterialTheme.colorScheme.primary
        OrbState.IDLE -> MaterialTheme.colorScheme.primary
    }

    val orbDesc = stringResource(R.string.cd_assistant_orb)
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_assistant_orb)
    } else null

    Box(
        modifier = Modifier
            .size(196.dp)
            .clip(CircleShape)
            .semantics { contentDescription = orbDesc }
            .clickable(onClick = onClick)
            .testTag("assistant_orb_button"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension * 0.34f
            val boost = audioLevel * 18f
            val ring1Radius = baseRadius + pulse * (size.minDimension * 0.14f) + boost
            val ring2Radius = baseRadius + ((pulse + 0.5f) % 1f) * (size.minDimension * 0.14f)

            drawCircle(
                color = ringColor.copy(alpha = (1f - pulse) * if (orbState == OrbState.IDLE) 0.24f else 0.62f),
                radius = ring1Radius,
                style = Stroke(width = if (orbState == OrbState.IDLE) 2.5f else 4.5f),
            )
            drawCircle(
                color = ringColor.copy(alpha = (1f - ((pulse + 0.5f) % 1f)) * if (orbState == OrbState.IDLE) 0.15f else 0.45f),
                radius = ring2Radius,
                style = Stroke(width = 2.5f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = 0.28f), Color.Transparent),
                ),
                radius = size.minDimension * 0.48f,
            )
        }

        AsyncImage(
            model = R.drawable.img_assistant_orb,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(134.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun CommandHistoryItem(
    log: CommandLogEntity,
    onRerun: () -> Unit,
    onDelete: () -> Unit,
) {
    val extended = LocalVaultColors.current
    Surface(
        onClick = onRerun,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip(
                        text = log.actionTag,
                        color = if (log.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "${log.source} • ${formatRelativeTime(log.timestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.mutedText,
                    )
                }
                Text(
                    text = log.inputText,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = log.responseText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_log_${log.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = extended.mutedText,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
