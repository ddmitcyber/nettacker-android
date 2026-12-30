package com.nettacker.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nettacker.android.data.ScanRecord
import com.nettacker.android.ui.AppViewModel
import com.nettacker.android.ui.theme.ErrorRed
import com.nettacker.android.ui.theme.MatrixGreen
import com.nettacker.android.ui.theme.MatrixGreenDim
import com.nettacker.android.ui.theme.SurfaceCard
import com.nettacker.android.ui.theme.TerminalBorder
import com.nettacker.android.ui.theme.TextPrimary
import com.nettacker.android.ui.theme.TextSecondary
import com.nettacker.android.ui.theme.WarnAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTime(ts: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(ts))

@Composable
fun HistoryTab(vm: AppViewModel) {
    val history by vm.history.collectAsStateCompat()
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    val selected = selectedId?.let { id -> history.firstOrNull { it.id == id } }
    if (selected != null) {
        HistoryDetail(vm, selected, onBack = { selectedId = null })
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Riwayat Scan", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${history.size} scan tersimpan", color = TextSecondary, fontSize = 11.sp)
            }
            IconButton(onClick = { confirmDeleteAll = true }, enabled = history.isNotEmpty()) {
                Icon(Icons.Default.DeleteSweep, "Hapus semua", tint = if (history.isNotEmpty()) ErrorRed else TextSecondary)
            }
        }

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Belum ada riwayat scan.", color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(history, key = { it.id }) { rec ->
                    HistoryRow(rec, onClick = { selectedId = rec.id }, onDelete = { vm.deleteHistory(rec.id) })
                }
            }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            containerColor = SurfaceCard,
            title = { Text("Hapus semua riwayat?", color = TextPrimary) },
            text = { Text("Semua catatan scan akan dihapus permanen.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { vm.deleteAllHistory(); confirmDeleteAll = false }) {
                    Text("Hapus", color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text("Batal", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun HistoryRow(rec: ScanRecord, onClick: () -> Unit, onDelete: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceCard)
            .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(rec.timestamp), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
            val statusColor = if (rec.status == "error") ErrorRed else MatrixGreen
            Text(rec.status.uppercase(), color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDelete, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Icons.Default.Delete, "Hapus", tint = TextSecondary)
            }
        }
        Text("Target: ${rec.target}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "$ ${rec.command}",
            color = MatrixGreen, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Temuan: ${rec.findings}  •  Modul: ${rec.modules}",
            color = if (rec.findings > 0) WarnAmber else TextSecondary, fontSize = 11.sp
        )
        if (!rec.error.isNullOrBlank()) {
            Text("Error: ${rec.error}", color = ErrorRed, fontSize = 11.sp, maxLines = 2)
        }
    }
}

@Composable
private fun HistoryDetail(vm: AppViewModel, rec: ScanRecord, onBack: () -> Unit) {
    var explainBusy by remember { mutableStateOf(false) }
    var explainError by remember { mutableStateOf<String?>(null) }
    var explanation by remember(rec.id) { mutableStateOf(rec.explanation) }
    var jsonText by remember(rec.id) { mutableStateOf(rec.resultJson) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = MatrixGreen)
            }
            Text("Detail Scan", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceCard)
                .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            InfoLine("Waktu", formatTime(rec.timestamp))
            InfoLine("Target", rec.target)
            InfoLine("Modul", rec.modules)
            InfoLine("Temuan", rec.findings.toString())
            InfoLine("Status", rec.status)
            if (!rec.error.isNullOrBlank()) InfoLine("Error", rec.error, ErrorRed)
            Spacer(Modifier.height(6.dp))
            Text("Perintah", color = TextSecondary, fontSize = 11.sp)
            Text("$ ${rec.command}", color = MatrixGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Penjelasan AI", color = MatrixGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(
                onClick = {
                    explainBusy = true
                    explainError = null
                    vm.explainScanResult(rec.command, rec.resultJson.ifBlank { "(tidak ada JSON)" }, rec.findings, rec.id)
                },
                enabled = !explainBusy
            ) {
                Text(if (explanation.isBlank()) "Minta AI jelaskan" else "Jelaskan ulang", color = MatrixGreen, fontSize = 12.sp)
            }
        }
        Text(
            text = if (explanation.isBlank()) "(belum ada penjelasan AI)" else explanation,
            color = if (explanation.isBlank()) TextSecondary else TextPrimary,
            fontSize = 13.sp, lineHeight = 19.sp
        )
        if (explainError != null) {
            Text(explainError!!, color = ErrorRed, fontSize = 11.sp)
        }

        Spacer(Modifier.height(10.dp))
        Text("Hasil JSON (maks 8000 karakter)", color = MatrixGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black)
                .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            Text(
                text = jsonText.ifBlank { "(kosong)" },
                color = Color(0xFF7CF89A), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    // Refresh penjelasan ketika scan record berubah (AI selesai)
    LaunchedEffect(rec.explanation) {
        if (rec.explanation.isNotBlank()) {
            explanation = rec.explanation
            explainBusy = false
        }
        if (rec.resultJson.isNotBlank()) jsonText = rec.resultJson
    }
}

@Composable
private fun InfoLine(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(72.dp))
        Text(value, color = valueColor, fontSize = 12.sp, modifier = Modifier.weight(1f))
    }
}
