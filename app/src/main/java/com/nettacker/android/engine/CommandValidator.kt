package com.nettacker.android.engine

/**
 * Validasi perintah Nettacker (berlaku untuk perintah AI, hasil edit, dan
 * terminal manual). Semua aturan dari spesifikasi diimplementasikan di sini.
 */
object CommandValidator {

    /** Karakter shell yang ditolak. */
    private val FORBIDDEN_CHARS = charArrayOf(';', '&', '|', '>', '<', '`', '$', '(', ')', '\n', '\r')

    /** Allowlist flag (termasuk alias panjang yang setara). */
    val ALLOWED_FLAGS: Set<String> = setOf(
        "-i", "--targets",
        "-l", "--targets-list",
        "-m", "--modules",
        "-x", "--exclude-modules",
        "-g", "--ports",
        "-s", "--sub-domains",
        "-r", "--range",
        "-t", "--thread-per-host",
        "-M", "--parallel-module-scan",
        "-T", "--timeout",
        "-w", "--time-sleep-between-requests",
        "-u", "--usernames",
        "-p", "--passwords",
        "--profile",
        "--method-args",
        "--modules-extra-args",
        "--retries",
        "-v", "--verbose"
    )

    /** Flag yang butuh nilai. */
    private val VALUE_FLAGS: Set<String> = setOf(
        "-i", "--targets", "-l", "--targets-list", "-m", "--modules", "-x", "--exclude-modules",
        "-g", "--ports", "-t", "--thread-per-host", "-M", "--parallel-module-scan",
        "-T", "--timeout", "-w", "--time-sleep-between-requests", "-u", "--usernames",
        "-p", "--passwords", "--profile", "--method-args", "--modules-extra-args", "--retries"
    )

    private val BOOLEAN_FLAGS: Set<String> = setOf(
        "-s", "--sub-domains", "-r", "--range", "-v", "--verbose"
    )

    /** Opsi yang dibuang dari perintah buatan AI (tidak didukung di lingkungan aplikasi). */
    private val AI_STRIPPED_FLAGS: Set<String> = setOf("--ping-before-scan")

    /** Modul raw socket yang tidak boleh ditawarkan / dipakai. */
    val RAW_SOCKET_MODULES: Set<String> = setOf("icmp_scan", "icmp")

    /** Wildcard yang diizinkan untuk -m / -x. */
    private val ALLOWED_WILDCARDS = setOf("*_vuln", "*_brute")

    data class Parsed(
        val target: String,
        val modules: List<String>,
        val args: List<String>
    )

    /** Hasil pembersihan perintah AI: perintah bersih + opsi yang dibuang. */
    data class Sanitized(
        val command: String,
        val removed: List<String>
    )

    sealed class Result {
        data class Valid(val parsed: Parsed, val normalizedCommand: String) : Result()
        data class Invalid(val reason: String) : Result()
    }

    /**
     * Buang opsi yang tidak didukung di aplikasi dari perintah buatan AI.
     * Opsi dibuang per token (bukan regex) agar tanda kutip tetap dihormati;
     * perintah yang mengandung karakter shell terlarang dibiarkan apa adanya
     * supaya tetap ditolak oleh [validate].
     */
    fun sanitizeAiCommand(input: String): Sanitized {
        val raw = input.trim()
        if (raw.isEmpty() || raw.any { it in FORBIDDEN_CHARS }) return Sanitized(raw, emptyList())
        val tokens = tokenize(raw) ?: return Sanitized(raw, emptyList())
        val removed = tokens.filter { it in AI_STRIPPED_FLAGS }
        if (removed.isEmpty()) return Sanitized(raw, emptyList())
        val kept = tokens.filterNot { it in AI_STRIPPED_FLAGS }
        return Sanitized(kept.joinToString(" ") { quoteIfNeeded(it) }, removed)
    }

