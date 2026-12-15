package com.example.hifa.franco.calegari.core.cache

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class CacheEnvelope(
    val key: String,
    val savedAtEpochMs: Long,
    val payloadJson: String
)

data class CachedEntry<T>(
    val data: T,
    val savedAtEpochMs: Long
)

data class OfflineCacheSummary(
    val entryCount: Int = 0,
    val totalBytes: Long = 0L,
    val lastSavedAtEpochMs: Long? = null
)

object HifaCacheKeys {
    const val ME = "me"
    const val DASHBOARD = "dashboard"
    const val ECONOMY = "economy"
    const val PRODUCTS_DEFAULT = "products_default"
    const val GLOBAL_ECONOMY_DEFAULT = "global_economy_default"
    const val LISTS = "lists"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
    const val NOTITAS = "notitas"
    const val NOTES = "notes"
    const val CRAVINGS = "cravings"
    const val GOALS = "goals"
    const val CAPSULES = "capsules"
    const val NOTEBOOKS = "notebooks"
    const val ROULETTES = "roulettes"
    const val PLANS = "plans"
    const val KAMASUTRA = "kamasutra"

    fun dailyQuestion(date: String?): String = "daily_question_${sanitize(date ?: "today")}"

    fun cycle(month: String): String = "cycle_${sanitize(month)}"

    fun products(query: String?, visibility: String?, category: String?): String {
        val q = query?.trim().orEmpty()
        val v = visibility?.trim().orEmpty()
        val c = category?.trim().orEmpty()
        if (q.isEmpty() && v.isEmpty() && c.isEmpty()) return PRODUCTS_DEFAULT
        return "products_${sanitize("${q}_${v}_${c}")}"
    }

    fun globalEconomy(
        query: String?,
        category: String?,
        store: String?,
        sort: String,
        limit: Int,
        offset: Int
    ): String {
        val q = query?.trim().orEmpty()
        val c = category?.trim().orEmpty()
        val s = store?.trim().orEmpty()
        if (q.isEmpty() && c.isEmpty() && s.isEmpty() && sort == "recent" && offset == 0) {
            return GLOBAL_ECONOMY_DEFAULT
        }
        return "global_eco_${sanitize("${q}_${c}_${s}_${sort}_${limit}_${offset}")}"
    }

    internal fun sanitize(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return if (cleaned.length <= 64 && cleaned.isNotEmpty()) {
            cleaned
        } else {
            val hash = raw.hashCode().toUInt().toString(16)
            "${cleaned.take(40)}_$hash"
        }
    }
}

/**
 * Caché local persistente (L1 en memoria + L2 en disco JSON) para permitir
 * consultar información de Hifa sin conexión o con internet inestable.
 */
class OfflineCacheStore(
    private val cacheDir: File
) {
    constructor(context: Context) : this(File(context.filesDir, "hifa_offline_cache"))

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val memoryCache = ConcurrentHashMap<String, CacheEnvelope>()
    private val diskLock = Any()

    private val _summaryFlow = MutableStateFlow(OfflineCacheSummary())
    val summaryFlow: StateFlow<OfflineCacheSummary> = _summaryFlow.asStateFlow()

    init {
        runCatching {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            refreshSummary()
        }
    }

    fun <T> put(
        key: String,
        serializer: KSerializer<T>,
        value: T,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val payloadJson = json.encodeToString(serializer, value)
            val envelope = CacheEnvelope(
                key = key,
                savedAtEpochMs = nowEpochMs,
                payloadJson = payloadJson
            )
            memoryCache[key] = envelope
            val envelopeJson = json.encodeToString(CacheEnvelope.serializer(), envelope)
            synchronized(diskLock) {
                if (!cacheDir.exists()) cacheDir.mkdirs()
                val targetFile = fileForKey(key)
                val tmpFile = File(cacheDir, "${targetFile.name}.tmp")
                tmpFile.writeText(envelopeJson, Charsets.UTF_8)
                if (!tmpFile.renameTo(targetFile)) {
                    targetFile.writeText(envelopeJson, Charsets.UTF_8)
                    tmpFile.delete()
                }
            }
            refreshSummary()
        }
    }

    fun <T> get(key: String, serializer: KSerializer<T>): CachedEntry<T>? {
        val envelope = readEnvelope(key) ?: return null
        return try {
            val decoded = json.decodeFromString(serializer, envelope.payloadJson)
            CachedEntry(data = decoded, savedAtEpochMs = envelope.savedAtEpochMs)
        } catch (_: Exception) {
            remove(key)
            null
        }
    }

    fun <T> getValue(key: String, serializer: KSerializer<T>): T? = get(key, serializer)?.data

    fun getLastSavedEpochMs(key: String): Long? = readEnvelope(key)?.savedAtEpochMs

    fun contains(key: String): Boolean {
        if (memoryCache.containsKey(key)) return true
        return fileForKey(key).exists()
    }

    fun remove(key: String) {
        memoryCache.remove(key)
        synchronized(diskLock) {
            runCatching { fileForKey(key).delete() }
        }
        refreshSummary()
    }

    fun clearAll() {
        memoryCache.clear()
        synchronized(diskLock) {
            runCatching {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isFile) file.delete()
                }
            }
        }
        refreshSummary()
    }

    fun getSummary(): OfflineCacheSummary = _summaryFlow.value

    private fun readEnvelope(key: String): CacheEnvelope? {
        memoryCache[key]?.let { return it }
        val file = fileForKey(key)
        if (!file.exists() || !file.isFile) return null
        return synchronized(diskLock) {
            memoryCache[key]?.let { return@synchronized it }
            try {
                val raw = file.readText(Charsets.UTF_8)
                val envelope = json.decodeFromString(CacheEnvelope.serializer(), raw)
                memoryCache[key] = envelope
                envelope
            } catch (_: Exception) {
                runCatching { file.delete() }
                null
            }
        }
    }

    private fun refreshSummary() {
        val summary = synchronized(diskLock) {
            val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }.orEmpty()
            var totalBytes = 0L
            var newest = memoryCache.values.maxOfOrNull { it.savedAtEpochMs }
            files.forEach { file ->
                totalBytes += file.length()
                val lm = file.lastModified()
                val currentNewest = newest
                if (lm > 0 && (currentNewest == null || lm > currentNewest)) {
                    newest = lm
                }
            }
            OfflineCacheSummary(
                entryCount = maxOf(files.size, memoryCache.size),
                totalBytes = totalBytes,
                lastSavedAtEpochMs = newest
            )
        }
        _summaryFlow.value = summary
    }

    private fun fileForKey(key: String): File = File(cacheDir, "${HifaCacheKeys.sanitize(key)}.json")
}
