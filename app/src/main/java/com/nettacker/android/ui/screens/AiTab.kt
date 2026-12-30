package com.nettacker.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nettacker.android.ui.AppViewModel
import com.nettacker.android.ui.components.LogHeaderRow
import com.nettacker.android.ui.components.TerminalActions
import com.nettacker.android.ui.components.TerminalLogFull
import com.nettacker.android.ui.theme.ErrorRed
import com.nettacker.android.ui.theme.MatrixGreen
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

    var input by rememberSaveable { mutableStateOf("") }
    var editedCommand by rememberSaveable { mutableStateOf("") }
    var lastCommandId by rememberSaveable { mutableStateOf(-1L) }

    // Ambil perintah terakhir dari chat ke kotak perintah yang bisa diedit
    LaunchedEffect(chat) {
        val lastWithCommand = chat.lastOrNull { !it.command.isNullOrBlank() }
        if (lastWithCommand != null && lastWithCommand.id != lastCommandId) {
            editedCommand = lastWithCommand.command.orEmpty()
            lastCommandId = lastWithCommand.id
        }
    }

    val lastAssistant = chat.lastOrNull { it.role == "assistant" && !it.pending }
    val aiThinking = chat.any { it.pending }
    val hasCommand = editedCommand.isNotBlank() || chat.any { !it.command.isNullOrBlank() }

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

        // Seluruh isi tab mengalir dalam satu scroll halaman; tidak ada scroll bersarang.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp)
        ) {
            // 1. Pertanyaan + tombol Tanya AI
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis permintaan…", fontSize = 13.sp) },
                    textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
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
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (input.isBlank() || aiBusy) return@Button
                        val text = input; input = ""
                        val hasChatCommand = chat.any { !it.command.isNullOrBlank() }
                        if (hasChatCommand) vm.followUp(text) else vm.translate(text)
                    },
                    enabled = input.isNotBlank() && !aiBusy,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatrixGreen,
                        contentColor = Color.Black,
                        disabledContainerColor = Color(0xFF1A241B),
                        disabledContentColor = TextSecondary
                    )
                ) {
                    if (aiBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MatrixGreen, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Send, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Tanya AI", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 2. Kotak perintah (satu-satunya tampilan perintah, bisa diedit, tinggi mengikuti isi)
            if (hasCommand) {
                OutlinedTextField(
                    value = editedCommand,
                    onValueChange = { editedCommand = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text("Perintah Nettacker (bisa diedit)", fontSize = 11.sp) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MatrixGreen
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
                    singleLine = false,
                    minLines = 1
                )

                // 3. Tombol Jalankan dan Salin sejajar, tepat di bawah kotak perintah
                TerminalActions(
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
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // 4. Status dan hasil scan (tampil penuh, tanpa scroll dalam)
            if (scan.running || scan.lines.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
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
                    TerminalLogFull(lines = scan.lines)
                    if (scan.error != null) {
                        Text("Error: ${scan.error}", color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }

            // 5. Penjelasan AI (tampil penuh, tinggi mengikuti isi)
            if (lastAssistant != null || aiThinking) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceCard)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        "PENJELASAN AI",
                        color = MatrixGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (aiThinking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = MatrixGreen, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("AI sedang berpikir…", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    if (lastAssistant != null) {
                        Text(
                            text = lastAssistant.content,
                            color = if (lastAssistant.isError) ErrorRed else TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // 6. Tombol Jelaskan Hasil
            if (scan.running || scan.lines.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        vm.explainScanResult(
                            command = scan.command.ifBlank { editedCommand },
                            jsonText = scan.resultJson.ifBlank { "(tidak ada JSON)" },
                            events = scan.events,
                            recordId = scan.recordId
                        )
                    },
                    enabled = !scan.running && !aiBusy,
                    modifier = Modifier.padding(top = 12.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MatrixGreen,
                        disabledContentColor = TextSecondary
                    )
                ) {
                    Text("Jelaskan Hasil", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("nettacker", text))
}
