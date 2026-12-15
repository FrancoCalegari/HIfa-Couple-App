package com.example.hifa.franco.calegari.core.diagnostics

import android.content.Context
import android.os.Build
import com.example.hifa.franco.calegari.BuildConfig
import com.example.hifa.franco.calegari.core.cache.OfflineCacheSummary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticLevel {
    ERROR,
    INFO
}

data class DiagnosticEvent(
    val timestampMs: Long,
    val level: DiagnosticLevel,
    val source: String,
    val message: String,
    val httpCode: Int? = null
) {
    fun toLogLine(): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        val codePart = httpCode?.let { " [HTTP $it]" }.orEmpty()
        return "[$ts] ${level.name} ($source)$codePart: $message"
    }
}

/**
 * Buffer circular thread-safe con persistencia liviana para capturar errores de red,
 * fallos inesperados y eventos de sincronización que se adjuntan al Bug Report.
 */
class DiagnosticBuffer(
    private val maxEntries: Int = 40,
    private val logFile: File? = null
) {
    private val lock = Any()
    private val entries = ArrayDeque<DiagnosticEvent>(maxEntries)

    init {
        loadPersisted()
    }

    fun record(
        level: DiagnosticLevel,
        source: String,
        message: String,
        httpCode: Int? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val cleanSource = source.trim().ifBlank { "app" }.take(60)
        val cleanMessage = message.replace('\n', ' ').replace('\r', ' ').trim().take(280)
        if (cleanMessage.isBlank()) return

        val event = DiagnosticEvent(
            timestampMs = timestampMs,
            level = level,
            source = cleanSource,
            message = cleanMessage,
            httpCode = httpCode
        )
        synchronized(lock) {
            while (entries.size >= maxEntries) {
                entries.removeFirst()
            }
            entries.addLast(event)
            persistLocked()
        }
    }

    fun getRecent(limit: Int = 25, onlyErrors: Boolean = false): List<DiagnosticEvent> {
        synchronized(lock) {
            val filtered = if (onlyErrors) {
                entries.filter { it.level == DiagnosticLevel.ERROR }
            } else {
                entries.toList()
            }
            return filtered.takeLast(limit.coerceAtLeast(1)).reversed()
        }
    }

    fun countErrors(): Int = synchronized(lock) {
        entries.count { it.level == DiagnosticLevel.ERROR }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            runCatching { logFile?.delete() }
        }
    }

    private fun loadPersisted() {
        val file = logFile ?: return
        if (!file.exists() || !file.isFile) return
        runCatching {
            val lines = file.readLines(Charsets.UTF_8).takeLast(maxEntries)
            synchronized(lock) {
                entries.clear()
                lines.forEach { line ->
                    parseLine(line)?.let { entries.addLast(it) }
                }
            }
        }
    }

    private fun persistLocked() {
        val file = logFile ?: return
        runCatching {
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val serialized = entries.joinToString("\n") { ev ->
                "${ev.timestampMs}|${ev.level.name}|${ev.httpCode ?: ""}|${ev.source.replace("|", "/")}|${ev.message.replace("|", "/")}"
            }
            file.writeText(serialized, Charsets.UTF_8)
        }
    }

    private fun parseLine(line: String): DiagnosticEvent? {
        val parts = line.split("|", limit = 5)
        if (parts.size < 5) return null
        val ts = parts[0].toLongOrNull() ?: return null
        val level = runCatching { DiagnosticLevel.valueOf(parts[1]) }.getOrDefault(DiagnosticLevel.INFO)
        val code = parts[2].toIntOrNull()
        val source = parts[3]
        val message = parts[4]
        return DiagnosticEvent(ts, level, source, message, code)
    }
}

object HifaDiagnosticLog {
    @Volatile
    private var buffer: DiagnosticBuffer = DiagnosticBuffer(maxEntries = 40, logFile = null)

    @Volatile
    private var crashHandlerInstalled: Boolean = false

    fun install(context: Context) {
        val file = File(context.applicationContext.filesDir, "hifa_diagnostics.log")
        buffer = DiagnosticBuffer(maxEntries = 40, logFile = file)

        if (!crashHandlerInstalled) {
            crashHandlerInstalled = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordError(
                        source = "CRASH:${thread.name}",
                        message = "${throwable::class.java.simpleName}: ${throwable.message ?: "sin detalle"}"
                    )
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun recordError(
        source: String,
        message: String,
        code: Int? = null
    ) {
        buffer.record(
            level = DiagnosticLevel.ERROR,
            source = source,
            message = message,
            httpCode = code
        )
    }

    fun recordInfo(
        source: String,
        message: String
    ) {
        buffer.record(
            level = DiagnosticLevel.INFO,
            source = source,
            message = message
        )
    }

    fun recentEvents(limit: Int = 25): List<DiagnosticEvent> = buffer.getRecent(limit = limit, onlyErrors = false)

    fun recentErrors(limit: Int = 15): List<DiagnosticEvent> = buffer.getRecent(limit = limit, onlyErrors = true)

    fun errorCount(): Int = buffer.countErrors()

    fun clear() = buffer.clear()

    fun buildDeviceDiagnosticText(
        isOnline: Boolean,
        cacheSummary: OfflineCacheSummary?,
        lastSyncAtMs: Long?,
        maxEvents: Int = 12
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val lastSyncLabel = lastSyncAtMs?.let { fmt.format(Date(it)) } ?: "Sin sincronización registrada"
        val cacheLabel = if (cacheSummary != null) {
            val kb = cacheSummary.totalBytes / 1024L
            "${cacheSummary.entryCount} entradas (${kb} KB)"
        } else {
            "No disponible"
        }

        val events = recentEvents(limit = maxEvents)
        return buildString {
            appendLine("--- Diagnóstico técnico Hifa ---")
            appendLine("App: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Conectividad: ${if (isOnline) "En línea" else "Sin conexión (modo caché)"}")
            appendLine("Caché local: $cacheLabel")
            appendLine("Última sincronización: $lastSyncLabel")
            appendLine()
            appendLine("Eventos / errores recientes (${events.size}):")
            if (events.isEmpty()) {
                appendLine("- Sin errores recientes registrados.")
            } else {
                events.forEach { ev ->
                    appendLine("- ${ev.toLogLine()}")
                }
            }
        }.trimEnd()
    }
}
