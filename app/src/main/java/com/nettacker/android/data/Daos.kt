package com.nettacker.android.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ScanRecord): Long

    @Query("SELECT * FROM scan_history ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ScanRecord>>

    @Query("SELECT * FROM scan_history WHERE id = :id")
    suspend fun findById(id: Long): ScanRecord?

    @Query("UPDATE scan_history SET explanation = :explanation, resultJson = :json, findings = :findings, status = :status, error = :error WHERE id = :id")
    suspend fun updateResult(id: Long, explanation: String, json: String, findings: Int, status: String, error: String?)

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scan_history")
    suspend fun deleteAll()
}

@Dao
interface ChatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessage): Long

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun forSession(sessionId: Long): List<ChatMessage>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<ChatMessage>

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}

@Dao
interface CommandDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CommandRecord): Long

    @Query("SELECT * FROM command_history ORDER BY timestamp DESC LIMIT 100")
    fun observeAll(): Flow<List<CommandRecord>>

    @Query("DELETE FROM command_history")
    suspend fun deleteAll()
}

@Database(
    entities = [ScanRecord::class, ChatMessage::class, CommandRecord::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao
    abstract fun chatDao(): ChatDao
    abstract fun commandDao(): CommandDao
}
