package com.example.security

import com.example.data.local.SecurityEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class KodaSecurityTest {

    private fun synthesizeVoice(
        baseFreqHz: Double,
        harmonic2Hz: Double,
        amplitude: Double = 0.45,
        modFreqHz: Double = 3.2,
        phaseOffset: Double = 0.0,
        durationMs: Int = 1200,
    ): ShortArray {
        val sr = VoiceBiometricsEngine.SAMPLE_RATE_HZ
        val n = (sr * durationMs) / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / sr
            // Natural amplitude envelope (syllable modulation so crest factor stays speech-like)
            val env = 0.25 + 0.75 * kotlin.math.abs(sin(2.0 * PI * modFreqHz * t + phaseOffset))
            val wave = (0.62 * sin(2.0 * PI * baseFreqHz * t + phaseOffset) +
                0.28 * sin(2.0 * PI * harmonic2Hz * t) +
                0.10 * sin(2.0 * PI * (baseFreqHz * 3.0) * t)) * env * amplitude
            (wave.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
        }
    }

    @Test
    fun `wake phrase activates pending session without granting admin mode`() {
        var now = 1_000_000L
        val manager = AdminSessionManager(clock = { now })

        assertTrue(manager.matchesWakePhrase("koda i am here"))
        assertTrue(manager.matchesWakePhrase("Koda, I am here!"))
        assertFalse(manager.matchesWakePhrase("hello assistant"))

        val state = manager.onWakePhraseDetected()
        assertEquals(AdminSessionMode.WAKE_DETECTED, state.mode)
        assertFalse("Wake phrase alone must NEVER grant Admin Mode", state.isAdminActive)
        assertTrue("Liveness challenge should be generated", state.livenessChallenge.isNotBlank())

        // Custom wake phrase
        manager.configureWakePhrase("Shield activate Koda")
        assertTrue(manager.matchesWakePhrase("shield activate koda"))
        assertFalse(manager.matchesWakePhrase("Koda, I am here."))
    }

    @Test
    fun `voice verification matches enrolled owner and rejects unauthorized speaker`() {
        val ownerSamples = listOf(
            VoiceBiometricsEngine.extractFeatures(synthesizeVoice(185.0, 480.0, phaseOffset = 0.1, modFreqHz = 2.9)),
            VoiceBiometricsEngine.extractFeatures(synthesizeVoice(190.0, 495.0, phaseOffset = 0.4, modFreqHz = 3.4)),
            VoiceBiometricsEngine.extractFeatures(synthesizeVoice(182.0, 470.0, phaseOffset = 0.8, modFreqHz = 3.1)),
        )
        val template = VoiceBiometricsEngine.buildTemplate(ownerSamples, nowMs = 5000L)
        assertNotNull(template)

        // Fresh live owner utterance with different modulation phase
        val liveOwner = VoiceBiometricsEngine.extractFeatures(
            synthesizeVoice(188.0, 488.0, phaseOffset = 1.7, modFreqHz = 3.9, amplitude = 0.50)
        )
        val ownerResult = VoiceBiometricsEngine.verifySpeaker(
            template = template,
            candidate = liveOwner,
            recentReplaySignatures = emptySet(),
            recentVectors = emptyList(),
        )
        assertTrue("Expected owner match, got: ${ownerResult.message}", ownerResult.isVerified)

        // Different speaker (higher pitch + shifted formants)
        val impostor = VoiceBiometricsEngine.extractFeatures(
            synthesizeVoice(340.0, 1450.0, phaseOffset = 0.5, modFreqHz = 2.5, amplitude = 0.48)
        )
        val impostorResult = VoiceBiometricsEngine.verifySpeaker(
            template = template,
            candidate = impostor,
            recentReplaySignatures = setOf(liveOwner.replaySignature),
            recentVectors = listOf(liveOwner.vector),
        )
        assertFalse("Unauthorized speaker must be rejected", impostorResult.isVerified)
        assertEquals(VoiceVerificationStatus.REJECTED_UNAUTHORIZED_SPEAKER, impostorResult.status)
    }

    @Test
    fun `voice verification rejects recorded replay attack`() {
        val ownerSample = VoiceBiometricsEngine.extractFeatures(
            synthesizeVoice(210.0, 700.0, phaseOffset = 0.2, modFreqHz = 3.0)
        )
        val template = VoiceBiometricsEngine.buildTemplate(listOf(ownerSample))
        assertNotNull(template)

        val attempt1 = VoiceBiometricsEngine.extractFeatures(
            synthesizeVoice(212.0, 705.0, phaseOffset = 1.1, modFreqHz = 3.5)
        )
        val firstRes = VoiceBiometricsEngine.verifySpeaker(template, attempt1, emptySet(), emptyList())
        assertTrue(firstRes.isVerified)

        // Replay exact same recording
        val replayRes = VoiceBiometricsEngine.verifySpeaker(
            template = template,
            candidate = attempt1,
            recentReplaySignatures = setOf(attempt1.replaySignature),
            recentVectors = listOf(attempt1.vector),
        )
        assertFalse("Recorded replay must be rejected", replayRes.isVerified)
        assertEquals(VoiceVerificationStatus.REJECTED_REPLAY_SUSPECTED, replayRes.status)
    }

    @Test
    fun `voice verification rejects flat compressed loudspeaker playback`() {
        val sr = VoiceBiometricsEngine.SAMPLE_RATE_HZ
        val flatClipped = ShortArray(sr) { i ->
            val v = if (sin(2.0 * PI * 210.0 * i / sr) >= 0) 0.995 else -0.995
            (v * 32767).toInt().toShort()
        }
        val ownerSample = VoiceBiometricsEngine.extractFeatures(
            synthesizeVoice(210.0, 700.0, phaseOffset = 0.2)
        )
        val template = VoiceBiometricsEngine.buildTemplate(listOf(ownerSample))
        val result = VoiceBiometricsEngine.verifySpeaker(
            template = template,
            candidate = VoiceBiometricsEngine.extractFeatures(flatClipped),
            recentReplaySignatures = emptySet(),
        )
        assertFalse(result.isVerified)
        assertEquals(VoiceVerificationStatus.REJECTED_POOR_LIVENESS, result.status)
    }

    @Test
    fun `session expires after timeout and locks on interruption`() {
        var now = 100_000L
        val manager = AdminSessionManager(clock = { now })
        manager.configureTimeoutMinutes(1)

        manager.onAuthenticationSucceeded("Voice")
        assertTrue(manager.state.isAdminActive)

        // Still valid at 59s
        now += 59_000L
        assertFalse(manager.refreshExpiry(now))
        assertTrue(manager.state.isAdminActive)

        // Expired at 61s
        now += 2_000L
        assertTrue(manager.refreshExpiry(now))
        assertEquals(AdminSessionMode.LOCKED, manager.state.mode)

        // Interrupted session locks immediately
        manager.onAuthenticationSucceeded("Biometric")
        assertTrue(manager.state.isAdminActive)
        manager.onSessionInterrupted()
        assertEquals(AdminSessionMode.LOCKED, manager.state.mode)
        assertFalse(manager.state.isAdminActive)
    }

    @Test
    fun `consecutive failures trigger cooldown and emergency stop blocks wake`() {
        var now = 0L
        val manager = AdminSessionManager(clock = { now }, cooldownDurationMs = 30_000L, maxFailures = 3)

        manager.onAuthenticationFailed("Bad voice 1")
        assertEquals(AdminSessionMode.LOCKED, manager.state.mode)
        manager.onAuthenticationFailed("Bad voice 2")
        assertEquals(AdminSessionMode.LOCKED, manager.state.mode)
        manager.onAuthenticationFailed("Bad voice 3")
        assertEquals(AdminSessionMode.COOLDOWN_LOCKED, manager.state.mode)

        // Emergency stop stays locked even after wake phrase
        manager.activateEmergencyStop()
        assertEquals(AdminSessionMode.EMERGENCY_STOPPED, manager.state.mode)
        manager.onWakePhraseDetected()
        assertEquals(AdminSessionMode.EMERGENCY_STOPPED, manager.state.mode)

        // Only biometric recovery clears Emergency Stop
        manager.clearEmergencyStopWithBiometric()
        assertTrue(manager.state.isAdminActive)
    }

    @Test
    fun `sensitive action guard requires step-up and audit log detects tampering`() {
        assertEquals(SensitiveActionType.DELETE_DATA, SensitiveActionGuard.classifyCommand("delete all notes"))
        assertEquals(SensitiveActionType.SEND_MESSAGE, SensitiveActionGuard.classifyCommand("send message to Rahul"))
        assertEquals(SensitiveActionType.SHARE_PRIVATE, SensitiveActionGuard.classifyCommand("export my notes"))
        assertTrue(SensitiveActionGuard.requiresStepUp(SensitiveActionType.CHANGE_SECURITY))

        val h1 = AuditLogChain.computeHash(AuditLogChain.GENESIS_HASH, 100L, "INFO", "WAKE", "VOICE", "Wake ok")
        val e1 = SecurityEventEntity(1, "INFO", "WAKE", "VOICE", "Wake ok", AuditLogChain.GENESIS_HASH, h1, 100L)
        val h2 = AuditLogChain.computeHash(h1, 200L, "WARN", "REPLAY_BLOCK", "VOICE", "Replay denied")
        val e2 = SecurityEventEntity(2, "WARN", "REPLAY_BLOCK", "VOICE", "Replay denied", h1, h2, 200L)

        assertTrue(AuditLogChain.verifyChain(listOf(e1, e2)))

        // Tamper with detail
        val tampered = e1.copy(detail = "Forged entry")
        assertFalse("Tampered audit chain must fail verification", AuditLogChain.verifyChain(listOf(tampered, e2)))
    }
}
