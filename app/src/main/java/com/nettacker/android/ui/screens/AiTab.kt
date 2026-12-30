package com.nettacker.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nettacker.android.ui.AppViewModel
import com.nettacker.android.ui.ChatItem
import com.nettacker.android.ui.components.LogHeaderRow
import com.nettacker.android.ui.components.TerminalCard
import com.nettacker.android.ui.components.TerminalLog
import com.nettacker.android.ui.theme.ErrorRed
import com.nettacker.android.ui.theme.MatrixGreen
import com.nettacker.android.ui.theme.MatrixGreenDim
import com.nettacker.android.ui.theme.SurfaceCard
import com.nettacker.android.ui.theme.TerminalBorder
import com.nettacker.android.ui.theme.TextPrimary
import com.nettacker.android.ui.theme.TextSecondary
import com.nettacker.android.util.LogExport

@Composable
fun AiTab(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val chat by vm.chat.collectAsStateCompat()
    val aiBusy by vm.aiBusy.collectAsStateCompat()
    val scan by vm.scan.collectAsStateCompat()
    val settings by vm.settings.collectAsStateCompat()
    val listState = rememberLazyListState()

    var input by rememberSaveable { mutableStateOf("") }
    var editedCommand by rememberSaveable { mutableStateOf("") }
    var lastCommandId by rememberSaveable { mutableStateOf(-1L) }

    // Ambil perintah terakhir dari chat ke kartu terminal
    LaunchedEffect(chat) {
        val lastWithCommand = chat.lastOrNull { !it.command.isNullOrBlank() }
        if (lastWithCommand != null && lastWithCommand.id != lastCommandId) {
            editedCommand = lastWithCommand.command.orEmpty()
            lastCommandId = lastWithCommand.id
        }
    }
    LaunchedEffect(chat.size) {
        if (chat.isNotEmpty()) runCatching { listState.scrollToItem(chat.size - 1) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Asisten AI Nettacker", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Tulis perintah bahasa alami. Perintah yang dihasilkan bisa diedit sebelum dijalankan.",
                    color = TextSecondary, fontSize = 11.sp
                )
            }
            IconButton(onClick = { vm.clearChat(); editedCommand = "" }) {
                Icon(Icons.Default.DeleteSweep, "Bersihkan chat", tint = TextSecondary)
            }
        }

        if (settings.apiKey.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2A1F0A))
                    .border(1.dp, Color(0xFF6B4E12), RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Text(
                    "API key belum diatur. Buka Pengaturan untuk memilih provider dan memasukkan API key.",
                    color = Color(0xFFFFD27A), fontSize = 12.sp
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (chat.isEmpty()) {
                item {
                    Text(
                        "Contoh:\n• cek port terbuka di 192.168.1.1\n• cari subdomain contoh.com sekalian cek portnya\n• website saya bisa di-clickjacking tidak?\n• scan semua kerentanan web tapi jangan brute force",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                    )
                }
            }
            items(chat, key = { it.id }) { item ->
                ChatBubble(item, vm, context)
            }
            if (scan.running || scan.lines.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceCard)
                            .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        LogHeaderRow(
                            title = if (scan.running) "LOG SCAN • berjalan" else "LOG SCAN • selesai",
                            running = scan.running,
                            summary = scan.resultSummary,
                            onSave = {
                                val r = LogExport.saveAndShare(
                                    context,
                                    command = scan.command.ifBlank { editedCommand },
                                    running = scan.running,
                                    resultSummary = scan.resultSummary,
                                    error = scan.error,
                                    lines = scan.lines
                                )
                                r.onSuccess { vm.showMessage("Log disimpan: ${it.name}") }
                                    .onFailure { vm.showMessage("Gagal simpan log: ${it.message}") }
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                        TerminalLog(lines = scan.lines, maxHeight = 260)
                        if (scan.error != null) {
                            Text("Error: ${scan.error}", color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }

        // Kartu terminal perintah (bisa diedit)
        if (editedCommand.isNotBlank() || chat.any { !it.command.isNullOrBlank() }) {
            OutlinedTextField(
                value = editedCommand,
                onValueChange = { editedCommand = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("Perintah Nettacker (bisa diedit)", fontSize = 11.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MatrixGreen
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MatrixGreen,
                    unfocusedBorderColor = TerminalBorder,
                    focusedLabelColor = MatrixGreen,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = MatrixGreen,
                    focusedTextColor = MatrixGreen,
                    unfocusedTextColor = MatrixGreen
                ),
                maxLines = 8,
                singleLine = false,
                supportingText = { Text("${editedCommand.length} karakter", fontSize = 10.sp) }
            )
            TerminalCard(
                command = editedCommand,
                running = scan.running,
                onRun = {
                    vm.rememberCommand(editedCommand)
                    vm.runScan(editedCommand, withAiExplain = true)
                },
                onCopy = {
                    copyToClipboard(context, editedCommand)
                    vm.showMessage("Perintah disalin")
                },
                onStop = { vm.stopScan() },
                modifier = Modifier.padding(top = 6.dp),
                hint = "Validasi Kotlin berlaku untuk hasil edit. Scan berjalan setelah tombol Jalankan ditekan."
            )
        }

        // Input chat
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tulis permintaan…", fontSize = 13.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MatrixGreen,
                    unfocusedBorderColor = TerminalBorder,
                    cursorColor = MatrixGreen,
                    focusedPlaceholderColor = TextSecondary,
                    unfocusedPlaceholderColor = TextSecondary
                ),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank() && !aiBusy) {
                        val t = input; input = ""
                        vm.followUp(t)
                    }
                })
            )
            IconButton(
                onClick = {
                    if (input.isBlank() || aiBusy) return@IconButton
                    val text = input; input = ""
                    val hasCommand = chat.any { !it.command.isNullOrBlank() }
                    if (hasCommand) vm.followUp(text) else vm.translate(text)
                },
                enabled = input.isNotBlank() && !aiBusy
            ) {
                if (aiBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MatrixGreen, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Send, "Kirim", tint = if (input.isNotBlank()) MatrixGreen else TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(item: ChatItem, vm: AppViewModel, context: Context) {
    val isUser = item.role == "user"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isUser) Color(0xFF12261A) else SurfaceCard)
            .border(1.dp, if (isUser) MatrixGreenDim else TerminalBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(
            if (isUser) "ANDA" else "AI",
            color = if (isUser) MatrixGreenDim else MatrixGreen,
            fontSize = 10.sp, fontWeight = FontWeight.Bold
        )
        if (item.pending) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = MatrixGreen, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("AI sedang berpikir…", color = TextSecondary, fontSize = 12.sp)
            }
            return
        }
        if (!item.command.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black)
                    .border(1.dp, TerminalBorder, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(item.command, color = MatrixGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
        Text(
            text = item.content,
            color = if (item.isError) ErrorRed else TextPrimary,
            fontSize = 13.sp, lineHeight = 19.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("nettacker", text))
}

