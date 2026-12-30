package com.nettacker.android.engine

import com.chaquo.python.PyObject
import com.chaquo.python.Python
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList

data class ModuleInfo(
    val name: String,
    val severity: String,
    val description: String,
    val profiles: List<String>
)

data class ScanOutcome(
    val ok: Boolean,
    val events: Int,
    val error: String?,
    val outPath: String
)

/**
 * Pembungkus pemanggilan OWASP Nettacker melalui Chaquopy.
 * Semua panggilan Python dijalankan di Dispatchers.IO.
 *
 * Callback log memakai antarmuka fungsional Java (dapat dipanggil dari
 * Python sebagai `emit("baris log")`).
 */
object PythonEngine {

    fun interface LineListener {
        fun onLine(line: String)
    }

    private val py: Python by lazy { Python.getInstance() }
    private val bridge: PyObject by lazy { py.getModule("nettacker_bridge") }

    @Volatile
    private var configured = false

    suspend fun configure(homeDir: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            synchronized(this@PythonEngine) {
                if (!configured) {
                    bridge.callAttr("configure", homeDir)
                    configured = true
                }
            }
        }
    }

    suspend fun version(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val r = bridge.callAttr("version")
            val ok = r.callAttr("get", "ok")?.toBoolean() == true
            if (ok) r.callAttr("get", "version")?.toString() ?: "?" else error("version unavailable")
        }
    }

    suspend fun moduleCount(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val r = bridge.callAttr("module_count")
            r.callAttr("get", "count")?.toInt() ?: 0
        }.getOrDefault(0)
    }

    suspend fun listModules(): Result<List<ModuleInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val r = bridge.callAttr("list_modules")
            if (r.callAttr("get", "ok")?.toBoolean() != true) {
                error(r.callAttr("get", "error")?.toString() ?: "list_modules failed")
            }
            val arr = r.callAttr("get", "modules")?.asList() ?: emptyList()
            arr.mapNotNull { item ->
                val map: Map<PyObject, PyObject> = item.asMap()
                val name = map[PyObject.fromJava("name")]?.toString() ?: return@mapNotNull null
                val profiles = (map[PyObject.fromJava("profiles")]?.asList() ?: emptyList()).map { it.toString() }
                ModuleInfo(
                    name = name,
                    severity = map[PyObject.fromJava("severity")]?.toString() ?: "",
                    description = map[PyObject.fromJava("description")]?.toString() ?: "",
                    profiles = profiles
                )
            }
        }
    }

    suspend fun cancel(): Unit = withContext(Dispatchers.IO) {
        runCatching { bridge.callAttr("cancel") }
    }

    /**
     * Jalankan scan. [args] adalah argumen tanpa "nettacker" dan tanpa -o.
     * [onLine] dipanggil dari thread Python (jangan sentuh UI langsung).
     */
    suspend fun scan(
        args: List<String>,
        outPath: String,
        onLine: (String) -> Unit
    ): ScanOutcome = withContext(Dispatchers.IO) {
        try {
            val listener = LineListener { line -> onLine(line) }
            val pyArgs = PyObject.fromJava(args.toTypedArray())
            val emit = PyObject.fromJava(listener)
            val r = bridge.callAttr("scan", pyArgs, outPath, emit)
            val map: Map<PyObject, PyObject> = r.asMap()
            ScanOutcome(
                ok = map[PyObject.fromJava("ok")]?.toBoolean() == true,
                events = map[PyObject.fromJava("events")]?.toInt() ?: 0,
                error = map[PyObject.fromJava("error")]?.toString(),
                outPath = outPath
            )
        } catch (t: Throwable) {
            ScanOutcome(false, 0, "${t.javaClass.simpleName}: ${t.message}", outPath)
        }
    }

    suspend fun readReport(outPath: String, maxChars: Int = 8000): Pair<String, Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val r = bridge.callAttr("read_report", outPath, maxChars.toLong())
                val map: Map<PyObject, PyObject> = r.asMap()
                val text = map[PyObject.fromJava("text")]?.toString() ?: "[]"
                val events = map[PyObject.fromJava("events")]?.toInt() ?: 0
                text to events
            }.getOrDefault("[]" to 0)
        }

    /** Ringkasan event (modul, port, logs) untuk dikirim ke AI, tanpa log mentah. */
    suspend fun summarizeReport(outPath: String, maxChars: Int = 4000): Pair<String, Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val r = bridge.callAttr("summarize_report", outPath, maxChars.toLong())
                val map: Map<PyObject, PyObject> = r.asMap()
                val text = map[PyObject.fromJava("text")]?.toString() ?: ""
                val events = map[PyObject.fromJava("events")]?.toInt() ?: 0
                text to events
            }.getOrDefault("" to 0)
        }
}
