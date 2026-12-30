package com.nettacker.android.net

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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

    /** System prompt khusus penjelasan hasil scan: aturan kesimpulan yang ketat. */
    fun explainSystemPrompt(language: String): String {
        val langLine = if (language == "en") "Respond in English." else "Jawab dalam bahasa Indonesia."
        return """
You are a security analyst explaining an OWASP Nettacker scan result to the user.
$langLine

Rules:
- Use ONLY the event summary provided. Never invent events or assume a check succeeded when it produced no event.
- Kalau tidak ada event dari modul yang diminta, jangan menyimpulkan target aman. Katakan modul itu tidak menghasilkan hasil, pemeriksaannya kemungkinan tidak berjalan, dan hasilnya tidak diketahui. Sebutkan buktinya kalau ada, misalnya respons 400 atau ssl_flag false. Hanya simpulkan aman kalau ada event dari modul itu yang menyatakan tidak rentan.
- Keep the answer concise, plain text, no markdown tables.
""".trimIndent()
    }

    /** Prompt untuk menjelaskan hasil scan (memakai ringkasan event, bukan log mentah). */
    fun explainPrompt(language: String, command: String, summaryText: String, events: Int): String {
        val langLine = if (language == "en") "Respond in English." else "Jawab dalam bahasa Indonesia."
        return """
$langLine
Command that was run: $command
Number of result events: $events
Event summary (already compacted, not raw logs):
$summaryText

Explain concisely:
1. What was found (module/port/vulnerability), if anything.
2. How serious it is.
3. Concrete remediation advice.
If there is no event from a requested module, say the module produced no result, the check likely did not run, and the result is unknown. Do not conclude the target is safe.
Keep it under 250 words, plain text, no markdown tables.
""".trimIndent()
    }

    /**
     * Ringkas laporan JSON Nettacker menjadi baris-baris pendek per event
     * (modul, port, logs) supaya AI tidak menerima log mentah utuh.
     */
    fun summarizeEvents(jsonText: String, maxChars: Int = 4000): String {
        val cleaned = stripFences(jsonText.trim())
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start >= 0 && end > start) {
            try {
                val arr = json.parseToJsonElement(cleaned.substring(start, end + 1)) as? JsonArray
                if (arr != null) {
                    val lines = mutableListOf<String>()
                    if (arr.isEmpty()) lines.add("0 event (tidak ada temuan).")
                    arr.forEachIndexed { idx, el ->
                        val obj = el as? JsonObject ?: return@forEachIndexed
                        val module = obj.str("module_name") ?: "?"
                        val port = obj["port"]?.let { el2 ->
                            if (el2 is JsonNull) "-" else el2.toString().trim('"')
                        } ?: "-"
                        val target = obj.str("target") ?: "?"
                        lines.add("${idx + 1}. modul=$module port=$port target=$target")
                        val logs = mutableListOf<String>()
                        collectLogs(obj["json_event"] ?: obj, logs)
                        val uniq = logs.map { shorten(it, 500) }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        if (uniq.isEmpty()) {
                            lines.add("   log: Detected")
                        } else {
                            uniq.forEach { item ->
                                val wrapped = wrapText(item, 100)
                                lines.add("   log: " + wrapped.firstOrNull().orEmpty())
                                wrapped.drop(1).forEach { lines.add("        $it") }
                            }
                        }
                    }
                    return truncateSummary(lines.joinToString("\n"), maxChars)
                }
            } catch (_: Throwable) {
                // Lanjut ke fallback di bawah (mis. JSON riwayat terpotong).
            }
        }
        // Fallback untuk JSON terpotong: ambil module_name/port seadanya.
        val mods = Regex("\"module_name\"\\s*:\\s*\"([^\"]+)\"").findAll(cleaned)
            .map { it.groupValues[1] }.toList()
        val ports = Regex("\"port\"\\s*:\\s*(\\d+|\"\\d+\")").findAll(cleaned)
            .map { it.groupValues[1].trim('"') }.toList()
        if (mods.isEmpty()) return cleaned.take(maxChars)
        val fallback = mods.mapIndexed { i, m ->
            "${i + 1}. modul=$m port=${ports.getOrNull(i) ?: "-"}"
        }
        return truncateSummary(fallback.joinToString("\n"), maxChars)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun collectLogs(el: JsonElement?, out: MutableList<String>) {
        when (el) {
            is JsonObject -> el.forEach { (key, value) ->
                if (key == "log") {
                    val text = when (value) {
                        is JsonPrimitive -> value.contentOrNull ?: ""
                        else -> value.toString()
                    }
                    if (text.isNotBlank()) out.add(text)
                } else {
                    collectLogs(value, out)
                }
            }
            is JsonArray -> el.forEach { collectLogs(it, out) }
            else -> Unit
        }
    }

    private fun shorten(text: String, limit: Int): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        return if (clean.length <= limit) clean else clean.take(limit - 3) + "..."
    }

    private fun wrapText(text: String, width: Int): List<String> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return listOf("")
        val out = mutableListOf<String>()
        var cur = StringBuilder()
        clean.split(' ').forEach { word ->
            if (cur.isEmpty()) {
                cur.append(word)
            } else if (cur.length + 1 + word.length <= width) {
                cur.append(' ').append(word)
            } else {
                out.add(cur.toString())
                cur = StringBuilder(word)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun truncateSummary(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val cut = text.take(maxChars)
        val trimmed = if (cut.contains('\n')) cut.substringBeforeLast('\n') else cut
        return trimmed + "\n... (ringkasan dipotong)"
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