    fun validate(input: String, knownModules: Set<String>): Result {
        val raw = input.trim()
        if (raw.isEmpty()) return Result.Invalid("Perintah kosong.")

        // 1. Karakter shell terlarang
        val bad = raw.firstOrNull { it in FORBIDDEN_CHARS }
        if (bad != null) {
            val shown = when (bad) {
                '\n' -> "newline"
                '\r' -> "newline"
                else -> "'$bad'"
            }
            return Result.Invalid("Karakter shell $shown tidak diizinkan.")
        }

        // 2. Pecah argumen (hormati tanda kutip)
        val tokens = tokenize(raw) ?: return Result.Invalid("Tanda kutip tidak tertutup.")
        if (tokens.isEmpty()) return Result.Invalid("Perintah kosong.")

        // 3. Kata pertama harus "nettacker"
        if (tokens[0] != "nettacker") {
            return Result.Invalid("Perintah harus diawali 'nettacker'.")
        }

        val args = tokens.drop(1).toMutableList()
        if (args.isEmpty()) return Result.Invalid("Tidak ada argumen setelah 'nettacker'.")

        // 4. Buang -o / --output (aplikasi menambahkan sendiri)
        val cleaned = mutableListOf<String>()
        var i = 0
        while (i < args.size) {
            val a = args[i]
            if (a == "-o" || a == "--output") {
                // lewati flag dan nilainya bila ada
                i += if (i + 1 < args.size && !args[i + 1].startsWith("-")) 2 else 1
                continue
            }
            if (a.startsWith("--output=")) { i++; continue }
            cleaned.add(a)
            i++
        }

        // 5. Validasi flag & nilai
        val out = mutableListOf<String>()
        var target: String? = null
        val modules = mutableListOf<String>()
        var hasModules = false
        var hasProfile = false
        var hasTarget = false

        i = 0
        while (i < cleaned.size) {
            val a = cleaned[i]
            if (a == "--start-api" || a.startsWith("--api-")) {
                return Result.Invalid("Flag '$a' dilarang di aplikasi ini.")
            }
            if (!a.startsWith("-")) {
                return Result.Invalid("Argumen tak terduga: '$a'. Setiap nilai harus mengikuti flag.")
            }
            // Bentuk --flag=nilai
            val eq = if (a.startsWith("--") && a.contains("=")) a.substringBefore("=") else null
            val flag = eq ?: a
            if (flag !in ALLOWED_FLAGS) {
                return Result.Invalid("Flag '$flag' tidak diizinkan.")
            }
            if (flag in BOOLEAN_FLAGS) {
                if (eq != null) return Result.Invalid("Flag '$flag' tidak menerima nilai.")
                out.add(flag)
                i++
                continue
            }
            // flag bernilai
            val value: String
            if (eq != null) {
                value = a.substringAfter("=")
                i++
            } else {
                if (i + 1 >= cleaned.size) return Result.Invalid("Flag '$flag' membutuhkan nilai.")
                value = cleaned[i + 1]
                i += 2
            }
            if (value.isEmpty()) return Result.Invalid("Flag '$flag' membutuhkan nilai.")
            if (value.startsWith("-") && value.length > 1 && value[1].isLetter()) {
                return Result.Invalid("Flag '$flag' membutuhkan nilai (dapat '$value').")
            }

            when (flag) {
                "-t", "--thread-per-host" -> {
                    val n = value.toIntOrNull() ?: return Result.Invalid("Nilai $flag harus angka 1-10.")
                    if (n < 1) return Result.Invalid("Nilai $flag minimal 1.")
                    val capped = n.coerceAtMost(10)
                    out.add(flag); out.add(capped.toString())
                }
                "-M", "--parallel-module-scan" -> {
                    val n = value.toIntOrNull() ?: return Result.Invalid("Nilai $flag harus angka 1-10.")
                    if (n < 1) return Result.Invalid("Nilai $flag minimal 1.")
                    val capped = n.coerceAtMost(10)
                    out.add(flag); out.add(capped.toString())
                }
                "-T", "--timeout" -> {
                    val d = value.toDoubleOrNull() ?: return Result.Invalid("Nilai $flag harus angka.")
                    if (d <= 0) return Result.Invalid("Nilai $flag harus > 0.")
                    out.add(flag); out.add(value)
                }
                "-w", "--time-sleep-between-requests" -> {
                    val d = value.toDoubleOrNull() ?: return Result.Invalid("Nilai $flag harus angka.")
                    if (d < 0) return Result.Invalid("Nilai $flag tidak boleh negatif.")
                    out.add(flag); out.add(value)
                }
                "--retries" -> {
                    val n = value.toIntOrNull() ?: return Result.Invalid("Nilai --retries harus angka.")
                    if (n < 0) return Result.Invalid("Nilai --retries tidak boleh negatif.")
                    out.add(flag); out.add(value)
                }
                "-i", "--targets" -> {
                    hasTarget = true
                    target = value.split(",").firstOrNull()?.trim().orEmpty()
                    out.add(flag); out.add(value)
                }
                "-l", "--targets-list" -> {
                    hasTarget = true
                    out.add(flag); out.add(value)
                }
                "-m", "--modules" -> {
                    hasModules = true
                    val list = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (list.isEmpty()) return Result.Invalid("Nilai $flag kosong.")
                    for (m in list) {
                        validateModuleToken(m, knownModules, "-m")?.let { return Result.Invalid(it) }
                        modules.add(m)
                    }
                    out.add(flag); out.add(list.joinToString(","))
                }
                "-x", "--exclude-modules" -> {
                    val list = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (list.isEmpty()) return Result.Invalid("Nilai $flag kosong.")
                    for (m in list) {
                        validateModuleToken(m, knownModules, "-x")?.let { return Result.Invalid(it) }
                    }
                    out.add(flag); out.add(list.joinToString(","))
                }
                "--profile" -> {
                    hasProfile = true
                    out.add(flag); out.add(value)
                }
                "-g", "--ports" -> {
                    if (!value.matches(Regex("^[0-9,\\-]+$"))) {
                        return Result.Invalid("Nilai -g harus daftar port, mis. 80,443 atau 1000-1300.")
                    }
                    out.add(flag); out.add(value)
                }
                "-u", "--usernames", "-p", "--passwords" -> {
                    out.add(flag); out.add(value)
                }
                "--method-args", "--modules-extra-args" -> {
                    out.add(flag); out.add(value)
                }
                else -> { out.add(flag); out.add(value) }
            }
        }

        if (!hasTarget) return Result.Invalid("Target wajib: gunakan -i <target>.")
        if (!hasModules && !hasProfile) {
            return Result.Invalid("Modul wajib: gunakan -m <modul> atau --profile <nama>.")
        }

        val normalized = "nettacker " + out.joinToString(" ") { quoteIfNeeded(it) }
        return Result.Valid(
            Parsed(target = target ?: "", modules = modules, args = out),
            normalized
        )
    }

