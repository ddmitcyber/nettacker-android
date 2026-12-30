package com.nettacker.android.net

import com.nettacker.android.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Jenis error yang dibedakan sesuai spesifikasi. */
sealed class AiError(message: String, val httpCode: Int? = null) : Exception(message) {
    class Unauthorized(message: String, httpCode: Int? = null) : AiError(message, httpCode)   // 401/403
    class NotFound(message: String, httpCode: Int? = null) : AiError(message, httpCode)       // 404
    class RateLimited(message: String, httpCode: Int? = null) : AiError(message, httpCode)    // 429
    class TokenExhausted(message: String, httpCode: Int? = null) : AiError(message, httpCode) // finish_reason=length / context penuh
    class Timeout(message: String) : AiError(message)
    class Offline(message: String) : AiError(message)
    class BadRequest(message: String, httpCode: Int? = null) : AiError(message, httpCode)     // 400 / lain
    class ServerError(message: String, httpCode: Int? = null) : AiError(message, httpCode)    // 5xx
    class Parse(message: String) : AiError(message)
}

data class ChatTurn(val role: String, val content: String)

class AiClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    private fun baseUrl(s: AppSettings): String = s.baseUrl.trimEnd('/')

    /** GET {Base URL}/models -> daftar id model. */
    suspend fun fetchModels(settings: AppSettings): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            if (settings.apiKey.isBlank()) throw AiError.Unauthorized("API key kosong.")
            if (settings.baseUrl.isBlank()) throw AiError.NotFound("Base URL kosong.")
            val req = Request.Builder()
                .url("${baseUrl(settings)}/models")
                .header("Authorization", "Bearer ${settings.apiKey}")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw mapHttpError(resp.code, body)
                val root = json.parseToJsonElement(body).jsonObject
                val data = root["data"]?.jsonArray ?: JsonArray(emptyList())
                val ids = data.mapNotNull { el ->
                    (el as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull
                }.distinct().sorted()
                Result.success(ids)
            }
        } catch (e: AiError) {
            Result.failure(e)
        } catch (e: Throwable) {
            Result.failure(mapThrowable(e))
        }
    }

    /** Satu permintaan chat kecil untuk tombol Tes Koneksi. */
    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        try {
            val content = chat(settings, listOf(ChatTurn("user", "Reply with the single word: OK")), maxTokens = 16)
            Result.success(content.trim().ifEmpty { "(respons kosong)" })
        } catch (e: Throwable) {
            Result.failure(if (e is AiError) e else mapThrowable(e))
        }
    }

    /** Chat completion standar (OpenAI-compatible). */
    suspend fun chat(
        settings: AppSettings,
        messages: List<ChatTurn>,
        maxTokens: Int = 1500,
        temperature: Double = 0.1,
        lowReasoning: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        try {
            if (settings.apiKey.isBlank()) throw AiError.Unauthorized("API key belum diisi di Pengaturan.")
            if (settings.baseUrl.isBlank()) throw AiError.NotFound("Base URL belum diisi di Pengaturan.")
            if (settings.model.isBlank()) throw AiError.NotFound("Model belum dipilih di Pengaturan.")

            try {
                requestChat(settings, messages, maxTokens, temperature, lowReasoning)
            } catch (e: AiError.BadRequest) {
                // Sebagian provider menolak parameter reasoning yang tidak dikenalnya:
                // coba sekali lagi tanpa parameter itu.
                if (lowReasoning && e.httpCode == 400) {
                    requestChat(settings, messages, maxTokens, temperature, false)
                } else {
                    throw e
                }
            }
        } catch (e: AiError) {
            throw e
        } catch (e: Throwable) {
            throw mapThrowable(e)
        }
    }

    private fun buildPayload(
        settings: AppSettings,
        messages: List<ChatTurn>,
        maxTokens: Int,
        temperature: Double,
        lowReasoning: Boolean
    ): String {
        val url = baseUrl(settings).lowercase()
        return buildJsonObject {
            put("model", JsonPrimitive(settings.model))
            put("temperature", JsonPrimitive(temperature))
            put("max_tokens", JsonPrimitive(maxTokens))
            put("messages", buildJsonArray {
                messages.forEach { m ->
                    add(buildJsonObject {
                        put("role", JsonPrimitive(m.role))
                        put("content", JsonPrimitive(m.content))
                    })
                }
            })
            if (lowReasoning) {
                when {
                    url.contains("openrouter") -> put("reasoning", buildJsonObject {
                        put("effort", JsonPrimitive("minimal"))
                        put("exclude", JsonPrimitive(true))
                    })
                    url.contains("nvidia") -> put("chat_template_kwargs", buildJsonObject {
                        put("thinking", JsonPrimitive(false))
                    })
                    url.contains("cloudflare") -> put("chat_template_kwargs", buildJsonObject {
                        put("thinking", JsonPrimitive(false))
                    })
                    else -> put("reasoning_effort", JsonPrimitive("low"))
                }
            }
        }.toString()
    }

    private fun requestChat(
        settings: AppSettings,
        messages: List<ChatTurn>,
        maxTokens: Int,
        temperature: Double,
        lowReasoning: Boolean
    ): String {
        val payload = buildPayload(settings, messages, maxTokens, temperature, lowReasoning)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/chat/completions")
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw mapHttpError(resp.code, body)
            val root = json.parseToJsonElement(body).jsonObject
            val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: throw AiError.Parse("Respons tidak berisi choices.")
            val msg = choice["message"]?.jsonObject
            val content = msg?.get("content")?.jsonPrimitive?.contentOrNull
                ?: choice["text"]?.jsonPrimitive?.contentOrNull
                ?: throw AiError.Parse("Respons tidak berisi konten.")
            val finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
            if (finishReason == "length") {
                // Jangan pernah pakai perintah yang terpotong: lebih baik gagal jelas.
                throw AiError.TokenExhausted(
                    "Respons AI terpotong karena batas token (finish_reason=length). " +
                        "Coba lagi atau gunakan model dengan batas output lebih besar."
                )
            }
            return content
        }
    }

    private fun mapHttpError(code: Int, body: String): AiError {
        val snippet = body.take(300).replace("\n", " ")
        val lower = body.lowercase()
        val tokenHints = listOf(
            "context_length_exceeded", "maximum context length", "too many tokens",
            "token limit", "max_tokens"
        )
        return when {
            code == 401 || code == 403 ->
                AiError.Unauthorized("API key salah atau tidak diizinkan. $snippet", code)
            code == 404 ->
                AiError.NotFound("Base URL atau model tidak ditemukan. $snippet", code)
            code == 429 ->
                AiError.RateLimited("Batas laju / kuota provider terlampaui. $snippet", code)
            code == 413 || (code == 400 && tokenHints.any { lower.contains(it) }) ->
                AiError.TokenExhausted("Permintaan melebihi batas token provider. $snippet", code)
            code == 400 ->
                AiError.BadRequest("Permintaan ditolak provider. $snippet", code)
            code in 500..599 ->
                AiError.ServerError("Server provider bermasalah. $snippet", code)
            else -> AiError.BadRequest("Permintaan gagal. $snippet", code)
        }
    }

    private fun mapThrowable(t: Throwable): AiError = when (t) {
        is SocketTimeoutException -> AiError.Timeout("Timeout: server tidak merespons.")
        is UnknownHostException -> AiError.Offline("Offline / host tidak dapat dijangkau.")
        is IOException -> {
            val m = t.message.orEmpty()
            if (m.contains("timeout", true)) AiError.Timeout("Timeout: $m")
            else if (m.contains("Unable to resolve host", true) || m.contains("no route", true) || m.contains("network", true))
                AiError.Offline("Offline / jaringan tidak tersedia: $m")
            else AiError.BadRequest("Kesalahan jaringan: $m")
        }
        is AiError -> t
        else -> AiError.BadRequest("${t.javaClass.simpleName}: ${t.message}")
    }
}
