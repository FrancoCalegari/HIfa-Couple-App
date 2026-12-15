package com.example.hifa.franco.calegari.core.updater

import android.content.Context
import com.example.hifa.franco.calegari.BuildConfig
import com.example.hifa.franco.calegari.core.notifications.NotificationHelper
import com.example.hifa.franco.calegari.core.storage.TokenStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AppUpdateStage {
    IDLE,
    CHECKING,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR
}

data class AppUpdateUiState(
    val stage: AppUpdateStage = AppUpdateStage.IDLE,
    val availableUpdate: AvailableAppUpdate? = null,
    val showDialog: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApk: File? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val currentVersionName: String = BuildConfig.VERSION_NAME
)

class AppUpdateController(
    private val appContext: Context,
    private val tokenStorage: TokenStorage
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private val _uiState = MutableStateFlow(AppUpdateUiState())
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    companion object {
        private const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }

    fun checkForUpdates(manual: Boolean = false, forceDialog: Boolean = false) {
        if (checkJob?.isActive == true) return
        val currentStage = _uiState.value.stage
        if (!manual && (currentStage == AppUpdateStage.DOWNLOADING || currentStage == AppUpdateStage.READY_TO_INSTALL)) {
            return
        }

        checkJob = scope.launch {
            val now = System.currentTimeMillis()
            if (!manual && !forceDialog) {
                val lastCheck = tokenStorage.getLastUpdateCheckMs()
                if (now - lastCheck < AUTO_CHECK_INTERVAL_MS && _uiState.value.availableUpdate == null) {
                    return@launch
                }
            }

            if (manual) {
                _uiState.update {
                    it.copy(
                        stage = AppUpdateStage.CHECKING,
                        statusMessage = "Buscando actualizaciones...",
                        errorMessage = null
                    )
                }
            }

            when (val res = AppUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    tokenStorage.setLastUpdateCheckMs(now)
                    val skippedTag = tokenStorage.getSkippedUpdateTag()
                    val isForced = res.update.forceUpdate
                    val shouldOpenDialog = isForced || manual || forceDialog || skippedTag != res.update.tagName
                    _uiState.update { prev ->
                        val sameReadyApk = prev.downloadedApk?.takeIf {
                            it.exists() && prev.availableUpdate?.tagName == res.update.tagName
                        }
                        prev.copy(
                            stage = if (sameReadyApk != null) AppUpdateStage.READY_TO_INSTALL else AppUpdateStage.AVAILABLE,
                            availableUpdate = res.update,
                            downloadedApk = sameReadyApk,
                            showDialog = shouldOpenDialog,
                            statusMessage = if (isForced) {
                                "Actualización obligatoria ${res.update.tagName} disponible."
                            } else {
                                "Nueva versión ${res.update.tagName} disponible."
                            },
                            errorMessage = null
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    tokenStorage.setLastUpdateCheckMs(now)
                    _uiState.update {
                        it.copy(
                            stage = AppUpdateStage.IDLE,
                            availableUpdate = null,
                            showDialog = false,
                            statusMessage = if (manual) "Ya tenés la última versión (v${res.currentVersion})." else null,
                            errorMessage = null
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            stage = if (manual) AppUpdateStage.ERROR else it.stage,
                            statusMessage = null,
                            errorMessage = if (manual) res.message else null
                        )
                    }
                }
            }
        }
    }

    suspend fun checkInBackgroundAndNotify() {
        val now = System.currentTimeMillis()
        val lastCheck = tokenStorage.getLastUpdateCheckMs()
        if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) return

        when (val res = AppUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
            is UpdateCheckResult.UpdateAvailable -> {
                tokenStorage.setLastUpdateCheckMs(now)
                val skippedTag = tokenStorage.getSkippedUpdateTag()
                val lastNotifiedTag = tokenStorage.getLastNotifiedUpdateTag()
                _uiState.update { prev ->
                    prev.copy(
                        stage = if (prev.stage == AppUpdateStage.IDLE) AppUpdateStage.AVAILABLE else prev.stage,
                        availableUpdate = res.update
                    )
                }
                if ((res.update.forceUpdate || skippedTag != res.update.tagName) && lastNotifiedTag != res.update.tagName) {
                    tokenStorage.setLastNotifiedUpdateTag(res.update.tagName)
                    NotificationHelper.showUpdateNotification(
                        context = appContext,
                        tagName = res.update.tagName,
                        releaseTitle = res.update.title
                    )
                }
            }
            is UpdateCheckResult.UpToDate -> {
                tokenStorage.setLastUpdateCheckMs(now)
            }
            is UpdateCheckResult.Error -> Unit
        }
    }

    fun startDownloadAndInstall(onReadyToInstall: ((File) -> Unit)? = null) {
        val update = _uiState.value.availableUpdate ?: return
        val existing = _uiState.value.downloadedApk
        if (existing != null && existing.exists()) {
            _uiState.update { it.copy(stage = AppUpdateStage.READY_TO_INSTALL, errorMessage = null) }
            onReadyToInstall?.invoke(existing)
            return
        }
        if (downloadJob?.isActive == true) return

        downloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    stage = AppUpdateStage.DOWNLOADING,
                    downloadedBytes = 0L,
                    totalBytes = update.assetSizeBytes,
                    errorMessage = null,
                    statusMessage = "Descargando ${update.tagName}..."
                )
            }
            val result = AppUpdateManager.downloadUpdateApk(appContext, update) { downloaded, total ->
                _uiState.update {
                    it.copy(
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
            }
            result.fold(
                onSuccess = { apkFile ->
                    _uiState.update {
                        it.copy(
                            stage = AppUpdateStage.READY_TO_INSTALL,
                            downloadedApk = apkFile,
                            statusMessage = "Actualización descargada y lista para instalar.",
                            errorMessage = null
                        )
                    }
                    onReadyToInstall?.invoke(apkFile)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            stage = AppUpdateStage.ERROR,
                            errorMessage = err.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                                ?: "Error al descargar la actualización."
                        )
                    }
                }
            )
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update {
            it.copy(
                stage = if (it.availableUpdate != null) AppUpdateStage.AVAILABLE else AppUpdateStage.IDLE,
                downloadedBytes = 0L,
                statusMessage = null
            )
        }
    }

    fun dismissDialog() {
        if (_uiState.value.availableUpdate?.forceUpdate == true) return
        _uiState.update { it.copy(showDialog = false) }
    }

    fun skipCurrentUpdateVersion() {
        val current = _uiState.value.availableUpdate ?: return
        if (current.forceUpdate) return
        val tag = current.tagName
        scope.launch {
            tokenStorage.setSkippedUpdateTag(tag)
        }
        _uiState.update { it.copy(showDialog = false) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
