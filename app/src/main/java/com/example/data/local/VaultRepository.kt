package com.example.data.local

import com.example.security.AuditLogChain
import kotlinx.coroutines.flow.Flow

class VaultRepository(private val database: VaultDatabase) {
    private val commandLogDao = database.commandLogDao()
    private val vaultNoteDao = database.vaultNoteDao()
    private val routineDao = database.routineDao()
    private val trustedDeviceDao = database.trustedDeviceDao()
    private val securityEventDao = database.securityEventDao()

    val recentLogs: Flow<List<CommandLogEntity>> = commandLogDao.observeRecentLogs()
    val notes: Flow<List<VaultNoteEntity>> = vaultNoteDao.observeAllNotes()
    val routines: Flow<List<RoutineEntity>> = routineDao.observeAllRoutines()
    val trustedDevices: Flow<List<TrustedDeviceEntity>> = trustedDeviceDao.observeAllDevices()
    val securityEvents: Flow<List<SecurityEventEntity>> = securityEventDao.observeRecentEvents()

    suspend fun addLog(log: CommandLogEntity): Long = commandLogDao.insert(log)
    suspend fun deleteLog(id: Long) = commandLogDao.deleteById(id)
    suspend fun clearLogs() = commandLogDao.clearAll()

    suspend fun addNote(
        title: String,
        content: String,
        isReminder: Boolean = false,
        isPinned: Boolean = false,
    ): Long = vaultNoteDao.insert(
        VaultNoteEntity(
            title = title.trim().ifEmpty { "Private Note" },
            content = content.trim(),
            isReminder = isReminder,
            isPinned = isPinned,
        )
    )

    suspend fun updateNote(note: VaultNoteEntity) = vaultNoteDao.update(note)
    suspend fun deleteNote(note: VaultNoteEntity) = vaultNoteDao.delete(note)

    suspend fun addRoutine(name: String, description: String, iconKey: String, commands: List<String>) {
        routineDao.insert(
            RoutineEntity(
                name = name.trim(),
                description = description.trim(),
                iconKey = iconKey,
                commandsDelimited = commands.joinToString("|") { it.trim() },
            )
        )
    }

    suspend fun markRoutineRun(routine: RoutineEntity) {
        routineDao.update(routine.copy(lastRunAt = System.currentTimeMillis()))
    }

    suspend fun deleteRoutine(routine: RoutineEntity) = routineDao.delete(routine)

    suspend fun addTrustedDevice(label: String, ipAddress: String) {
        val existing = trustedDeviceDao.findByIp(ipAddress.trim())
        if (existing != null) {
            trustedDeviceDao.touchByIp(ipAddress.trim(), System.currentTimeMillis())
        } else {
            trustedDeviceDao.insert(
                TrustedDeviceEntity(label = label.trim(), ipAddress = ipAddress.trim())
            )
        }
    }

    suspend fun touchTrustedDevice(ipAddress: String) {
        trustedDeviceDao.touchByIp(ipAddress.trim(), System.currentTimeMillis())
    }

    suspend fun deleteTrustedDevice(device: TrustedDeviceEntity) = trustedDeviceDao.delete(device)

    suspend fun clearAllTrustedDevices() = trustedDeviceDao.deleteAll()

    suspend fun logSecurityEvent(
        severity: String,
        eventType: String,
        actor: String,
        detail: String,
    ): SecurityEventEntity {
        val prevHash = securityEventDao.getLatest()?.entryHash ?: AuditLogChain.GENESIS_HASH
        val ts = System.currentTimeMillis()
        val entryHash = AuditLogChain.computeHash(prevHash, ts, severity, eventType, actor, detail)
        val event = SecurityEventEntity(
            severity = severity,
            eventType = eventType,
            actor = actor,
            detail = detail,
            prevHash = prevHash,
            entryHash = entryHash,
            timestamp = ts,
        )
        val id = securityEventDao.insert(event)
        return event.copy(id = id)
    }

    suspend fun verifySecurityChain(): Boolean {
        val all = securityEventDao.getAllOrderedAsc()
        return AuditLogChain.verifyChain(all)
    }

    suspend fun seedStarterRoutinesIfNeeded() {
        if (routineDao.count() == 0) {
            routineDao.insertAll(
                listOf(
                    RoutineEntity(
                        name = "Night Quiet",
                        description = "Switch to vibrate, lower media volume, turn torch off",
                        iconKey = "night",
                        commandsDelimited = "vibrate|volume 15|torch off",
                    ),
                    RoutineEntity(
                        name = "Desk Ready",
                        description = "Normal ring, balanced volume, show battery & local PC IP",
                        iconKey = "work",
                        commandsDelimited = "ring|volume 60|battery|pc link",
                    ),
                    RoutineEntity(
                        name = "System Check",
                        description = "Check battery charge, free storage, and local clock",
                        iconKey = "battery",
                        commandsDelimited = "battery|storage|time",
                    ),
                )
            )
        }
    }
}
