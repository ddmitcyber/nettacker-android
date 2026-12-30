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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.nettacker.android.engine.CommandValidator
import com.nettacker.android.ui.AppViewModel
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
fun ManualTab(vm: AppViewModel) {
    var subTab by rememberSaveable { mutableStateOf(0) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Text(
            "Manual",
            color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        TabRow(
            selectedTabIndex = subTab,
            containerColor = Color.Transparent,
            contentColor = MatrixGreen,
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 },
                text = { Text("Form Scan", fontSize = 13.sp) })
            Tab(selected = subTab == 1, onClick = { subTab = 1 },
                text = { Text("Terminal Bebas", fontSize = 13.sp) })
        }
        if (subTab == 0) ScanForm(vm) else FreeTerminal(vm)
    }
}

@Composable
private fun ScanForm(vm: AppViewModel) {
    val modules by vm.modules.collectAsStateCompat()
    val scan by vm.scan.collectAsStateCompat()
    val ctx = LocalContext.current

    var target by rememberSaveable { mutableStateOf("") }
    var threads by rememberSaveable { mutableStateOf("5") }
    var timeout by rememberSaveable { mutableStateOf("10") }
    var search by rememberSaveable { mutableStateOf("") }
    var modulesVisible by rememberSaveable { mutableStateOf(true) }
    val selected = remember { mutableStateListOf<String>() }

    val filtered = remember(modules, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) modules else modules.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }

    val t = threads.toIntOrNull()?.coerceIn(1, 10) ?: 5
    val to = timeout.toIntOrNull()?.coerceAtLeast(1) ?: 10
    val mods = selected.joinToString(",")
    val cmd = if (target.isBlank() || mods.isEmpty()) "" else
        "nettacker -i $target -m $mods -t $t -T $to"

    fun startScan(c: String) {
        // Sembunyikan daftar modul dulu supaya kartu terminal & log langsung terlihat.
        modulesVisible = false
        vm.rememberCommand(c)
        vm.runScan(c, withAiExplain = false)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = target,
                onValueChange = { target = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Target (IP / domain / URL)", fontSize = 11.sp) },
                singleLine = true,
                colors = tfColors(),
                textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 13.sp)
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = threads,
                    onValueChange = { threads = it.filter { c -> c.isDigit() }.take(2) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Thread (1-10)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = tfColors(),
                    textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 13.sp)
                )
                OutlinedTextField(
                    value = timeout,
                    onValueChange = { timeout = it.filter { c -> c.isDigit() }.take(3) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Timeout (detik)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = tfColors(),
                    textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 13.sp)
                )
            }
        }
        item {
            Button(
                onClick = { startScan(cmd) },
                enabled = cmd.isNotBlank() && !scan.running,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MatrixGreen, contentColor = Color.Black)
            ) {
                Text(if (scan.running) "Scan berjalan…" else "Scan", fontWeight = FontWeight.Bold)
            }
        }
        item {
            TerminalCard(
                command = cmd,
                running = scan.running,
                onRun = { startScan(cmd) },
                onCopy = { copyToClipboard(ctx, cmd); vm.showMessage("Disalin") },
                onStop = { vm.stopScan() },
                hint = "Perintah dibentuk dari form lalu divalidasi aturan Kotlin."
            )
        }
        if (scan.lines.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceCard)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    LogHeaderRow(
                        title = if (scan.running) "LOG • berjalan" else "LOG • selesai",
                        running = scan.running,
                        summary = scan.resultSummary,
                        onSave = {
                            val r = LogExport.saveAndShare(
                                ctx,
                                command = scan.command.ifBlank { cmd },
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
                    TerminalLog(lines = scan.lines, maxHeight = 300)
                    if (scan.error != null) {
                        Text("Error: ${scan.error}", color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Modul (${selected.size} dipilih dari ${modules.size})",
                    color = MatrixGreenDim, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (modulesVisible) "Sembunyikan modul" else "Tampilkan modul",
                    color = MatrixGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, TerminalBorder, RoundedCornerShape(6.dp))
                        .clickable { modulesVisible = !modulesVisible }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (modulesVisible) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Cari modul…", fontSize = 12.sp) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = TextSecondary) },
                        colors = tfColors(),
                        textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 13.sp)
                    )
                }
            }
            item {
                // Catatan modul raw socket
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1A08))
                        .border(1.dp, Color(0xFF5A4A10), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        "Modul raw socket (icmp_scan) tidak ditawarkan: butuh akses root/raw socket yang tidak tersedia di Android tanpa root.",
                        color = Color(0xFFFFD27A), fontSize = 11.sp
                    )
                }
            }
            items(filtered, key = { it.name }) { m ->
                val checked = m.name in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (checked) Color(0xFF10261A) else SurfaceCard)
                        .clickable {
                            if (checked) selected.remove(m.name) else selected.add(m.name)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { if (it) selected.add(m.name) else selected.remove(m.name) },
                        colors = CheckboxDefaults.colors(checkedColor = MatrixGreen, uncheckedColor = TextSecondary)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.name, color = MatrixGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        if (m.description.isNotBlank()) {
                            Text(m.description, color = TextSecondary, fontSize = 10.sp, maxLines = 2)
                        }
                    }
                    if (m.severity.isNotBlank()) {
                        Text("S${m.severity}", color = MatrixGreenDim, fontSize = 10.sp)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun FreeTerminal(vm: AppViewModel) {
    val scan by vm.scan.collectAsStateCompat()
    val history by vm.commandHistory.collectAsStateCompat()
    val ctx = LocalContext.current
    var command by rememberSaveable { mutableStateOf("nettacker -i 127.0.0.1 -m port_scan -t 5 -T 5") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it; validationError = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Perintah Nettacker", fontSize = 11.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MatrixGreen
                ),
                colors = tfColors(),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    validateAndRun(vm, command) { validationError = it }
                })
            )
        }
        item {
            val check = remember(command, vm.knownModuleNames) {
                CommandValidator.validate(command, vm.knownModuleNames)
            }
            when (check) {
                is CommandValidator.Result.Valid -> {
                    Text("Perintah valid: ${check.normalizedCommand}", color = MatrixGreenDim, fontSize = 11.sp)
                }
                is CommandValidator.Result.Invalid -> {
                    Text("Tidak valid: ${check.reason}", color = ErrorRed, fontSize = 11.sp)
                }
            }
            if (validationError != null) {
                Text(validationError!!, color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item {
            TerminalCard(
                command = command,
                running = scan.running,
                onRun = { validateAndRun(vm, command) { validationError = it } },
                onCopy = { copyToClipboard(ctx, command); vm.showMessage("Disalin") },
                onStop = { vm.stopScan() },
                hint = "Validasi sama persis dengan perintah AI (allowlist flag, modul asli, tanpa karakter shell)."
            )
        }
        if (scan.lines.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceCard)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    LogHeaderRow(
                        title = if (scan.running) "LOG • berjalan" else "LOG • selesai",
                        running = scan.running,
                        summary = scan.resultSummary,
                        onSave = {
                            val r = LogExport.saveAndShare(
                                ctx,
                                command = scan.command.ifBlank { command },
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
                    TerminalLog(lines = scan.lines, maxHeight = 320)
                    if (scan.error != null) {
                        Text("Error: ${scan.error}", color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        item {
            Text("Riwayat perintah", color = MatrixGreenDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (history.isEmpty()) {
            item { Text("Belum ada perintah.", color = TextSecondary, fontSize = 11.sp) }
        }
        items(history, key = { it.id }) { rec ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceCard)
                    .clickable { command = rec.command }
                    .padding(8.dp)
            ) {
                Text(rec.command, color = MatrixGreen, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun validateAndRun(vm: AppViewModel, cmd: String, onInvalid: (String) -> Unit) {
    when (val r = CommandValidator.validate(cmd, vm.knownModuleNames)) {
        is CommandValidator.Result.Invalid -> onInvalid(r.reason)
        is CommandValidator.Result.Valid -> {
            vm.rememberCommand(r.normalizedCommand)
            vm.runScan(r.normalizedCommand, withAiExplain = false)
        }
    }
}

@Composable
fun tfColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MatrixGreen,
    unfocusedBorderColor = TerminalBorder,
    focusedLabelColor = MatrixGreen,
    unfocusedLabelColor = TextSecondary,
    cursorColor = MatrixGreen,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary
)
