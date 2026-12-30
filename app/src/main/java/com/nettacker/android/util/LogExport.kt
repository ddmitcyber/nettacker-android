package com.nettacker.android.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.nettacker.android.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Menyimpan log scan ke file .txt lalu membuka dialog bagikan (share sheet),
 * sehingga log bisa dikirim ke developer saat terjadi error.
 *
 * File disimpan di `<externalFilesDir>/logs/nettacker_log_<waktu>.txt`
 * (fallback ke `<filesDir>/logs/` bila external tidak tersedia) dan dibagikan
 * lewat FileProvider. Tidak membutuhkan izin storage tambahan.
 */
object LogExport {

    fun buildText(
        context: Context,
        command: String,
        running: Boolean,
        resultSummary: String?,
        error: String?,
        lines: List<String>
    ): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        }.getOrDefault("?")
        val nettackerVersion = runCatching { context.getString(R.string.nettacker_version) }
            .getOrDefault("0.4.1")

        val sb = StringBuilder()
        sb.appendLine("Nettacker Android - log scan")
        sb.appendLine("Waktu      : $now")
        sb.appendLine("Aplikasi   : $appVersion (${context.packageName})")
        sb.appendLine("Android    : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) - ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Nettacker  : $nettackerVersion")
        sb.appendLine("Perintah   : ${command.ifBlank { "(kosong)" }}")
        sb.appendLine("Status     : ${if (running) "berjalan" else "selesai"}")
        if (!resultSummary.isNullOrBlank()) sb.appendLine("Ringkasan  : $resultSummary")
        sb.appendLine("Error      : ${error ?: "-"}")
        sb.appendLine()
        sb.appendLine("===== LOG =====")
        if (lines.isEmpty()) {
            sb.appendLine("(tidak ada log)")
        } else {
            lines.forEach { sb.appendLine(it) }
        }
        return sb.toString()
    }

    /** Simpan log ke .txt lalu buka share sheet. Mengembalikan file yang dibuat. */
    fun saveAndShare(
        context: Context,
        command: String,
        running: Boolean,
        resultSummary: String?,
        error: String?,
        lines: List<String>
    ): Result<File> = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val baseDir = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(baseDir, "logs").apply { mkdirs() }
        val file = File(dir, "nettacker_log_$stamp.txt")
        file.writeText(
            buildText(context, command, running, resultSummary, error, lines),
            Charsets.UTF_8
        )

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            putExtra(Intent.EXTRA_TEXT, "Log Nettacker Android ($stamp)")
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Kirim file log")
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        file
    }
}
