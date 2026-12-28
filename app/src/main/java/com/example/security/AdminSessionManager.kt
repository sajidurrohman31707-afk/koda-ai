package com.example.security

import java.util.Locale

enum class AdminSessionMode {
    LOCKED,
    WAKE_DETECTED,
    AUTHENTICATING,
    ADMIN_ACTIVE,
    COOLDOWN_LOCKED,
    EMERGENCY_STOPPED,
}

data class AdminSessionSnapshot(
    val mode: AdminSessionMode = AdminSessionMode.LOCKED,
    val wakePhrase: String = AdminSessionManager.DEFAULT_WAKE_PHRASE,
    val timeoutMinutes: Int = 5,
    val authenticatedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val cooldownUntilMs: Long = 0L,
    val failedAttempts: Int = 0,
    val maxFailedAttempts: Int = 3,
    val authMethodUsed: String = "None",
    val livenessChallenge: String = "",
    val lastDenialReason: String? = null,
) {
    val isAdminActive: Boolean get() = mode == AdminSessionMode.ADMIN_ACTIVE

    fun remainingSeconds(nowMs: Long): Long {
        if (mode != AdminSessionMode.ADMIN_ACTIVE || expiresAtMs <= nowMs) return 0L
        return (expiresAtMs - nowMs) / 1000L
    }

    fun cooldownRemainingSeconds(nowMs: Long): Long {
        if (mode != AdminSessionMode.COOLDOWN_LOCKED || cooldownUntilMs <= nowMs) return 0L
        return (cooldownUntilMs - nowMs) / 1000L
    }
}

/**
 * Pure, testable Admin Mode session state machine.
 * Enforces:
 * - Wake phrase NEVER unlocks Admin Mode directly.
 * - Automatic expiration after configurable timeout.
 * - Cooldown lockout after consecutive failed attempts.
 * - Immediate lock on interrupted session / lock screen / Emergency Stop.
 */
