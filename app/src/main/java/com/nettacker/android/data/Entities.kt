package com.nettacker.android.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Satu sesi scan yang tersimpan di Riwayat. */
@Entity(tableName = "scan_history")
data class ScanRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val target: String,
    val command: String,
    val modules: String,
    val findings: Int,
    val resultJson: String,
    val explanation: String = "",
    val status: String = "done", // done | error | cancelled
    val error: String? = null
)

/** Satu pesan dalam sesi chat AI (dipakai untuk konteks 10 pesan terakhir). */
@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // user | assistant | system
    val content: String,
    val timestamp: Long
)

/** Riwayat perintah terminal manual (bisa dipanggil ulang). */
@Entity(tableName = "command_history")
data class CommandRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val command: String,
    val timestamp: Long
)
