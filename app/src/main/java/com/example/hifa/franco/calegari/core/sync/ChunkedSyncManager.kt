package com.example.hifa.franco.calegari.core.sync

import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.ConnectivityObserver
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Chunks de sincronización ordenados por prioridad de carga:
 * 1. Economía y Productos (siempre primero)
 * 2. Núcleo de la app (Sesión, Inicio, Tareas, Calendario)
 * 3. Resto de módulos del hub Nosotros
 */
enum class SyncChunk(val priority: Int, val label: String) {
    ECONOMY_AND_PRODUCTS(1, "Economía y Productos"),
    CORE_APP(2, "Inicio y Agenda"),
    SECONDARY_HUB(3, "Resto de la app");

    companion object {
        val PRIORITY_ORDER: List<SyncChunk> = entries.sortedBy { it.priority }
    }
}

data class ChunkExecutionReport(
    val chunk: SyncChunk,
    val succeeded: Int,
    val failed: Int,
    val firstError: String? = null
)

data class ChunkedSyncState(
    val isSyncing: Boolean = false,
    val currentChunk: SyncChunk? = null,
    val completedChunks: Set<SyncChunk> = emptySet(),
    val reason: String? = null,
    val lastSuccessfulSyncAtMs: Long? = null,
    val lastEconomyProductsSyncAtMs: Long? = null,
    val syncRevision: Long = 0L,
    val economyProductsRevision: Long = 0L,
    val lastFailedCount: Int = 0,
    val lastError: String? = null
)

interface SyncChunkExecutor {
    fun canSync(): Boolean
    suspend fun syncChunk(chunk: SyncChunk): ChunkExecutionReport
}

class RepositorySyncChunkExecutor(
    private val repo: HifaRepository
) : SyncChunkExecutor {

    override fun canSync(): Boolean = repo.hasToken()

    override suspend fun syncChunk(chunk: SyncChunk): ChunkExecutionReport {
        return when (chunk) {
            SyncChunk.ECONOMY_AND_PRODUCTS -> runBatch(
                chunk = chunk,
                tasks = listOf(
                    { repo.getEconomy(forceNetwork = true) },
                    { repo.getProducts(forceNetwork = true) },
                    { repo.getLists(forceNetwork = true) },
                    { repo.getProductsGlobalEconomy(limit = 40, offset = 0, forceNetwork = true) }
                )
            )

            SyncChunk.CORE_APP -> runBatch(
                chunk = chunk,
                tasks = listOf(
                    { repo.getMe(forceNetwork = true) },
                    { repo.getDashboard(forceNetwork = true) },
                    { repo.getTasks(forceNetwork = true) },
                    { repo.getCalendar(forceNetwork = true) }
                )
            )

            SyncChunk.SECONDARY_HUB -> {
                val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                val subBatches: List<List<suspend () -> ApiResult<*>>> = listOf(
                    listOf(
                        { repo.getDailyQuestion(forceNetwork = true) },
                        { repo.getNotitas(forceNetwork = true) },
                        { repo.getNotes(forceNetwork = true) }
                    ),
                    listOf(
                        { repo.getPlans(forceNetwork = true) },
                        { repo.getCravings(forceNetwork = true) },
                        { repo.getGoals(forceNetwork = true) }
                    ),
                    listOf(
                        { repo.getCycle(month = month, forceNetwork = true) },
                        { repo.getKamasutraGame(forceNetwork = true) },
                        { repo.getRoulettes(forceNetwork = true) }
                    ),
                    listOf(
                        { repo.getCapsules(forceNetwork = true) },
                        { repo.getNotebooks(forceNetwork = true) }
                    )
                )
                var ok = 0
                var fail = 0
                var firstErr: String? = null
                for (batch in subBatches) {
                    val report = runBatch(chunk, batch)
                    ok += report.succeeded
                    fail += report.failed
                    if (firstErr == null && report.firstError != null) {
                        firstErr = report.firstError
                    }
                }
                ChunkExecutionReport(chunk, ok, fail, firstErr)
            }
        }
    }

    private suspend fun runBatch(
        chunk: SyncChunk,
        tasks: List<suspend () -> ApiResult<*>>
    ): ChunkExecutionReport = coroutineScope {
        val results = tasks.map { task ->
            async {
                runCatching { task() }.getOrElse { ex ->
                    ApiResult.Error(ex.message ?: "Error al sincronizar ${chunk.label}")
                }
            }
        }.awaitAll()

        var ok = 0
        var fail = 0
        var firstErr: String? = null
        results.forEach { res ->
            when (res) {
                is ApiResult.Success -> ok++
                is ApiResult.Error -> {
                    fail++
                    if (firstErr == null) firstErr = res.message
                }
            }
        }
        ChunkExecutionReport(
            chunk = chunk,
            succeeded = ok,
            failed = fail,
            firstError = firstErr
        )
    }
}

