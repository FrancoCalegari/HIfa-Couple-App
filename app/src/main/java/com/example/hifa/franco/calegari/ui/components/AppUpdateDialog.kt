package com.example.hifa.franco.calegari.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.updater.AppUpdateController
import com.example.hifa.franco.calegari.core.updater.AppUpdateManager
import com.example.hifa.franco.calegari.core.updater.AppUpdateStage
import com.example.hifa.franco.calegari.core.updater.AppUpdateUiState
import com.example.hifa.franco.calegari.core.updater.AppUpdateVersionHelper
import java.io.File

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    controller: AppUpdateController
) {
    val update = state.availableUpdate ?: return
    if (!state.showDialog) return

    val context = LocalContext.current
    var canInstall by remember(state.stage, state.downloadedApk) {
        mutableStateOf(AppUpdateManager.canInstallPackages(context))
    }
    var installError by remember(state.stage) { mutableStateOf<String?>(null) }

    fun launchInstaller(apkFile: File) {
        canInstall = AppUpdateManager.canInstallPackages(context)
        if (!canInstall) return
        val started = AppUpdateManager.installApk(context, apkFile)
        if (!started) {
            installError = "No se pudo abrir el instalador de paquetes del sistema."
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canInstall = AppUpdateManager.canInstallPackages(context)
        val apk = state.downloadedApk
        if (canInstall && apk != null && apk.exists()) {
            launchInstaller(apk)
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (state.stage != AppUpdateStage.DOWNLOADING) {
                controller.dismissDialog()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Actualización disponible",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "v${state.currentVersionName} → ${update.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = update.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        val sizeText = AppUpdateVersionHelper.formatBytes(update.assetSizeBytes)
                        if (sizeText.isNotBlank()) {
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (update.releaseNotes.isNotBlank()) {
                    Text(
                        text = "Novedades",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.stage == AppUpdateStage.DOWNLOADING) {
                    val total = state.totalBytes
                    val downloaded = state.downloadedBytes
                    if (total > 0L) {
                        val progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        val pct = (progress * 100f).toInt()
                        Text(
                            text = "Descargando: ${AppUpdateVersionHelper.formatBytes(downloaded)} / ${AppUpdateVersionHelper.formatBytes(total)} ($pct%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Descargando actualización...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.stage == AppUpdateStage.READY_TO_INSTALL && !canInstall) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Habilitá \"Instalar apps desconocidas\" para que Hifa pueda instalar la actualización.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                val err = installError ?: state.errorMessage
                if (!err.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state.stage) {
                AppUpdateStage.DOWNLOADING -> {
                    TextButton(onClick = { controller.cancelDownload() }) {
                        Text("Cancelar descarga")
                    }
                }
                AppUpdateStage.READY_TO_INSTALL -> {
                    val apk = state.downloadedApk
                    if (!canInstall) {
                        Button(
                            onClick = {
                                unknownSourcesLauncher.launch(
                                    AppUpdateManager.createUnknownSourcesSettingsIntent(context)
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Permitir e instalar")
                        }
                    } else if (apk != null) {
                        Button(onClick = { launchInstaller(apk) }) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Instalar ahora")
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = {
                            installError = null
                            controller.startDownloadAndInstall { apkFile ->
                                launchInstaller(apkFile)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.stage == AppUpdateStage.ERROR) "Reintentar" else "Descargar e instalar")
                    }
                }
            }
        },
        dismissButton = {
            if (state.stage != AppUpdateStage.DOWNLOADING) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { controller.skipCurrentUpdateVersion() }) {
                        Text("Omitir")
                    }
                    TextButton(onClick = { controller.dismissDialog() }) {
                        Text("Más tarde")
                    }
                }
            }
        }
    )
}