class AdminSessionManager(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val cooldownDurationMs: Long = 60_000L,
    private val maxFailures: Int = 3,
) {
    companion object {
        const val DEFAULT_WAKE_PHRASE = "Koda, I am here."

        fun normalizePhrase(input: String): String =
            input.lowercase(Locale.ROOT)
                .replace(Regex("""[^a-z0-9\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
    }

    var state: AdminSessionSnapshot = AdminSessionSnapshot(maxFailedAttempts = maxFailures)
        private set

    fun configureWakePhrase(phrase: String) {
        val cleaned = phrase.trim().ifEmpty { DEFAULT_WAKE_PHRASE }
        state = state.copy(wakePhrase = cleaned)
    }

    fun configureTimeoutMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 60)
        state = state.copy(timeoutMinutes = clamped)
    }

    fun matchesWakePhrase(spokenOrTyped: String): Boolean {
        val target = normalizePhrase(state.wakePhrase)
        val input = normalizePhrase(spokenOrTyped)
        if (target.isEmpty() || input.isEmpty()) return false
        return input == target || input.contains(target)
    }

    /**
     * Step 1: Wake phrase detected -> transitions to WAKE_DETECTED (pending auth),
     * NEVER grants Admin Mode automatically!
     */
    fun onWakePhraseDetected(): AdminSessionSnapshot {
        val now = clock()
        refreshExpiry(now)
        if (state.mode == AdminSessionMode.EMERGENCY_STOPPED) {
            state = state.copy(
                lastDenialReason = "Emergency Stop is active. Use Android Biometrics to recover."
            )
            return state
        }
        if (state.mode == AdminSessionMode.COOLDOWN_LOCKED && now < state.cooldownUntilMs) {
            state = state.copy(
                lastDenialReason = "Too many failed attempts. Wait ${state.cooldownRemainingSeconds(now)}s or use Android Biometrics."
            )
            return state
        }
        state = state.copy(
            mode = AdminSessionMode.WAKE_DETECTED,
            livenessChallenge = VoiceBiometricsEngine.generateLivenessChallenge(),
            lastDenialReason = null,
        )
        return state
    }

    fun beginAuthenticating(): AdminSessionSnapshot {
        val now = clock()
        refreshExpiry(now)
        if (state.mode == AdminSessionMode.EMERGENCY_STOPPED) return state
        if (state.mode == AdminSessionMode.COOLDOWN_LOCKED && now < state.cooldownUntilMs) return state
        state = state.copy(mode = AdminSessionMode.AUTHENTICATING, lastDenialReason = null)
        return state
    }

    fun onAuthenticationSucceeded(method: String): AdminSessionSnapshot {
        val now = clock()
        val expires = now + state.timeoutMinutes * 60_000L
        state = state.copy(
            mode = AdminSessionMode.ADMIN_ACTIVE,
            authenticatedAtMs = now,
            expiresAtMs = expires,
            cooldownUntilMs = 0L,
            failedAttempts = 0,
            authMethodUsed = method,
            livenessChallenge = "",
            lastDenialReason = null,
        )
        return state
    }

    fun onAuthenticationFailed(reason: String, suspiciousReplay: Boolean = false): AdminSessionSnapshot {
        val now = clock()
        val failures = state.failedAttempts + if (suspiciousReplay) 2 else 1
        state = if (failures >= maxFailures || suspiciousReplay) {
            state.copy(
                mode = AdminSessionMode.COOLDOWN_LOCKED,
                failedAttempts = failures,
                cooldownUntilMs = now + cooldownDurationMs,
                lastDenialReason = reason,
            )
        } else {
            state.copy(
                mode = AdminSessionMode.LOCKED,
                failedAttempts = failures,
                lastDenialReason = reason,
            )
        }
        return state
    }

    fun refreshExpiry(nowMs: Long = clock()): Boolean {
        return when (state.mode) {
            AdminSessionMode.ADMIN_ACTIVE -> {
                if (nowMs >= state.expiresAtMs) {
                    state = state.copy(
                        mode = AdminSessionMode.LOCKED,
                        authenticatedAtMs = 0L,
                        expiresAtMs = 0L,
                        authMethodUsed = "None",
                        lastDenialReason = "Admin session expired automatically.",
                    )
                    true
                } else {
                    false
                }
            }
            AdminSessionMode.COOLDOWN_LOCKED -> {
                if (nowMs >= state.cooldownUntilMs) {
                    state = state.copy(
                        mode = AdminSessionMode.LOCKED,
                        cooldownUntilMs = 0L,
                        failedAttempts = 0,
                    )
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    fun lockSession(reason: String = "Admin session locked manually."): AdminSessionSnapshot {
        if (state.mode == AdminSessionMode.EMERGENCY_STOPPED) return state
        state = state.copy(
            mode = AdminSessionMode.LOCKED,
            authenticatedAtMs = 0L,
            expiresAtMs = 0L,
            authMethodUsed = "None",
            livenessChallenge = "",
            lastDenialReason = reason,
        )
        return state
    }

    /**
     * Called when app is backgrounded, interrupted, or Android lock screen activates.
     */
    fun onSessionInterrupted(reason: String = "Session interrupted; re-authentication required."): AdminSessionSnapshot {
        if (state.mode == AdminSessionMode.ADMIN_ACTIVE ||
            state.mode == AdminSessionMode.AUTHENTICATING ||
            state.mode == AdminSessionMode.WAKE_DETECTED
        ) {
            state = state.copy(
                mode = AdminSessionMode.LOCKED,
                authenticatedAtMs = 0L,
                expiresAtMs = 0L,
                authMethodUsed = "None",
                livenessChallenge = "",
                lastDenialReason = reason,
            )
        }
        return state
    }

    fun activateEmergencyStop(): AdminSessionSnapshot {
        state = state.copy(
            mode = AdminSessionMode.EMERGENCY_STOPPED,
            authenticatedAtMs = 0L,
            expiresAtMs = 0L,
            authMethodUsed = "None",
            livenessChallenge = "",
            lastDenialReason = "Emergency Stop engaged by owner. All Koda controls locked.",
        )
        return state
    }

    fun clearEmergencyStopWithBiometric(): AdminSessionSnapshot {
        return onAuthenticationSucceeded("Android Biometric Recovery")
    }
}