/**
 * Orquestador de sincronización por chunks de importancia y auto-refresco al
 * recuperar conexión a internet.
 */
class ChunkedSyncManager(
    private val connectivityObserver: ConnectivityObserver,
    private val executor: SyncChunkExecutor,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSyncEvent: ((String) -> Unit)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val syncMutex = Mutex()

    private val _state = MutableStateFlow(ChunkedSyncState())
    val state: StateFlow<ChunkedSyncState> = _state.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnline

    init {
        scope.launch {
            connectivityObserver.reconnectedEvents.collect {
                onSyncEvent?.invoke("Conexión restablecida: iniciando sincronización prioritaria")
                syncNow(reason = "Conexión restablecida")
            }
        }
    }

    fun triggerPrioritySync(reason: String = "Actualización prioritaria") {
        scope.launch {
            syncNow(reason = reason)
        }
    }

    suspend fun syncNow(reason: String = "Sincronización prioritaria"): Boolean {
        if (!executor.canSync()) return false
        if (!connectivityObserver.isCurrentlyOnline()) {
            _state.update {
                it.copy(
                    isSyncing = false,
                    currentChunk = null,
                    lastError = "Sin conexión a internet. Mostrando datos guardados en caché."
                )
            }
            return false
        }
        if (!syncMutex.tryLock()) return false

        try {
            val completed = linkedSetOf<SyncChunk>()
            var totalFailures = 0
            var firstError: String? = null

            _state.update {
                it.copy(
                    isSyncing = true,
                    currentChunk = SyncChunk.ECONOMY_AND_PRODUCTS,
                    completedChunks = emptySet(),
                    reason = reason,
                    lastError = null
                )
            }

            for (chunk in SyncChunk.PRIORITY_ORDER) {
                if (!connectivityObserver.isCurrentlyOnline() || !executor.canSync()) {
                    firstError = firstError ?: "Conexión interrumpida durante ${chunk.label}"
                    break
                }
                _state.update {
                    it.copy(
                        currentChunk = chunk,
                        completedChunks = completed.toSet()
                    )
                }

                val report = executor.syncChunk(chunk)
                totalFailures += report.failed
                if (firstError == null && report.firstError != null) {
                    firstError = report.firstError
                }
                completed.add(chunk)
                val now = System.currentTimeMillis()
                onSyncEvent?.invoke(
                    "Chunk ${chunk.priority} (${chunk.label}): ${report.succeeded} ok, ${report.failed} error(es)"
                )

                _state.update { prev ->
                    prev.copy(
                        completedChunks = completed.toSet(),
                        syncRevision = prev.syncRevision + 1L,
                        economyProductsRevision = if (chunk == SyncChunk.ECONOMY_AND_PRODUCTS) {
                            prev.economyProductsRevision + 1L
                        } else {
                            prev.economyProductsRevision
                        },
                        lastEconomyProductsSyncAtMs = if (chunk == SyncChunk.ECONOMY_AND_PRODUCTS && report.succeeded > 0) {
                            now
                        } else {
                            prev.lastEconomyProductsSyncAtMs
                        },
                        lastSuccessfulSyncAtMs = if (report.succeeded > 0) now else prev.lastSuccessfulSyncAtMs
                    )
                }
            }

            _state.update {
                it.copy(
                    isSyncing = false,
                    currentChunk = null,
                    lastFailedCount = totalFailures,
                    lastError = if (totalFailures > 0) firstError else null
                )
            }
            return totalFailures == 0
        } finally {
            syncMutex.unlock()
        }
    }
}
