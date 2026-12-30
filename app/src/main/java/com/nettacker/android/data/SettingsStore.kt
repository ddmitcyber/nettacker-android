package com.nettacker.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ProviderPreset(val label: String, val baseUrl: String) {
    NVIDIA_NIM("NVIDIA NIM", "https://integrate.api.nvidia.com/v1"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1"),
    CLOUDFLARE("Cloudflare", "https://api.cloudflare.com/client/v4/accounts/{ACCOUNT_ID}/ai/v1"),
    GROQ("Groq", "https://api.groq.com/openai/v1"),
    CUSTOM("Kustom", "")
}

data class AppSettings(
    val preset: ProviderPreset = ProviderPreset.NVIDIA_NIM,
    val baseUrl: String = ProviderPreset.NVIDIA_NIM.baseUrl,
    val apiKey: String = "",
    val model: String = "",
    val defaultThreads: Int = 5,
    val scanTimeoutSeconds: Int = 10,
    val aiLanguage: String = "id", // id | en
    val disclaimerAccepted: Boolean = false
)

/**
 * Pengaturan aplikasi. API key disimpan di EncryptedSharedPreferences
 * (AES256-GCM, kunci di Android Keystore) dan tidak pernah di-log.
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun createEncryptedPrefs(ctx: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                "nettacker_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (t: Throwable) {
            // Fallback bila keystore bermasalah (mis. emulator tanpa lock screen).
            ctx.getSharedPreferences("nettacker_plain_prefs", Context.MODE_PRIVATE)
        }
    }

    private fun load(): AppSettings {
        val presetName = prefs.getString(KEY_PRESET, ProviderPreset.NVIDIA_NIM.name) ?: ProviderPreset.NVIDIA_NIM.name
        val preset = runCatching { ProviderPreset.valueOf(presetName) }.getOrDefault(ProviderPreset.NVIDIA_NIM)
        return AppSettings(
            preset = preset,
            baseUrl = prefs.getString(KEY_BASE_URL, preset.baseUrl) ?: preset.baseUrl,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            model = prefs.getString(KEY_MODEL, "") ?: "",
            defaultThreads = prefs.getInt(KEY_THREADS, 5).coerceIn(1, 10),
            scanTimeoutSeconds = prefs.getInt(KEY_TIMEOUT, 10).coerceIn(1, 120),
            aiLanguage = prefs.getString(KEY_LANG, "id") ?: "id",
            disclaimerAccepted = prefs.getBoolean(KEY_DISCLAIMER, false)
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putString(KEY_PRESET, s.preset.name)
            .putString(KEY_BASE_URL, s.baseUrl)
            .putString(KEY_API_KEY, s.apiKey)
            .putString(KEY_MODEL, s.model)
            .putInt(KEY_THREADS, s.defaultThreads.coerceIn(1, 10))
            .putInt(KEY_TIMEOUT, s.scanTimeoutSeconds.coerceIn(1, 120))
            .putString(KEY_LANG, s.aiLanguage)
            .putBoolean(KEY_DISCLAIMER, s.disclaimerAccepted)
            .apply()
        _state.value = s
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        save(transform(_state.value))
    }

    fun setPreset(preset: ProviderPreset) {
        update { it.copy(preset = preset, baseUrl = preset.baseUrl) }
    }

    fun setDisclaimerAccepted() = update { it.copy(disclaimerAccepted = true) }

    fun clearAll() {
        prefs.edit().clear().apply()
        _state.value = AppSettings()
    }

    companion object {
        private const val KEY_PRESET = "preset"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_THREADS = "threads"
        private const val KEY_TIMEOUT = "timeout"
        private const val KEY_LANG = "ai_lang"
        private const val KEY_DISCLAIMER = "disclaimer_accepted"
    }
}
