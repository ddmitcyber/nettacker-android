package com.nettacker.android.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nettacker.android.data.AppDatabase
import com.nettacker.android.data.AppSettings
import com.nettacker.android.data.ChatMessage
import com.nettacker.android.data.CommandRecord
import com.nettacker.android.data.ProviderPreset
import com.nettacker.android.data.ScanRecord
import com.nettacker.android.data.SettingsStore
import com.nettacker.android.engine.CommandValidator
import com.nettacker.android.engine.ModuleInfo
import com.nettacker.android.engine.PythonEngine
import com.nettacker.android.net.AiClient
import com.nettacker.android.net.AiError
import com.nettacker.android.net.AiPrompts
import com.nettacker.android.net.ChatTurn
import com.nettacker.android.net.TranslationResult
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatItem(
    val id: Long,
    val role: String,
    val content: String,
    val command: String? = null,
    val explanation: String? = null,
    val isError: Boolean = false,
    val pending: Boolean = false
)

data class ScanUiState(
    val running: Boolean = false,
    val lines: List<String> = emptyList(),
    val command: String = "",
    val resultSummary: String? = null,
    val error: String? = null,
    val events: Int = 0,
    val resultJson: String = "",
    val recordId: Long? = null
)

data class EngineState(
    val ready: Boolean = false,
    val preparing: Boolean = false,
    val error: String? = null,
    val nettackerVersion: String = "0.4.1",
    val moduleCount: Int = 0
)

