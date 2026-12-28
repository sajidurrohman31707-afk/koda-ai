package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val inputText: String,
    val responseText: String,
    val actionTag: String,
    val source: String, // VOICE, TEXT, PC_LAN, ROUTINE
    val success: Boolean = true,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "vault_notes")
data class VaultNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val isReminder: Boolean = false,
    val isDone: Boolean = false,
    val isPinned: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val iconKey: String, // night, work, battery, focus, drive
    val commandsDelimited: String, // pipe-separated commands
    val lastRunAt: Long = 0L,
)

@Entity(tableName = "trusted_devices")
data class TrustedDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val ipAddress: String,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val severity: String, // INFO, WARN, CRITICAL
    val eventType: String, // WAKE, AUTH_OK, AUTH_FAIL, REPLAY_BLOCK, SENSITIVE_GATE, EMERGENCY_STOP, LOCK, MIC_TOGGLE, PERMISSION_REVOKE
    val actor: String, // OWNER, VOICE, PC_LAN, SYSTEM
    val detail: String,
    val prevHash: String,
    val entryHash: String,
    val timestamp: Long = System.currentTimeMillis(),
)
