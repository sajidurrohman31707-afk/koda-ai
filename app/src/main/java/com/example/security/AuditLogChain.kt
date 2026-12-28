package com.example.security

import com.example.data.local.SecurityEventEntity
import java.security.MessageDigest

/**
 * Tamper-evident SHA-256 hash chain for local Security Activity Log entries.
 */
object AuditLogChain {
    const val GENESIS_HASH = "0000000000000000"

    fun computeHash(
        prevHash: String,
        timestamp: Long,
        severity: String,
        eventType: String,
        actor: String,
        detail: String,
    ): String {
        val payload = "$prevHash|$timestamp|$severity|$eventType|$actor|$detail"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    /**
     * Verifies oldest-to-newest integrity of the hash chain.
     */
    fun verifyChain(eventsOldestFirst: List<SecurityEventEntity>): Boolean {
        var expectedPrev = GENESIS_HASH
        for (event in eventsOldestFirst) {
            if (event.prevHash != expectedPrev) return false
            val recomputed = computeHash(
                prevHash = event.prevHash,
                timestamp = event.timestamp,
                severity = event.severity,
                eventType = event.eventType,
                actor = event.actor,
                detail = event.detail,
            )
            if (recomputed != event.entryHash) return false
            expectedPrev = event.entryHash
        }
        return true
    }
}