data class UiMessage(val text: String, val isError: Boolean = false)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val db: AppDatabase = Room.databaseBuilder(app, AppDatabase::class.java, "nettacker.db")
        .fallbackToDestructiveMigration()
        .build()

    val settingsStore = SettingsStore(app)
    val settings: StateFlow<AppSettings> = settingsStore.state

    val ai: AiClient = AiClient()

    private val _engine = MutableStateFlow(EngineState())
    val engine: StateFlow<EngineState> = _engine.asStateFlow()

    private val _modules = MutableStateFlow<List<ModuleInfo>>(emptyList())
    val modules: StateFlow<List<ModuleInfo>> = _modules.asStateFlow()

    private val _scan = MutableStateFlow(ScanUiState())
    val scan: StateFlow<ScanUiState> = _scan.asStateFlow()

    private val _chat = MutableStateFlow<List<ChatItem>>(emptyList())
    val chat: StateFlow<List<ChatItem>> = _chat.asStateFlow()

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _toast = MutableStateFlow<UiMessage?>(null)
    val toast: StateFlow<UiMessage?> = _toast.asStateFlow()

    private val _splashProgress = MutableStateFlow(0f)
    val splashProgress: StateFlow<Float> = _splashProgress.asStateFlow()

    private val _splashReady = MutableStateFlow(false)
    val splashReady: StateFlow<Boolean> = _splashReady.asStateFlow()

    /** true bila scan diminta sebelum pengguna menerima peringatan izin. */
    private val _showDisclaimer = MutableStateFlow(false)
    val showDisclaimer: StateFlow<Boolean> = _showDisclaimer.asStateFlow()

    val history: StateFlow<List<ScanRecord>> = run {
        val flow = MutableStateFlow<List<ScanRecord>>(emptyList())
        viewModelScope.launch {
            db.scanDao().observeAll().collect { flow.value = it }
        }
        flow.asStateFlow()
    }

    val commandHistory: StateFlow<List<CommandRecord>> = run {
        val flow = MutableStateFlow<List<CommandRecord>>(emptyList())
        viewModelScope.launch {
            db.commandDao().observeAll().collect { flow.value = it }
        }
        flow.asStateFlow()
    }

    private var scanJob: Job? = null
    private var pendingRetry: Pair<String, Boolean>? = null
    private var chatSessionId: Long = System.currentTimeMillis()

    val knownModuleNames: Set<String>
        get() = _modules.value.map { it.name }.toSet()

    /** Dipanggil dari Splash: siapkan Python + manual + daftar modul di background. */
    fun prepareEngine() {
        if (_engine.value.preparing || _engine.value.ready) return
        _engine.update { it.copy(preparing = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _splashProgress.value = 0.15f
                val home = File(getApplication<Application>().filesDir, "nettacker_home")
                home.mkdirs()
                PythonEngine.configure(home.absolutePath).getOrThrow()
                _splashProgress.value = 0.45f
                val ver = PythonEngine.version().getOrNull() ?: "0.4.1"
                _splashProgress.value = 0.65f
                // Pastikan manual bisa dibaca dari aset (juga memanaskan cache)
                val manualLen = AiPrompts.manual(getApplication()).length
                _splashProgress.value = 0.8f
                val count = PythonEngine.moduleCount()
                val mods = PythonEngine.listModules().getOrDefault(emptyList())
                _modules.value = mods.sortedBy { it.name }
                _splashProgress.value = 1f
                _engine.value = EngineState(
                    ready = true,
                    preparing = false,
                    error = null,
                    nettackerVersion = ver,
                    moduleCount = count
                )
                if (manualLen <= 0) {
                    _toast.value = UiMessage("Manual AI kosong", true)
                }
            } catch (t: Throwable) {
                _engine.value = EngineState(
                    ready = false,
                    preparing = false,
                    error = "${t.javaClass.simpleName}: ${t.message}",
                    moduleCount = 0
                )
            } finally {
                _splashReady.value = true
            }
        }
    }

    fun clearToast() { _toast.value = null }
    fun showMessage(text: String, isError: Boolean = false) { _toast.value = UiMessage(text, isError) }

    // ---------------- AI TAB ----------------

    /** Terjemahkan bahasa alami -> perintah Nettacker (JSON). */
    fun translate(userText: String) {
        val text = userText.trim()
        if (text.isEmpty()) return
        val s = settings.value
        val ctx = getApplication<Application>()
        _aiBusy.value = true
        viewModelScope.launch {
            val userItem = ChatItem(id = System.nanoTime(), role = "user", content = text)
            _chat.update { it + userItem }
            val thinking = ChatItem(id = System.nanoTime() + 1, role = "assistant", content = "", pending = true)
            _chat.update { it + thinking }
            try {
                val system = AiPrompts.systemPrompt(ctx, s.aiLanguage, knownModuleNames.toList())
                val turns = listOf(ChatTurn("system", system), ChatTurn("user", text))
                val raw = ai.chat(s, turns, maxTokens = 3000, temperature = 0.0)
                val parsed = AiPrompts.parseTranslation(raw)
                _chat.update { list ->
                    list.filterNot { it.id == thinking.id } + if (parsed == null) {
                        ChatItem(
                            id = System.nanoTime(), role = "assistant",
                            content = "Balasan AI bukan JSON yang valid:\n${raw.take(500)}",
                            isError = true
                        )
                    } else {
                        ChatItem(
                            id = System.nanoTime(), role = "assistant",
                            content = parsed.explanation,
                            command = parsed.command,
                            explanation = parsed.explanation
                        )
                    }
                }
                persistChat(userItem)
            } catch (e: Throwable) {
                val msg = describeAiError(e)
                _chat.update { list ->
                    list.filterNot { it.id == thinking.id } + ChatItem(
                        id = System.nanoTime(), role = "assistant", content = msg, isError = true
                    )
                }
            } finally {
                _aiBusy.value = false
            }
        }
    }

    /**
     * Setelah scan selesai: kirim ringkasan event (bukan log mentah) ke AI untuk dijelaskan.
     * [summaryOverride] diisi ringkasan dari bridge; bila null, [jsonText] diringkas di sini.
     */
    fun explainScanResult(
        command: String,
        jsonText: String,
        events: Int,
        recordId: Long? = null,
        summaryOverride: String? = null
    ) {
        val s = settings.value
        _aiBusy.value = true
        viewModelScope.launch {
            val thinking = ChatItem(id = System.nanoTime(), role = "assistant", content = "", pending = true)
            _chat.update { it + thinking }
            try {
                val system = AiPrompts.explainSystemPrompt(s.aiLanguage)
                val summary = summaryOverride?.takeIf { it.isNotBlank() }
                    ?: AiPrompts.summarizeEvents(jsonText)
                val prompt = AiPrompts.explainPrompt(s.aiLanguage, command, summary, events)
                val turns = listOf(
                    ChatTurn("system", system),
                    ChatTurn("user", prompt)
                )
                val raw = ai.chat(
                    s, turns, maxTokens = 4000, temperature = 0.2, lowReasoning = true
                )
                val item = ChatItem(id = System.nanoTime(), role = "assistant", content = raw)
                _chat.update { list -> list.filterNot { it.id == thinking.id } + item }
                persistChat(item)
                if (recordId != null) {
                    db.scanDao().updateResult(recordId, raw, jsonText, events, "done", null)
                }
            } catch (e: Throwable) {
                val msg = describeAiError(e)
                _chat.update { list ->
                    list.filterNot { it.id == thinking.id } + ChatItem(
                        id = System.nanoTime(), role = "assistant", content = msg, isError = true
                    )
                }
                if (recordId != null) {
                    db.scanDao().updateResult(recordId, msg, jsonText, events, "done", null)
                }
            } finally {
                _aiBusy.value = false
            }
        }
    }

    /** Pertanyaan lanjutan di chat yang sama (dibatasi 10 pesan terakhir). */
    fun followUp(userText: String) {
        val text = userText.trim()
        if (text.isEmpty()) return
        val s = settings.value
        _aiBusy.value = true
        viewModelScope.launch {
            val userItem = ChatItem(id = System.nanoTime(), role = "user", content = text)
            _chat.update { it + userItem }
            val thinking = ChatItem(id = System.nanoTime() + 1, role = "assistant", content = "", pending = true)
            _chat.update { it + thinking }
            try {
                val system = AiPrompts.systemPrompt(getApplication(), s.aiLanguage, knownModuleNames.toList()) + "\n\n" + AiPrompts.followUpPrompt(s.aiLanguage)
                val recent = _chat.value.filter { !it.pending && it.role != "system" }
                    .takeLast(10)
                    .map { c -> ChatTurn(c.role, if (c.role == "assistant") (c.explanation ?: c.content) else c.content) }
                val turns = listOf(ChatTurn("system", system)) + recent
                val raw = ai.chat(s, turns, maxTokens = 3000, temperature = 0.3)
                _chat.update { list -> list.filterNot { it.id == thinking.id } + ChatItem(id = System.nanoTime(), role = "assistant", content = raw) }
                persistChat(userItem)
            } catch (e: Throwable) {
                _chat.update { list ->
                    list.filterNot { it.id == thinking.id } + ChatItem(
                        id = System.nanoTime(), role = "assistant", content = describeAiError(e), isError = true
                    )
                }
            } finally {
                _aiBusy.value = false
            }
        }
    }

    private suspend fun persistChat(item: ChatItem) {
        withContext(Dispatchers.IO) {
            runCatching {
                db.chatDao().insert(
                    ChatMessage(
                        sessionId = chatSessionId,
                        role = item.role,
                        content = if (item.role == "assistant") (item.explanation ?: item.content) else item.content,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun clearChat() {
        _chat.value = emptyList()
        chatSessionId = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) { runCatching { db.chatDao().deleteAll() } }
    }

    // ---------------- SCAN (manual / AI) ----------------

    /**
     * Validasi lalu jalankan scan. Berasal dari tab AI (withAiExplain=true)
     * atau tab Manual (false).
     */
    fun runScan(rawCommand: String, withAiExplain: Boolean) {
        if (_scan.value.running) { showMessage("Scan masih berjalan."); return }
        var cmd = rawCommand.trim()
        val removedAiOptions = mutableListOf<String>()
        if (withAiExplain) {
            // Perintah buatan AI: buang opsi yang tidak didukung, sisanya tetap dijalankan.
            val sanitized = CommandValidator.sanitizeAiCommand(cmd)
            cmd = sanitized.command
            removedAiOptions.addAll(sanitized.removed)
            if (removedAiOptions.isNotEmpty()) {
                showMessage("Opsi ${removedAiOptions.joinToString(", ")} dihapus (tidak didukung di aplikasi ini).")
            }
        }
        val result = CommandValidator.validate(cmd, knownModuleNames)
        when (result) {
            is CommandValidator.Result.Invalid -> {
                showMessage(result.reason, true)
                return
            }
            is CommandValidator.Result.Valid -> {
                if (!settings.value.disclaimerAccepted) {
                    pendingRetry = cmd to withAiExplain
                    _showDisclaimer.value = true
                    return
                }
                startValidatedScan(result, cmd, withAiExplain, removedAiOptions)
            }
        }
    }

    /** Pengguna menekan "Saya mengerti": simpan dan ulangi perintah terakhir. */
    fun acceptDisclaimerAndRetry() {
        acceptDisclaimer()
        _showDisclaimer.value = false
        pendingRetry?.let { (cmd, ai) -> runScan(cmd, ai) }
        pendingRetry = null
    }

    fun dismissDisclaimer() {
        _showDisclaimer.value = false
        pendingRetry = null
    }

    private fun startValidatedScan(
        valid: CommandValidator.Result.Valid,
        original: String,
        withAiExplain: Boolean,
        removedOptions: List<String> = emptyList()
    ) {
        val args = valid.parsed.args
        val outFile = File(getApplication<Application>().filesDir, "results/result_${System.currentTimeMillis()}.json")
        outFile.parentFile?.mkdirs()

        scanJob = viewModelScope.launch {
            val notices = removedOptions.map {
                "[peringatan] Opsi $it dihapus: tidak didukung di lingkungan aplikasi ini."
            }
            _scan.value = ScanUiState(running = true, lines = notices + "$ nettacker ${args.joinToString(" ")}", command = valid.normalizedCommand)
            val lines = mutableListOf<String>()
            lines.addAll(notices)
            lines.add("$ nettacker ${args.joinToString(" ")}")
            val outcome = PythonEngine.scan(args, outFile.absolutePath) { line ->
                synchronized(lines) {
                    if (lines.size < 6000) lines.add(line)
                }
                _scan.update { it.copy(lines = lines.toList()) }
            }
            _scan.update { it.copy(running = false) }

            val status = if (outcome.ok) "done" else "error"
            val recordId = db.scanDao().insert(
                ScanRecord(
                    timestamp = System.currentTimeMillis(),
                    target = valid.parsed.target,
                    command = valid.normalizedCommand,
                    modules = valid.parsed.modules.joinToString(",").ifEmpty { "(profile)" },
                    findings = outcome.events,
                    resultJson = "",
                    explanation = "",
                    status = status,
                    error = outcome.error
                )
            )

            if (!outcome.ok) {
                _scan.update { it.copy(error = outcome.error ?: "scan gagal", resultSummary = "Scan gagal: ${outcome.error}") }
                showMessage("Scan gagal: ${outcome.error}", true)
                return@launch
            }

            val (jsonText, events) = PythonEngine.readReport(outFile.absolutePath, 8000)
            val (eventSummary, _) = PythonEngine.summarizeReport(outFile.absolutePath, 4000)
            _scan.update { it.copy(events = events, resultSummary = "$events temuan • ${jsonText.length} karakter JSON", resultJson = jsonText, recordId = recordId) }

            db.scanDao().updateResult(recordId, "", jsonText, events, "done", null)

            if (withAiExplain) {
                if (settings.value.apiKey.isBlank()) {
                    _chat.update { it + ChatItem(
                        id = System.nanoTime(), role = "assistant",
                        content = "Scan selesai: $events temuan. Atur API key di Pengaturan agar hasil bisa dijelaskan AI.",
                        isError = false
                    ) }
                } else {
                    explainScanResult(
                        valid.normalizedCommand, jsonText, events, recordId,
                        summaryOverride = eventSummary
                    )
                }
            }
        }
    }

    fun stopScan() {
        viewModelScope.launch {
            PythonEngine.cancel()
            showMessage("Permintaan stop dikirim…")
        }
    }

    fun rememberCommand(cmd: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { db.commandDao().insert(CommandRecord(command = cmd, timestamp = System.currentTimeMillis())) }
        }
    }

    // ---------------- HISTORY ----------------

    fun deleteHistory(id: Long) { viewModelScope.launch(Dispatchers.IO) { db.scanDao().deleteById(id) } }
    fun deleteAllHistory() { viewModelScope.launch(Dispatchers.IO) { db.scanDao().deleteAll() } }
    suspend fun historyById(id: Long): ScanRecord? = db.scanDao().findById(id)

    // ---------------- SETTINGS ----------------

    fun updateSettings(transform: (AppSettings) -> AppSettings) = settingsStore.update(transform)
    fun setPreset(preset: ProviderPreset) = settingsStore.setPreset(preset)
    fun acceptDisclaimer() = settingsStore.setDisclaimerAccepted()

    fun deleteAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            db.scanDao().deleteAll()
            db.chatDao().deleteAll()
            db.commandDao().deleteAll()
            settingsStore.clearAll()
            _chat.value = emptyList()
            File(getApplication<Application>().filesDir, "nettacker_home").deleteRecursively()
            File(getApplication<Application>().filesDir, "results").deleteRecursively()
        }
    }

    // ---------------- AI helpers ----------------

    fun testConnection(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val r = ai.testConnection(settings.value)
            onDone(r)
        }
    }

    fun fetchModels(onDone: (Result<List<String>>) -> Unit) {
        viewModelScope.launch {
            val r = ai.fetchModels(settings.value)
            onDone(r)
        }
    }

    fun describeAiError(e: Throwable): String {
        fun code(e: AiError) = e.httpCode?.let { " (HTTP $it)" } ?: ""
        return when (e) {
            is AiError.Unauthorized -> "Autentikasi gagal${code(e)} — API key salah atau tidak diizinkan: ${e.message}"
            is AiError.NotFound -> "Tidak ditemukan${code(e)} — Base URL/model tidak ditemukan: ${e.message}"
            is AiError.RateLimited -> "Batas laju${code(e)} — terlalu banyak permintaan / kuota habis: ${e.message}"
            is AiError.TokenExhausted -> "Token habis${code(e)} — ${e.message}"
            is AiError.Timeout -> "Timeout — ${e.message}"
            is AiError.Offline -> "Offline — ${e.message}"
            is AiError.ServerError -> "Error server${code(e)} — ${e.message}"
            is AiError.BadRequest -> "Permintaan ditolak${code(e)} — ${e.message}"
            is AiError.Parse -> "Format respons tidak dikenal — ${e.message}"
            else -> "Gagal: ${e.javaClass.simpleName}: ${e.message}"
        }
    }
}
