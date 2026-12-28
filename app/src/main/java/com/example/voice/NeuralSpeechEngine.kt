package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.sqrt

private const val TAG = "NeuralSpeechEngine"
const val KODA_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val DEFAULT_PCM_SAMPLE_RATE = 24000
private const val STREAM_TIMEOUT_MS = 35_000L

sealed interface SpeechPlaybackState {
    data object Idle : SpeechPlaybackState
    data class Loading(val voiceId: String) : SpeechPlaybackState
    data class Streaming(
        val voiceId: String,
        val ttfaMs: Long,
        val bytesPlayed: Int,
        val amplitude: Float,
    ) : SpeechPlaybackState
    data class Completed(
        val voiceId: String,
        val ttfaMs: Long,
        val totalBytes: Int,
    ) : SpeechPlaybackState
    data class Error(
        val voiceId: String,
        val message: String,
    ) : SpeechPlaybackState
}

data class VoiceBenchmark(
    val voiceId: String,
    val lastTtfaMs: Long,
    val lastBytes: Int,
    val testedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Low-latency streaming neural Hindi/Hinglish speech engine powered by Firebase AI Logic.
 * Uses Gemini native TTS audio output piped into Android AudioTrack with instant barge-in.
 * Never falls back silently to robotic Android TextToSpeech as the final premium voice.
 */
class NeuralSpeechEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    private val _playbackState = MutableStateFlow<SpeechPlaybackState>(SpeechPlaybackState.Idle)
    val playbackState: StateFlow<SpeechPlaybackState> = _playbackState.asStateFlow()

    private val _benchmarks = MutableStateFlow<Map<String, VoiceBenchmark>>(emptyMap())
    val benchmarks: StateFlow<Map<String, VoiceBenchmark>> = _benchmarks.asStateFlow()

    @OptIn(PublicPreviewAPI::class)
    private fun getModel(voiceId: String): GenerativeModel {
        return modelCache.getOrPut(voiceId) {
            Firebase.ai.generativeModel(
                modelName = KODA_TTS_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voiceId))
                },
            )
        }
    }

    /**
     * Immediately interrupts active streaming speech and releases audio hardware.
     */
    fun interrupt() {
        activeJob?.cancel()
        activeJob = null
        releaseTrackSafe()
        if (_playbackState.value is SpeechPlaybackState.Loading ||
            _playbackState.value is SpeechPlaybackState.Streaming
        ) {
            _playbackState.value = SpeechPlaybackState.Idle
        }
    }

    fun speak(
        text: String,
        voiceId: String,
        emotion: KodaEmotionStyle,
        pace: KodaSpeechPace,
        onStarted: () -> Unit = {},
        onFinished: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        // Always allow instant barge-in over any previous utterance
        interrupt()

        val directorPrompt = KodaVoiceCatalog.buildTtsDirectorPrompt(cleaned, emotion, pace)
        _playbackState.value = SpeechPlaybackState.Loading(voiceId)
        val startedAt = System.currentTimeMillis()

        activeJob = scope.launch {
            var ttfaMs = -1L
            var totalBytes = 0
            var sampleRate = DEFAULT_PCM_SAMPLE_RATE
            var track: AudioTrack? = null
            var headerChecked = false

            try {
                val model = getModel(voiceId)
                withTimeout(STREAM_TIMEOUT_MS) {
                    model.generateContentStream(directorPrompt).collect { chunk ->
                        val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                        for (part in parts) {
                            if (part is InlineDataPart && part.mimeType.startsWith("audio/")) {
                                val raw = part.inlineData
                                if (raw.isEmpty()) continue

                                val pcmBytes = if (!headerChecked) {
                                    headerChecked = true
                                    parseMimeSampleRate(part.mimeType)?.let { sampleRate = it }
                                    stripWavHeaderIfPresent(raw) { wavRate -> sampleRate = wavRate }
                                } else {
                                    raw
                                }
                                if (pcmBytes.isEmpty()) continue

                                if (track == null) {
                                    track = createStreamingAudioTrack(sampleRate)
                                    activeAudioTrack = track
                                    track?.play()
                                }

                                if (ttfaMs < 0L) {
                                    ttfaMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                                    onStarted()
                                }

                                writePcmChunk(track, pcmBytes)
                                totalBytes += pcmBytes.size
                                _playbackState.value = SpeechPlaybackState.Streaming(
                                    voiceId = voiceId,
                                    ttfaMs = ttfaMs,
                                    bytesPlayed = totalBytes,
                                    amplitude = estimateAmplitude(pcmBytes),
                                )
                            }
                        }
                    }
                }

                if (totalBytes == 0) {
                    val msg = "Neural voice model returned no audio data for $voiceId."
                    _playbackState.value = SpeechPlaybackState.Error(voiceId, msg)
                    onError(msg)
                } else {
                    val finalTtfa = if (ttfaMs > 0L) ttfaMs else (System.currentTimeMillis() - startedAt)
                    _benchmarks.value = _benchmarks.value + (
                        voiceId to VoiceBenchmark(
                            voiceId = voiceId,
                            lastTtfaMs = finalTtfa,
                            lastBytes = totalBytes,
                        )
                    )
                    _playbackState.value = SpeechPlaybackState.Completed(voiceId, finalTtfa, totalBytes)
                    onFinished()
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Neural TTS timed out", e)
                val msg = "Neural voice stream timed out. Check internet connection and try again."
                _playbackState.value = SpeechPlaybackState.Error(voiceId, msg)
                onError(msg)
            } catch (e: CancellationException) {
                // Normal barge-in interruption
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Neural TTS failed for $voiceId", e)
                val msg = e.localizedMessage ?: "Neural voice synthesis failed."
                _playbackState.value = SpeechPlaybackState.Error(voiceId, msg)
                onError(msg)
            } finally {
                releaseTrackSafe()
                activeJob = null
            }
        }
    }

    private fun createStreamingAudioTrack(sampleRate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun writePcmChunk(track: AudioTrack?, pcmBytes: ByteArray) {
        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) return
        var offset = 0
        while (offset < pcmBytes.size) {
            val written = track.write(pcmBytes, offset, pcmBytes.size - offset)
            if (written <= 0) break
            offset += written
        }
    }

    private fun releaseTrackSafe() {
        val track = activeAudioTrack
        activeAudioTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                }
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun parseMimeSampleRate(mimeType: String): Int? {
        val match = Regex("""rate=(\d+)""").find(mimeType.lowercase())
        return match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 8000..48000 }
    }

    private fun stripWavHeaderIfPresent(data: ByteArray, onSampleRate: (Int) -> Unit): ByteArray {
        if (data.size >= 44 &&
            data[0] == 'R'.code.toByte() &&
            data[1] == 'I'.code.toByte() &&
            data[2] == 'F'.code.toByte() &&
            data[3] == 'F'.code.toByte()
        ) {
            val rate = ByteBuffer.wrap(data, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (rate in 8000..48000) onSampleRate(rate)
            return data.copyOfRange(44, data.size)
        }
        return data
    }

    private fun estimateAmplitude(pcmBytes: ByteArray): Float {
        if (pcmBytes.size < 2) return 0f
        val samples = minOf(pcmBytes.size / 2, 512)
        var sumSq = 0.0
        for (i in 0 until samples) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort() / 32768.0
            sumSq += sample * sample
        }
        return (sqrt(sumSq / samples) * 3.5).toFloat().coerceIn(0f, 1f)
    }

    fun release() {
        interrupt()
    }
}
