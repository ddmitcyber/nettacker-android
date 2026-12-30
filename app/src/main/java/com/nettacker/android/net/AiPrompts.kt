package com.nettacker.android.net

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** Hasil terjemahan AI: command bisa null (minta klarifikasi). */
data class TranslationResult(
    val command: String?,
    val explanation: String,
    val target: String?
)

object AiPrompts {

    @Volatile
    private var manualCache: String? = null

    fun manual(ctx: Context): String {
        manualCache?.let { return it }
        val text = ctx.assets.open("nettacker_manual.txt").bufferedReader().use { it.readText() }
        manualCache = text
        return text
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Nama modul dari bagian == MODUL == di manual (fallback bila daftar runtime kosong). */
    fun moduleNamesFromManual(manual: String): List<String> {
        val start = manual.indexOf("== MODUL")
        if (start < 0) return emptyList()
        val section = manual.substring(start).substringAfter('\n').substringBefore("== CONTOH")
        return section.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf(" : ")
                if (idx <= 0) null else line.substring(0, idx).trim()
            }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .toList()
    }

    data class ModuleGroups(val vuln: List<String>, val scan: List<String>, val brute: List<String>)

    /** Kelompokkan nama modul asli berdasarkan akhiran kategori; modul raw socket dibuang. */
    fun groupModules(names: List<String>): ModuleGroups {
        val usable = names
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in com.nettacker.android.engine.CommandValidator.RAW_SOCKET_MODULES }
            .distinct()
            .sorted()
        return ModuleGroups(
            vuln = usable.filter { it.endsWith("_vuln") },
            scan = usable.filter { it.endsWith("_scan") },
            brute = usable.filter { it.endsWith("_brute") }
        )
    }

    /** System prompt: manual Nettacker + daftar modul asli + instruksi ketat. */
    fun systemPrompt(ctx: Context, language: String, modules: List<String> = emptyList()): String {
        return buildSystemPrompt(manual(ctx), language, modules)
    }

    /** Versi murni (tanpa Android) dari systemPrompt, supaya bisa diuji di JVM. */
    fun buildSystemPrompt(manual: String, language: String, modules: List<String>): String {
        val langLine = if (language == "en") {
            "Write the \"explanation\" field in English."
        } else {
            "Tulis field \"explanation\" dalam bahasa Indonesia."
        }
        val names = modules.filter { it.isNotBlank() }.ifEmpty { moduleNamesFromManual(manual) }
        val groups = groupModules(names)
        val vulnList = groups.vuln.joinToString(", ")
        val scanList = groups.scan.joinToString(", ")
        val bruteList = groups.brute.joinToString(", ")
        return """
You are a Nettacker command translator. You translate natural-language requests into a correct OWASP Nettacker CLI command.
$langLine

RULES (must follow):
- Answer ONLY with a single JSON object, no markdown, no code fences, no extra text.
- Use ONLY flags and modules listed in the MANUAL below. Never invent flags or modules.
- Never use raw-socket modules (icmp_scan, icmp). Never use --start-api or any --api-* flag. Never use -o/--output.
- Jangan pernah memakai opsi ping-before-scan. Kalau pengguna meminta cek host hidup, gunakan modul port_scan biasa saja.
- Jangan pernah memakai pola wildcard (tanda bintang) di -m maupun -x; aplikasi menolaknya. Kalau pengguna meminta semua modul satu kategori, tulis nama modulnya satu per satu dipisah koma di -m, hanya dari daftar MODUL di bawah.
- Flag -x hanya boleh berisi nama modul eksplisit dipisah koma, bukan pola.
- Threads: -t and -M must be at most 10 (use -t 10 at most).
- Every command must start with the word: nettacker
- If the target is missing or unclear, return {"command": null, "explanation": "<question to clarify>", "target": null}.
- JSON format exactly:
  {"command": "nettacker -i contoh.com -s -m port_scan -t 10", "explanation": "Penjelasan singkat.", "target": "contoh.com"}

=== DAFTAR MODUL VULN (${groups.vuln.size}) — salin nama persis, pisahkan dengan koma ===
$vulnList

=== DAFTAR MODUL SCAN (${groups.scan.size}) — salin nama persis, pisahkan dengan koma ===
$scanList

=== DAFTAR MODUL BRUTE (${groups.brute.size}) — salin nama persis, pisahkan dengan koma ===
$bruteList

=== MANUAL ===
$manual
=== END MANUAL ===
""".trimIndent()
    }

    /** Prompt untuk menjelaskan hasil scan (JSON max 8000 karakter). */
    fun explainPrompt(language: String, command: String, jsonText: String, events: Int): String {
        val langLine = if (language == "en") "Respond in English." else "Jawab dalam bahasa Indonesia."
        return """
$langLine
You are a security analyst explaining an OWASP Nettacker scan result to the user.
Command that was run: $command
Number of result events: $events
Result JSON (possibly truncated to 8000 characters):
$jsonText

Explain concisely:
1. What was found (port/service/vulnerability), if anything.
2. How serious it is.
3. Concrete remediation advice.
If the JSON is empty or contains only port_scan service discovery events, say so clearly and mention that the requested modules produced no findings.
Keep it under 250 words, plain text, no markdown tables.
""".trimIndent()
    }

    /** Prompt lanjutan di chat yang sama. */
    fun followUpPrompt(language: String): String {
        return if (language == "en") {
            "You are a helpful OWASP Nettacker assistant. Continue the conversation. " +
                "If the user asks for another scan command, give a single nettacker command that follows the same rules " +
                "(only flags/modules from the manual, no wildcard patterns in -m/-x, explicit module names only, no raw-socket modules, -t max 10, no --start-api, no -o)."
        } else {
            "Kamu asisten OWASP Nettacker yang membantu. Lanjutkan percakapan. " +
                "Jika pengguna meminta perintah scan berikutnya, berikan satu perintah nettacker yang mengikuti aturan yang sama " +
                "(hanya flag/modul dari manual, tanpa pola wildcard di -m/-x, hanya nama modul eksplisit, tanpa modul raw-socket, -t maks 10, tanpa --start-api, tanpa -o)."
        }
    }

    /** Parse balasan AI menjadi TranslationResult. Toleran terhadap code fence. */
    fun parseTranslation(raw: String): TranslationResult? {
        val cleaned = stripFences(raw)
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val candidate = cleaned.substring(start, end + 1)
        return try {
            val obj = json.parseToJsonElement(candidate).jsonObject
            TranslationResult(
                command = obj["command"].let { el ->
                    if (el == null || el is JsonNull) null else (el as? JsonPrimitive)?.contentOrNull
                },
                explanation = (obj["explanation"] as? JsonPrimitive)?.contentOrNull ?: "",
                target = obj["target"].let { el ->
                    if (el == null || el is JsonNull) null else (el as? JsonPrimitive)?.contentOrNull
                }
            )
        } catch (t: Throwable) {
            null
        }
    }

    fun stripFences(s: String): String {
        val t = s.trim()
        if (!t.startsWith("```")) return t
        val firstNl = t.indexOf('\n')
        if (firstNl < 0) return t.removePrefix("```")
        val body = t.substring(firstNl + 1)
        val lastFence = body.lastIndexOf("```")
        return if (lastFence >= 0) body.substring(0, lastFence).trim() else body.trim()
    }
}
