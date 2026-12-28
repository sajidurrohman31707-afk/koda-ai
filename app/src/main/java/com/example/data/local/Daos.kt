package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandLogDao {
    @Query("SELECT * FROM command_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<CommandLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: CommandLogEntity): Long

    @Query("DELETE FROM command_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM command_logs")
    suspend fun clearAll()
}

@Dao
interface VaultNoteDao {
    @Query("SELECT * FROM vault_notes ORDER BY isPinned DESC, timestamp DESC")
    fun observeAllNotes(): Flow<List<VaultNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: VaultNoteEntity): Long

    @Update
    suspend fun update(note: VaultNoteEntity)

    @Delete
    suspend fun delete(note: VaultNoteEntity)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY id ASC")
    fun observeAllRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT COUNT(*) FROM routines")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(routine: RoutineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(routines: List<RoutineEntity>)

    @Update
    suspend fun update(routine: RoutineEntity)

    @Delete
    suspend fun delete(routine: RoutineEntity)
}

@Dao
interface TrustedDeviceDao {
    @Query("SELECT * FROM trusted_devices ORDER BY lastSeenAt DESC")
    fun observeAllDevices(): Flow<List<TrustedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(device: TrustedDeviceEntity): Long

    @Query("UPDATE trusted_devices SET lastSeenAt = :timestamp WHERE ipAddress = :ip")
    suspend fun touchByIp(ip: String, timestamp: Long)

    @Query("SELECT * FROM trusted_devices WHERE ipAddress = :ip LIMIT 1")
    suspend fun findByIp(ip: String): TrustedDeviceEntity?

    @Delete
    suspend fun delete(device: TrustedDeviceEntity)

    @Query("DELETE FROM trusted_devices")
    suspend fun deleteAll()
}

@Dao
interface SecurityEventDao {
    @Query("SELECT * FROM security_events ORDER BY id DESC LIMIT 150")
    fun observeRecentEvents(): Flow<List<SecurityEventEntity>>

    @Query("SELECT * FROM security_events ORDER BY id ASC")
    suspend fun getAllOrderedAsc(): List<SecurityEventEntity>

    @Query("SELECT * FROM security_events ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(): SecurityEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SecurityEventEntity): Long

    @Query("DELETE FROM security_events")
    suspend fun clearAll()
}
