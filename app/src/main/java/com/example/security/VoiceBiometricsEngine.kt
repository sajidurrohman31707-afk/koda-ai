package com.example.security

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

data class AcousticSampleFeatures(
    val vector: DoubleArray,
    val rmsEnergy: Double,
    val crestFactor: Double,
    val silenceRatio: Double,
    val clippingRatio: Double,
    val spectralFlatness: Double,
    val durationMs: Long,
    val replaySignature: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("vector", JSONArray().apply { vector.forEach { put(it) } })
        put("rmsEnergy", rmsEnergy)
        put("crestFactor", crestFactor)
        put("silenceRatio", silenceRatio)
        put("clippingRatio", clippingRatio)
        put("spectralFlatness", spectralFlatness)
        put("durationMs", durationMs)
        put("replaySignature", replaySignature)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AcousticSampleFeatures) return false
        return vector.contentEquals(other.vector) && replaySignature == other.replaySignature
    }

    override fun hashCode(): Int = 31 * vector.contentHashCode() + replaySignature.hashCode()
}

data class EnrolledVoiceTemplate(
    val centroid: DoubleArray,
    val sampleCount: Int,
    val enrolledAt: Long,
    val averageCrestFactor: Double,
    val threshold: Double = 0.86,
) {
    fun toJsonString(): String = JSONObject().apply {
        put("centroid", JSONArray().apply { centroid.forEach { put(it) } })
        put("sampleCount", sampleCount)
        put("enrolledAt", enrolledAt)
        put("averageCrestFactor", averageCrestFactor)
        put("threshold", threshold)
    }.toString()

    companion object {
        fun fromJsonString(raw: String): EnrolledVoiceTemplate? {
            return try {
                val obj = JSONObject(raw)
                val arr = obj.getJSONArray("centroid")
                val vec = DoubleArray(arr.length()) { idx -> arr.getDouble(idx) }
                EnrolledVoiceTemplate(
                    centroid = vec,
                    sampleCount = obj.getInt("sampleCount"),
                    enrolledAt = obj.getLong("enrolledAt"),
                    averageCrestFactor = obj.optDouble("averageCrestFactor", 3.5),
                    threshold = obj.optDouble("threshold", 0.86),
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EnrolledVoiceTemplate) return false
        return centroid.contentEquals(other.centroid) &&
            sampleCount == other.sampleCount &&
            enrolledAt == other.enrolledAt
    }

    override fun hashCode(): Int = centroid.contentHashCode()
}

enum class VoiceVerificationStatus {
    VERIFIED,
    REJECTED_NO_ENROLLMENT,
    REJECTED_EMPTY_AUDIO,
    REJECTED_POOR_LIVENESS,
    REJECTED_REPLAY_SUSPECTED,
    REJECTED_UNAUTHORIZED_SPEAKER,
}

data class VoiceVerificationResult(
    val status: VoiceVerificationStatus,
    val similarityScore: Double,
    val livenessPassed: Boolean,
    val message: String,
) {
    val isVerified: Boolean get() = status == VoiceVerificationStatus.VERIFIED
}

/**
 * Local acoustic speaker verification & heuristic anti-replay checks.
 * Honest scope: uses on-device PCM spectral/energy analysis without raw audio storage
 * or cloud transfer. Pair with official Android BiometricPrompt for sensitive actions.
 */
object VoiceBiometricsEngine {
    const val SAMPLE_RATE_HZ = 16000
    private val GOERTZEL_BANDS_HZ = doubleArrayOf(
        130.0, 210.0, 320.0, 480.0, 700.0, 1000.0, 1450.0, 2050.0, 2900.0, 3900.0
    )
    private val secureRandom = SecureRandom()
    private val challengeWords = listOf(
        "echo", "shield", "orbit", "pulse", "cedar", "amber", "vector", "quartz"
    )

    fun generateLivenessChallenge(): String {
        val word = challengeWords[secureRandom.nextInt(challengeWords.size)]
        val d1 = 1 + secureRandom.nextInt(9)
        val d2 = secureRandom.nextInt(10)
        val d3 = 1 + secureRandom.nextInt(9)
        return "$word $d1-$d2-$d3"
    }

    @SuppressLint("MissingPermission")
    suspend fun recordPcmSample(durationMs: Int = 2800): ShortArray? = withContext(Dispatchers.IO) {
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE_HZ, channelConfig, encoding)
        if (minBuf <= 0) return@withContext null

        val targetSamples = (SAMPLE_RATE_HZ * (durationMs / 1000.0)).toInt().coerceAtLeast(8000)
        val bufferSize = maxOf(minBuf * 2, 8192)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                channelConfig,
                encoding,
                bufferSize,
            )
        } catch (_: Exception) {
            return@withContext null
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext null
        }

        val collected = ShortArray(targetSamples)
        var offset = 0
        try {
            recorder.startRecording()
            val chunk = ShortArray(1024)
            while (offset < targetSamples) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, targetSamples - offset))
                if (read <= 0) break
                System.arraycopy(chunk, 0, collected, offset, read)
                offset += read
            }
        } catch (_: Exception) {
            return@withContext null
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
        if (offset < SAMPLE_RATE_HZ / 2) null else collected.copyOf(offset)
    }

    fun extractFeatures(samples: ShortArray, sampleRate: Int = SAMPLE_RATE_HZ): AcousticSampleFeatures {
        if (samples.isEmpty()) {
            return AcousticSampleFeatures(
                vector = DoubleArray(16),
                rmsEnergy = 0.0,
                crestFactor = 0.0,
                silenceRatio = 1.0,
                clippingRatio = 0.0,
                spectralFlatness = 1.0,
                durationMs = 0L,
                replaySignature = "empty",
            )
        }

        val n = samples.size
        var sumSq = 0.0
        var peak = 0.0
        var clippedCount = 0
        var zcrCount = 0
        var prevSign = samples[0] >= 0

        for (i in 0 until n) {
            val v = samples[i] / 32768.0
            val a = abs(v)
            sumSq += v * v
            if (a > peak) peak = a
            if (a >= 0.985) clippedCount++
            val sign = samples[i] >= 0
            if (sign != prevSign) zcrCount++
            prevSign = sign
        }

        val rms = sqrt(sumSq / n)
        val crest = if (rms > 1e-6) peak / rms else 0.0
        val clippingRatio = clippedCount.toDouble() / n
        val globalZcr = zcrCount.toDouble() / n

        // Frame-level dynamics (32ms frames)
        val frameSize = (sampleRate * 0.032).toInt().coerceAtLeast(128)
        val frameRmsList = mutableListOf<Double>()
        var silentFrames = 0
        var pos = 0
        while (pos + frameSize <= n) {
            var fSq = 0.0
            for (j in 0 until frameSize) {
                val fv = samples[pos + j] / 32768.0
                fSq += fv * fv
            }
            val fRms = sqrt(fSq / frameSize)
            frameRmsList.add(fRms)
            if (fRms < 0.012) silentFrames++
            pos += frameSize
        }
        val silenceRatio = if (frameRmsList.isNotEmpty()) {
            silentFrames.toDouble() / frameRmsList.size
        } else 1.0

        val meanFrameRms = if (frameRmsList.isNotEmpty()) frameRmsList.average() else 0.0
        val frameStd = if (frameRmsList.size > 1) {
            sqrt(frameRmsList.sumOf { (it - meanFrameRms) * (it - meanFrameRms) } / frameRmsList.size)
        } else 0.0

        // Goertzel band energy ratios
        val analysisSlice = samples.copyOfRange(0, minOf(n, sampleRate * 2))
        val bandEnergies = DoubleArray(GOERTZEL_BANDS_HZ.size) { idx ->
            goertzelPower(analysisSlice, GOERTZEL_BANDS_HZ[idx], sampleRate)
        }
        val totalBandEnergy = bandEnergies.sum().coerceAtLeast(1e-9)
        val normBands = DoubleArray(bandEnergies.size) { idx -> bandEnergies[idx] / totalBandEnergy }

        val logMean = bandEnergies.map { ln(it.coerceAtLeast(1e-12)) }.average()
        val geoMean = kotlin.math.exp(logMean)
        val arithMean = (totalBandEnergy / bandEnergies.size).coerceAtLeast(1e-12)
        val spectralFlatness = (geoMean / arithMean).coerceIn(0.0, 1.0)

        // 16-dim normalized acoustic speaker vector
        val rawVec = DoubleArray(16)
        for (i in normBands.indices) rawVec[i] = normBands[i]
        rawVec[10] = (globalZcr * 4.0).coerceIn(0.0, 1.5)
        rawVec[11] = (crest / 6.0).coerceIn(0.0, 1.5)
        rawVec[12] = (frameStd / meanFrameRms.coerceAtLeast(1e-4)).coerceIn(0.0, 1.5)
        rawVec[13] = (1.0 - spectralFlatness).coerceIn(0.0, 1.0)
        rawVec[14] = (normBands[0] + normBands[1] + normBands[2]).coerceIn(0.0, 1.5) // low pitch weight
        rawVec[15] = (normBands[5] + normBands[6] + normBands[7]).coerceIn(0.0, 1.5) // formant brightness

        val vec = normalizeVector(rawVec)
        val replaySig = computeReplaySignature(frameRmsList, normBands)

        return AcousticSampleFeatures(
            vector = vec,
            rmsEnergy = rms,
            crestFactor = crest,
            silenceRatio = silenceRatio,
            clippingRatio = clippingRatio,
            spectralFlatness = spectralFlatness,
            durationMs = (n * 1000L) / sampleRate,
            replaySignature = replaySig,
        )
    }

    fun buildTemplate(samples: List<AcousticSampleFeatures>, nowMs: Long = System.currentTimeMillis()): EnrolledVoiceTemplate? {
        val valid = samples.filter { it.vector.size == 16 && it.rmsEnergy > 0.01 }
        if (valid.isEmpty()) return null
        val dim = valid.first().vector.size
        val sum = DoubleArray(dim)
        for (s in valid) {
            for (i in 0 until dim) sum[i] += s.vector[i]
        }
        val centroid = normalizeVector(DoubleArray(dim) { sum[it] / valid.size })
        return EnrolledVoiceTemplate(
            centroid = centroid,
            sampleCount = valid.size,
            enrolledAt = nowMs,
            averageCrestFactor = valid.map { it.crestFactor }.average(),
            threshold = 0.88,
        )
    }

    fun verifySpeaker(
        template: EnrolledVoiceTemplate?,
        candidate: AcousticSampleFeatures,
        recentReplaySignatures: Set<String>,
        recentVectors: List<DoubleArray> = emptyList(),
    ): VoiceVerificationResult {
        if (template == null) {
            return VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_NO_ENROLLMENT,
                similarityScore = 0.0,
                livenessPassed = false,
                message = "No owner voice profile enrolled yet. Enroll your voice or use Android Biometrics.",
            )
        }
        if (candidate.durationMs < 500L || candidate.rmsEnergy < 0.008 || candidate.silenceRatio > 0.92) {
            return VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_EMPTY_AUDIO,
                similarityScore = 0.0,
                livenessPassed = false,
                message = "Voice sample too quiet or too short. Speak clearly closer to the mic.",
            )
        }

        // Anti-replay check 1: exact acoustic signature repeat
        if (candidate.replaySignature in recentReplaySignatures) {
            return VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_REPLAY_SUSPECTED,
                similarityScore = 0.0,
                livenessPassed = false,
                message = "Suspicious recording replay detected (duplicate acoustic signature). Authentication denied.",
            )
        }

        // Anti-replay check 2: suspiciously identical vector to a recent attempt (replayed clip)
        if (recentVectors.any { cosineSimilarity(it, candidate.vector) > 0.997 }) {
            return VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_REPLAY_SUSPECTED,
                similarityScore = 0.0,
                livenessPassed = false,
                message = "Suspicious recording replay detected (near-identical waveform). Please speak live or use Biometrics.",
            )
        }

        // Liveness heuristic check: overly clipped, flat loudspeaker compression, or robotic flatness
        if (candidate.clippingRatio > 0.14 || candidate.crestFactor < 1.35 || candidate.spectralFlatness > 0.92) {
            return VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_POOR_LIVENESS,
                similarityScore = 0.0,
                livenessPassed = false,
                message = "Liveness check failed (possible speaker playback or distorted recording).",
            )
        }

        val score = cosineSimilarity(template.centroid, candidate.vector)
        return if (score >= template.threshold) {
            VoiceVerificationResult(
                status = VoiceVerificationStatus.VERIFIED,
                similarityScore = score,
                livenessPassed = true,
                message = "Owner voice matched (${(score * 100).toInt()}% confidence).",
            )
        } else {
            VoiceVerificationResult(
                status = VoiceVerificationStatus.REJECTED_UNAUTHORIZED_SPEAKER,
                similarityScore = score,
                livenessPassed = true,
                message = "Unauthorized voice rejected (${(score * 100).toInt()}% match < ${(template.threshold * 100).toInt()}% required).",
            )
        }
    }

    fun cosineSimilarity(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 1e-12) (dot / denom).coerceIn(0.0, 1.0) else 0.0
    }

    private fun normalizeVector(v: DoubleArray): DoubleArray {
        val norm = sqrt(v.sumOf { it * it }).coerceAtLeast(1e-9)
        return DoubleArray(v.size) { v[it] / norm }
    }

    private fun goertzelPower(samples: ShortArray, targetFreqHz: Double, sampleRate: Int): Double {
        // Use 32ms Hann-windowed frames (~31 Hz spectral width) averaged across the utterance
        // so natural human pitch drift (±10 Hz) stays robust instead of falling between narrow 1 Hz bins.
        val frameSize = (sampleRate * 0.032).toInt().coerceAtLeast(128).coerceAtMost(samples.size)
        val hop = (frameSize / 2).coerceAtLeast(64)
        val stepFrames = (((samples.size - frameSize) / hop).coerceAtLeast(1) / 24).coerceAtLeast(1)
        val window = DoubleArray(frameSize) { i ->
            0.5 * (1.0 - cos((2.0 * PI * i) / (frameSize - 1).coerceAtLeast(1)))
        }
        val freqs = doubleArrayOf(targetFreqHz * 0.90, targetFreqHz, targetFreqHz * 1.10)
        val weights = doubleArrayOf(0.25, 0.50, 0.25)

        var totalPower = 0.0
        var framesCounted = 0
        var pos = 0
        while (pos + frameSize <= samples.size) {
            for (fIdx in freqs.indices) {
                totalPower += weights[fIdx] * goertzelFrame(samples, pos, frameSize, window, freqs[fIdx], sampleRate)
            }
            framesCounted++
            pos += hop * stepFrames
        }
        return if (framesCounted > 0) totalPower / framesCounted else 0.0
    }

    private fun goertzelFrame(
        samples: ShortArray,
        offset: Int,
        frameSize: Int,
        window: DoubleArray,
        targetFreqHz: Double,
        sampleRate: Int,
    ): Double {
        val omega = (2.0 * PI * targetFreqHz) / sampleRate
        val coeff = 2.0 * cos(omega)
        var sPrev = 0.0
        var sPrev2 = 0.0
        for (i in 0 until frameSize) {
            val x = (samples[offset + i] / 32768.0) * window[i]
            val s = x + coeff * sPrev - sPrev2
            sPrev2 = sPrev
            sPrev = s
        }
        val power = sPrev2 * sPrev2 + sPrev * sPrev - coeff * sPrev * sPrev2
        return power.coerceAtLeast(0.0) / frameSize
    }

    private fun computeReplaySignature(frameRms: List<Double>, bands: DoubleArray): String {
        val bucketedRms = frameRms.take(24).joinToString(",") { "%.2f".format(it) }
        val bucketedBands = bands.joinToString(",") { "%.3f".format(it) }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$bucketedRms|$bucketedBands".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
