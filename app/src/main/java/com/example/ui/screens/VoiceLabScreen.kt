package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.VaultCard
import com.example.ui.theme.LocalVaultColors
import com.example.voice.KODA_TTS_MODEL
import com.example.voice.KodaEmotionStyle
import com.example.voice.KodaSpeechPace
import com.example.voice.KodaVoiceCatalog
import com.example.voice.KodaVoicePersona
import com.example.voice.SpeechPlaybackState
import com.example.voice.VoiceBenchmark
import kotlin.math.abs
import kotlin.math.sin

private val EVAL_TAGS = listOf("Favorite", "Natural", "Clear", "Skip")

@Composable
fun VoiceLabScreen(
    selectedVoiceId: String,
    selectedEmotionId: String,
    selectedPaceId: String,
    playbackState: SpeechPlaybackState,
    benchmarks: Map<String, VoiceBenchmark>,
    onBack: () -> Unit,
    onPreviewVoice: (voiceId: String, text: String) -> Unit,
    onInterrupt: () -> Unit,
    onSelectVoice: (voiceId: String) -> Unit,
    onSelectEmotion: (emotionId: String) -> Unit,
    onSelectPace: (paceId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val extended = LocalVaultColors.current
    var selectedScriptId by remember { mutableStateOf(KodaVoiceCatalog.auditionScripts.first().id) }
    var customText by remember { mutableStateOf(KodaVoiceCatalog.auditionScripts.first().text) }
    val sessionRatings = remember { mutableStateMapOf<String, String>() }

    val isBusy = playbackState is SpeechPlaybackState.Loading || playbackState is SpeechPlaybackState.Streaming
    val activeVoiceId = when (playbackState) {
        is SpeechPlaybackState.Loading -> playbackState.voiceId
        is SpeechPlaybackState.Streaming -> playbackState.voiceId
        else -> null
    }
    val activePersona = remember(selectedVoiceId) { KodaVoiceCatalog.personaById(selectedVoiceId) }
    val activeEmotion = remember(selectedEmotionId) { KodaEmotionStyle.fromId(selectedEmotionId) }
    val activePace = remember(selectedPaceId) { KodaSpeechPace.fromId(selectedPaceId) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header with Back Arrow
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("voice_lab_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice Lab",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Compare neural Hindi & Hinglish voices",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusChip(
                        text = activePersona.displayName.uppercase(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Honest Physical-Device Evaluation Notice
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.40f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Listen on a physical Android device to judge Hindi accent, Hinglish code-switching, and natural warmth before selecting Koda's final voice. Automated builds cannot verify voice naturalness.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Live Neural Streaming Playback Console
            item {
                PlaybackConsoleCard(
                    playbackState = playbackState,
                    activePersona = activePersona,
                    activeEmotion = activeEmotion,
                    activePace = activePace,
                    isBusy = isBusy,
                    onInterrupt = onInterrupt,
                    onTestActiveVoice = {
                        onPreviewVoice(selectedVoiceId, customText)
                    },
                )
            }

            // Audition Scripts & Custom Hindi/Hinglish Text
            item {
                SectionHeader(
                    title = "Audition Script",
                    subtitle = "Switch Hindi, Hinglish, emotion, or enter your own line",
                )
            }
            item {
                VaultCard {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(KodaVoiceCatalog.auditionScripts, key = { it.id }) { script ->
                            val selected = selectedScriptId == script.id
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedScriptId = script.id
                                    customText = script.text
                                },
                                label = { Text("${script.tag} • ${script.title}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("script_chip_${script.id}"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        label = { Text("Hindi / Hinglish line to speak") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = extended.borderSubtle,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_lab_custom_input"),
                    )
                }
            }

            // Emotion Style & Speaking Pace
            item {
                VaultCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Emotion & Conversational Style",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(KodaEmotionStyle.entries, key = { it.id }) { style ->
                            FilterChip(
                                selected = selectedEmotionId == style.id,
                                onClick = { onSelectEmotion(style.id) },
                                label = { Text(style.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                ),
                                modifier = Modifier.testTag("emotion_chip_${style.id.lowercase()}"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Speaking Pace",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KodaSpeechPace.entries.forEach { pace ->
                            FilterChip(
                                selected = selectedPaceId == pace.id,
                                onClick = { onSelectPace(pace.id) },
                                label = { Text(pace.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("pace_chip_${pace.id.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Voice Persona Comparison List
            item {
                SectionHeader(
                    title = "Compare Neural Voices",
                    subtitle = "Tap Play Sample on each voice to evaluate side-by-side",
                )
            }

            items(KodaVoiceCatalog.personas, key = { it.id }) { persona ->
                val isSelected = persona.id.equals(selectedVoiceId, ignoreCase = true)
                val isThisPlaying = activeVoiceId?.equals(persona.id, ignoreCase = true) == true
                val isThisLoading = playbackState is SpeechPlaybackState.Loading &&
                    playbackState.voiceId.equals(persona.id, ignoreCase = true)
                VoicePersonaCard(
                    persona = persona,
                    isSelected = isSelected,
                    isPlaying = isThisPlaying,
                    isLoading = isThisLoading,
                    benchmark = benchmarks[persona.id],
                    rating = sessionRatings[persona.id],
                    onRate = { tag ->
                        if (sessionRatings[persona.id] == tag) sessionRatings.remove(persona.id)
                        else sessionRatings[persona.id] = tag
                    },
                    onPlayToggle = {
                        if (isThisPlaying) {
                            onInterrupt()
                        } else {
                            onPreviewVoice(persona.id, customText)
                        }
                    },
                    onSetDefault = { onSelectVoice(persona.id) },
                )
            }

            // Explicit Technical Honesty Footer
            item {
                VaultCard(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    borderColor = extended.borderSubtle,
                ) {
                    Text(
                        text = "Engine: Firebase AI Logic ($KODA_TTS_MODEL) • Streaming PCM AudioTrack",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Basic Android Text-to-Speech is intentionally disabled as Koda's final premium voice. If the network is offline or streaming fails, Koda displays the real error instead of switching silently to a robotic voice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackConsoleCard(
    playbackState: SpeechPlaybackState,
    activePersona: KodaVoicePersona,
    activeEmotion: KodaEmotionStyle,
    activePace: KodaSpeechPace,
    isBusy: Boolean,
    onInterrupt: () -> Unit,
    onTestActiveVoice: () -> Unit,
) {
    val accent = when (playbackState) {
        is SpeechPlaybackState.Error -> MaterialTheme.colorScheme.error
        is SpeechPlaybackState.Streaming -> MaterialTheme.colorScheme.primary
        is SpeechPlaybackState.Loading -> MaterialTheme.colorScheme.tertiary
        is SpeechPlaybackState.Completed -> MaterialTheme.colorScheme.secondary
        SpeechPlaybackState.Idle -> MaterialTheme.colorScheme.primary
    }

    val liveAmplitude = when (playbackState) {
        is SpeechPlaybackState.Streaming -> playbackState.amplitude
        else -> 0f
    }

    VaultCard(
        containerColor = accent.copy(alpha = 0.08f),
        borderColor = accent.copy(alpha = 0.42f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (playbackState) {
                        SpeechPlaybackState.Idle -> "Ready • ${activePersona.displayName}"
                        is SpeechPlaybackState.Loading -> "Connecting ${playbackState.voiceId}…"
                        is SpeechPlaybackState.Streaming -> "Streaming ${playbackState.voiceId}"
                        is SpeechPlaybackState.Completed -> "Finished ${playbackState.voiceId}"
                        is SpeechPlaybackState.Error -> "Playback Error (${playbackState.voiceId})"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${activeEmotion.label} style • ${activePace.label} pace",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (playbackState) {
                is SpeechPlaybackState.Streaming -> StatusChip(
                    text = "TTFA ${playbackState.ttfaMs}ms",
                    color = MaterialTheme.colorScheme.primary,
                )
                is SpeechPlaybackState.Completed -> StatusChip(
                    text = "${playbackState.ttfaMs}ms • ${playbackState.totalBytes / 1024}KB",
                    color = MaterialTheme.colorScheme.secondary,
                )
                else -> {}
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        NeuralWaveformBar(
            isAnimating = playbackState is SpeechPlaybackState.Streaming || playbackState is SpeechPlaybackState.Loading,
            amplitude = if (playbackState is SpeechPlaybackState.Loading) 0.25f else liveAmplitude,
            color = accent,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp),
        )

        AnimatedVisibility(visible = playbackState is SpeechPlaybackState.Error) {
            if (playbackState is SpeechPlaybackState.Error) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = playbackState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onTestActiveVoice,
                modifier = Modifier
                    .weight(1f)
                    .testTag("voice_lab_play_active_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Play ${activePersona.displayName}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onInterrupt,
                enabled = isBusy,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = BorderStroke(
                    1.dp,
                    if (isBusy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.testTag("voice_lab_stop_button"),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.cd_interrupt_speech), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Interrupt")
            }
        }
    }
}

@Composable
private fun NeuralWaveformBar(
    isAnimating: Boolean,
    amplitude: Float,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "neural_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )

    Canvas(modifier = modifier) {
        val barCount = 28
        val gap = 6f
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = sin(normalizedPos * Math.PI).toFloat().coerceAtLeast(0.18f)
            val wave = if (isAnimating) {
                val dynamic = abs(sin(phase + i * 0.48f))
                (0.16f + dynamic * (0.35f + amplitude * 0.55f)) * envelope
            } else {
                0.14f * envelope
            }
            val barHeight = (size.height * wave).coerceIn(4f, size.height)
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = color.copy(alpha = if (isAnimating) 0.85f else 0.30f),
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun VoicePersonaCard(
    persona: KodaVoicePersona,
    isSelected: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    benchmark: VoiceBenchmark?,
    rating: String?,
    onRate: (String) -> Unit,
    onPlayToggle: () -> Unit,
    onSetDefault: () -> Unit,
) {
    val extended = LocalVaultColors.current
    val border = when {
        isPlaying -> MaterialTheme.colorScheme.secondary
        isSelected -> MaterialTheme.colorScheme.primary
        else -> extended.borderSubtle
    }

    VaultCard(
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        borderColor = border,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = persona.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isSelected) {
                        StatusChip(text = "KODA VOICE", color = MaterialTheme.colorScheme.primary)
                    }
                    benchmark?.let {
                        StatusChip(text = "${it.lastTtfaMs}ms", color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Text(
                    text = "${persona.genderTone} • ${persona.bestFor}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected as Koda voice",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = persona.personality,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Side-by-side comparison actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPlaying) {
                Button(
                    onClick = onPlayToggle,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("voice_play_${persona.id}"),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isLoading) "Cancel" else "Stop")
                }
            } else {
                OutlinedButton(
                    onClick = onPlayToggle,
                    modifier = Modifier.testTag("voice_play_${persona.id}"),
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Sample")
                }
            }

            if (!isSelected) {
                TextButton(
                    onClick = onSetDefault,
                    modifier = Modifier.testTag("voice_select_${persona.id}"),
                ) {
                    Text("Set as Koda")
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Optional in-session evaluation note chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(EVAL_TAGS) { tag ->
                FilterChip(
                    selected = rating == tag,
                    onClick = { onRate(tag) },
                    label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("voice_rate_${persona.id}_${tag.lowercase()}"),
                )
            }
        }
    }
}
