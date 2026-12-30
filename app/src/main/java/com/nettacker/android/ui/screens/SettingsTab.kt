package com.nettacker.android.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nettacker.android.data.ProviderPreset
import com.nettacker.android.ui.AppViewModel
import com.nettacker.android.ui.theme.ErrorRed
import com.nettacker.android.ui.theme.MatrixGreen
import com.nettacker.android.ui.theme.MatrixGreenDim
import com.nettacker.android.ui.theme.SurfaceCard
import com.nettacker.android.ui.theme.TerminalBorder
import com.nettacker.android.ui.theme.TextPrimary
import com.nettacker.android.ui.theme.TextSecondary
import com.nettacker.android.ui.theme.WarnAmber

@Composable
fun SettingsTab(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateCompat()
    val engine by vm.engine.collectAsStateCompat()
    val context = LocalContext.current

    var showAbout by remember { mutableStateOf(false) }
    var showDeleteAll by remember { mutableStateOf(false) }

    // Field lokal yang disinkronkan dari settings tersimpan
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var model by remember(settings.model) { mutableStateOf(settings.model) }
    var keyVisible by rememberSaveable { mutableStateOf(false) }

    var presetMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }

    if (showAbout) {
        AboutScreen(
            engineVersion = engine.nettackerVersion,
            moduleCount = engine.moduleCount,
            onBack = { showAbout = false }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pengaturan", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showAbout = true }) {
                Icon(Icons.Default.Info, "Tentang", tint = MatrixGreen)
            }
        }

        // ---------- AI (BYOK) ----------
        SectionTitle("AI Provider (BYOK)")
        Text(
            "API key dienkripsi dengan Android Keystore dan hanya dikirim ke Base URL yang Anda pilih.",
            color = TextSecondary, fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))

        // Preset dropdown
        Box {
            OutlinedTextField(
                value = settings.preset.label,
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Provider", fontSize = 11.sp) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, tint = TextSecondary) },
                colors = tfColors()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { presetMenu = true }
            )
            DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }, containerColor = SurfaceCard) {
                ProviderPreset.entries.forEach { p ->
                    DropdownMenuItem(
                        text = { Text(p.label, color = if (p == settings.preset) MatrixGreen else TextPrimary) },
                        onClick = {
                            presetMenu = false
                            vm.setPreset(p)
                            if (p != ProviderPreset.CUSTOM) {
                                baseUrl = p.baseUrl
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = baseUrl,
            onValueChange = {
                baseUrl = it
                vm.updateSettings { s -> s.copy(baseUrl = it) }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Base URL", fontSize = 11.sp) },
            placeholder = { Text("https://…/v1", fontSize = 12.sp, color = TextSecondary) },
            singleLine = true,
            colors = tfColors()
        )
        if (baseUrl.contains("{ACCOUNT_ID}")) {
            Text(
                "Ganti {ACCOUNT_ID} dengan Account ID Cloudflare Anda.",
                color = WarnAmber, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = {
                apiKey = it
                vm.updateSettings { s -> s.copy(apiKey = it) }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API Key", fontSize = 11.sp) },
            singleLine = true,
            visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { keyVisible = !keyVisible }) {
                    Icon(
                        if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        if (keyVisible) "Sembunyikan" else "Tampilkan",
                        tint = TextSecondary
                    )
                }
            },
            colors = tfColors()
        )

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    fetching = true
                    fetchError = null
                    vm.fetchModels { r ->
                        fetching = false
                        r.onSuccess { list ->
                            fetchedModels = list
                            modelMenu = true
                            if (list.isEmpty()) fetchError = "Daftar model kosong."
                        }.onFailure { e ->
                            fetchError = vm.describeAiError(e)
                        }
                    }
                },
                enabled = !fetching,
                colors = ButtonDefaults.buttonColors(containerColor = MatrixGreen, contentColor = Color.Black)
            ) {
                if (fetching) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color.Black, strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text("Fetch Model", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    testing = true
                    testResult = null
                    vm.testConnection { r ->
                        testing = false
                        r.onSuccess { msg ->
                            testOk = true
                            testResult = "Koneksi OK: $msg"
                        }.onFailure { e ->
                            testOk = false
                            testResult = vm.describeAiError(e)
                        }
                    }
                },
                enabled = !testing,
                border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder)
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = MatrixGreen, strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text("Tes Koneksi", color = MatrixGreen, fontSize = 12.sp)
            }
        }
        if (fetchError != null) {
            Text(fetchError!!, color = ErrorRed, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (testResult != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Icon(
                    if (testOk) Icons.Default.Check else Icons.Default.Close,
                    null,
                    tint = if (testOk) MatrixGreen else ErrorRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(testResult!!, color = if (testOk) MatrixGreen else ErrorRed, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(8.dp))
        Box {
            OutlinedTextField(
                value = model,
                onValueChange = {
                    model = it
                    vm.updateSettings { s -> s.copy(model = it) }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Model", fontSize = 11.sp) },
                placeholder = { Text("bisa diketik manual", fontSize = 12.sp, color = TextSecondary) },
                singleLine = true,
                colors = tfColors()
            )
            // Panah dropdown untuk daftar model hasil fetch
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = fetchedModels.isNotEmpty()) { modelMenu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.ArrowDropDown, "Pilih model", tint = if (fetchedModels.isNotEmpty()) MatrixGreen else TextSecondary)
            }
            DropdownMenu(
                expanded = modelMenu,
                onDismissRequest = { modelMenu = false },
                containerColor = SurfaceCard,
                modifier = Modifier.heightIn(max = 360.dp)
            ) {
                OutlinedTextField(
                    value = modelSearch,
                    onValueChange = { modelSearch = it },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth(),
                    placeholder = { Text("Cari model…", fontSize = 12.sp, color = TextSecondary) },
                    singleLine = true,
                    colors = tfColors()
                )
                val filtered = fetchedModels.filter { it.contains(modelSearch, ignoreCase = true) }
                if (filtered.isEmpty()) {
                    DropdownMenuItem(text = { Text("Tidak ada hasil", color = TextSecondary, fontSize = 12.sp) }, onClick = {})
                }
                filtered.take(200).forEach { id ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                id,
                                color = if (id == model) MatrixGreen else TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        onClick = {
                            model = id
                            vm.updateSettings { s -> s.copy(model = id) }
                            modelMenu = false
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("Scan")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = settings.defaultThreads.toString(),
                onValueChange = { v ->
                    val n = v.filter { it.isDigit() }.take(2).toIntOrNull()
                    if (n != null && n in 1..10) vm.updateSettings { s -> s.copy(defaultThreads = n) }
                    else if (v.isBlank()) vm.updateSettings { s -> s.copy(defaultThreads = 1) }
                },
                modifier = Modifier.weight(1f),
                label = { Text("Threads default (1–10)", fontSize = 11.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = tfColors()
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = settings.scanTimeoutSeconds.toString(),
                onValueChange = { v ->
                    val n = v.filter { it.isDigit() }.take(4).toIntOrNull()
                    if (n != null && n in 1..600) vm.updateSettings { s -> s.copy(scanTimeoutSeconds = n) }
                },
                modifier = Modifier.weight(1f),
                label = { Text("Timeout (detik)", fontSize = 11.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = tfColors()
            )
        }
        Spacer(Modifier.height(12.dp))
        SectionTitle("Bahasa Penjelasan AI")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LangChip("Indonesia", settings.aiLanguage == "id") { vm.updateSettings { s -> s.copy(aiLanguage = "id") } }
            LangChip("English", settings.aiLanguage == "en") { vm.updateSettings { s -> s.copy(aiLanguage = "en") } }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Data")
        OutlinedButton(
            onClick = { showDeleteAll = true },
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, ErrorRed)
        ) {
            Text("Hapus Semua Data", color = ErrorRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "Menghapus riwayat scan, chat, riwayat perintah, API key, dan file hasil.",
            color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { showAbout = true },
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder)
        ) {
            Icon(Icons.Default.Info, null, tint = MatrixGreen, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tentang Aplikasi", color = MatrixGreen, fontSize = 13.sp)
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showDeleteAll) {
        AlertDialog(
            onDismissRequest = { showDeleteAll = false },
            containerColor = SurfaceCard,
            title = { Text("Hapus semua data?", color = TextPrimary) },
            text = { Text("Semua riwayat scan, chat, perintah, dan API key akan dihapus. Tindakan ini tidak bisa dibatalkan.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAll = false
                    vm.deleteAllData()
                    apiKey = ""
                    model = ""
                    vm.showMessage("Semua data dihapus")
                }) { Text("Hapus", color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { showDeleteAll = false }) { Text("Batal", color = TextSecondary) } }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = MatrixGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
}

@Composable
private fun LangChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MatrixGreenDim else SurfaceCard)
            .border(1.dp, if (selected) MatrixGreen else TerminalBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Color.White else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AboutScreen(engineVersion: String, moduleCount: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = MatrixGreen) }
            Text("Tentang", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceCard)
                .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
                .padding(14.dp)
        ) {
            Text("Nettacker Android", color = MatrixGreen, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text("OWASP Nettacker for Android", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            AboutLine("Versi aplikasi", appVersion)
            AboutLine("Versi Nettacker", engineVersion)
            AboutLine("Modul tersedia", if (moduleCount > 0) moduleCount.toString() else "-")
            AboutLine("Lisensi", "Apache License 2.0")
            Spacer(Modifier.height(10.dp))
            Text(
                "Aplikasi ini adalah antarmuka Android untuk OWASP Nettacker, sebuah framework otomatis untuk information gathering dan vulnerability scanning. Seluruh modul scan dijalankan oleh OWASP Nettacker (Python) di perangkat Anda.",
                color = TextPrimary, fontSize = 12.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "OWASP Nettacker © OWASP Foundation dan kontributor, dilisensikan di bawah Apache License 2.0.",
                color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "https://github.com/OWASP/Nettacker",
                color = MatrixGreen, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/OWASP/Nettacker")))
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Gunakan hanya pada target milik Anda sendiri atau yang Anda memiliki izin tertulis.",
                color = WarnAmber, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(130.dp))
        Text(value, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