    private fun validateModuleToken(m: String, known: Set<String>, flag: String): String? {
        if (m in RAW_SOCKET_MODULES) {
            return "Modul raw socket '$m' tidak diizinkan di aplikasi ini."
        }
        if (m == "*_vuln" || m == "*_brute") return null
        if (m.contains("*")) {
            return "Wildcard '$m' tidak diizinkan untuk $flag (hanya *_vuln dan *_brute)."
        }
        if (m !in known) {
            return "Modul '$m' tidak ditemukan di daftar modul Nettacker."
        }
        return null
    }

    /** Tokenizer sederhana yang menghormati tanda kutip ganda/tunggal. */
    fun tokenize(input: String): List<String>? {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        var hasContent = false
        for (ch in input) {
            when {
                quote != null -> {
                    if (ch == quote) quote = null else cur.append(ch)
                }
                ch == '"' || ch == '\'' -> { quote = ch; hasContent = true }
                ch.isWhitespace() -> {
                    if (cur.isNotEmpty() || hasContent) { out.add(cur.toString()); cur.clear(); hasContent = false }
                }
                else -> cur.append(ch)
            }
        }
        if (quote != null) return null
        if (cur.isNotEmpty() || hasContent) out.add(cur.toString())
        return out
    }

    private fun quoteIfNeeded(s: String): String {
        return if (s.any { it.isWhitespace() } || s.contains("\"")) "\"" + s.replace("\"", "\\\"") + "\"" else s
    }
}
