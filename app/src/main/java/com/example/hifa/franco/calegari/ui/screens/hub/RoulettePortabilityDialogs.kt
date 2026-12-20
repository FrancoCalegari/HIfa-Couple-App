package com.example.hifa.franco.calegari.ui.screens.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.RouletteDto
import com.example.hifa.franco.calegari.data.model.RouletteExportResponse
import com.example.hifa.franco.calegari.data.model.RouletteImportCommitItem
import com.example.hifa.franco.calegari.data.model.RouletteImportCommitResponse
import com.example.hifa.franco.calegari.data.model.RouletteImportFileDto
import com.example.hifa.franco.calegari.data.model.RouletteImportPreviewResponse
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object RoulettePortabilityUtils {
    const val PROVIDER_AUTO = "auto"
    const val PROVIDER_HIFA = "hifa"
    const val PROVIDER_DECISION_ROULETTE = "decision_roulette"

    const val FORMAT_HIFA = "hifa"
    const val FORMAT_TDR = "tdr"

    const val STRATEGY_SKIP = "skip"
    const val STRATEGY_RENAME = "rename"
    const val STRATEGY_OVERWRITE = "overwrite"

    const val MAX_IMPORT_FILES = 20
    const val MAX_IMPORT_FILE_BYTES = 2 * 1024 * 1024 // 2 MB por archivo

    fun providerLabel(provider: String): String = when (provider.lowercase()) {
        PROVIDER_DECISION_ROULETTE, FORMAT_TDR -> "Decision Roulette (.tdr)"
        PROVIDER_HIFA -> "Hifa (.json)"
        else -> "Auto (Hifa / Decision Roulette)"
    }

    fun providerHint(provider: String): String = when (provider.lowercase()) {
        PROVIDER_DECISION_ROULETTE ->
            "Formato Decision Roulette (.tdr): decodifica automáticamente el nombre, el orden y las opciones en Base64 UTF-8 (incluyendo colores)."
        PROVIDER_HIFA ->
            "Formato Hifa (.json): compatible con respaldos de 1 ruleta o varias ruletas exportadas desde Hifa (web o Android)."
        else ->
            "Detecta automáticamente si el archivo o texto es un respaldo de Hifa (.json) o de la app Decision Roulette (.tdr)."
    }

    fun exportHint(format: String, singleRoulette: Boolean): String = when {
        format.equals(FORMAT_TDR, ignoreCase = true) ->
            "Exporta una ruleta individual al formato .tdr (Base64 UTF-8) compatible con la app Decision Roulette."
        singleRoulette ->
            "Exporta la ruleta seleccionada en formato JSON nativo de Hifa (importable en web y Android)."
        else ->
            "Exporta todas tus ruletas guardadas en un único archivo JSON nativo de Hifa para respaldar o compartir."
    }

    fun duplicateStrategyLabel(strategy: String): String = when (strategy.lowercase()) {
        STRATEGY_RENAME -> "Renombrar (ej. (2))"
        STRATEGY_OVERWRITE -> "Sobrescribir existente"
        else -> "Omitir duplicadas"
    }

    fun shareMimeType(rawMimeType: String, format: String): String {
        val base = rawMimeType.substringBefore(';').trim()
        if (base.isNotEmpty()) return base
        return if (format.equals(FORMAT_TDR, ignoreCase = true)) "text/plain" else "application/json"
    }

    fun formatCommitSummary(res: RouletteImportCommitResponse): String {
        if (res.deduplicated) {
            return "Importación ya procesada anteriormente (${res.createdCount} creada(s), ${res.updatedCount} actualizada(s), ${res.skippedCount} omitida(s))."
        }
        return "Importación completada: ${res.createdCount} creada(s), ${res.updatedCount} actualizada(s), ${res.skippedCount} omitida(s)."
    }

    fun parseHexColorOrNull(hex: String): Color? {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLongOrNull(16) ?: return null
        return when (cleaned.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> null
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri, fallbackIndex: Int): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)?.trim()
                    if (!name.isNullOrEmpty()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "archivo_${fallbackIndex + 1}.txt"
}

private suspend fun readImportFiles(context: Context, uris: List<Uri>): Pair<List<RouletteImportFileDto>, String?> =
    withContext(Dispatchers.IO) {
        val limited = uris.take(RoulettePortabilityUtils.MAX_IMPORT_FILES)
        val loaded = mutableListOf<RouletteImportFileDto>()
        var warning: String? = null
        if (uris.size > RoulettePortabilityUtils.MAX_IMPORT_FILES) {
            warning = "Se seleccionaron ${uris.size} archivos; se analizarán los primeros ${RoulettePortabilityUtils.MAX_IMPORT_FILES}."
        }
        limited.forEachIndexed { idx, uri ->
            val filename = queryDisplayName(context, uri, idx)
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    if (bytes.size > RoulettePortabilityUtils.MAX_IMPORT_FILE_BYTES) {
                        throw IllegalArgumentException("El archivo $filename supera el límite de 2 MB.")
                    }
                    bytes.toString(Charsets.UTF_8)
                }
            }.getOrElse { err ->
                warning = err.message ?: "No se pudo leer el archivo $filename."
                null
            }
            if (!content.isNullOrBlank()) {
                loaded.add(RouletteImportFileDto(filename = filename, content = content))
            }
        }
        loaded to warning
    }

private fun shareExportedRouletteFile(context: Context, export: RouletteExportResponse): Result<Unit> = runCatching {
    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = export.filename
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .ifBlank { if (export.format == RoulettePortabilityUtils.FORMAT_TDR) "ruleta.tdr" else "hifa-ruletas.json" }
    val outFile = File(exportsDir, safeName)
    outFile.writeText(export.content, Charsets.UTF_8)

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val mime = RoulettePortabilityUtils.shareMimeType(export.mimeType, export.format)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, safeName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(sendIntent, "Compartir $safeName").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouletteExportDialog(
    repo: HifaRepository,
    roulettes: List<RouletteDto>,
    initialRouletteId: Int?,
    onDismiss: () -> Unit,
    onExportFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFormat by remember { mutableStateOf(RoulettePortabilityUtils.FORMAT_HIFA) }
    var selectedRouletteId by remember(initialRouletteId) { mutableStateOf(initialRouletteId) }
    var isExporting by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var pendingSaveExport by remember { mutableStateOf<RouletteExportResponse?>(null) }

    // Al cambiar a .tdr (Decision Roulette), obligar a elegir 1 ruleta individual
    LaunchedEffect(selectedFormat, roulettes) {
        if (selectedFormat == RoulettePortabilityUtils.FORMAT_TDR && selectedRouletteId == null) {
            selectedRouletteId = roulettes.firstOrNull()?.id
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val payload = pendingSaveExport
        pendingSaveExport = null
        if (uri == null || payload == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.content.toByteArray(Charsets.UTF_8))
                    } ?: error("No se pudo abrir el archivo de destino.")
                }
            }
            saved.onSuccess {
                onExportFeedback("Exportado correctamente: ${payload.filename}")
                onDismiss()
            }.onFailure { err ->
                localError = err.message ?: "No se pudo guardar el archivo."
            }
        }
    }

    fun runExport(action: String) {
        if (isExporting) return
        val targetId = if (selectedFormat == RoulettePortabilityUtils.FORMAT_TDR) {
            selectedRouletteId ?: roulettes.firstOrNull()?.id
        } else {
            selectedRouletteId
        }
        if (selectedFormat == RoulettePortabilityUtils.FORMAT_TDR && targetId == null) {
            localError = "Selecciona una ruleta para exportar en formato .tdr."
            return
        }
        scope.launch {
            isExporting = true
            localError = null
            try {
                when (val res = repo.exportRoulettes(format = selectedFormat, id = targetId)) {
                    is ApiResult.Success -> {
                        val data = res.data
                        when (action) {
                            "save" -> {
                                pendingSaveExport = data
                                createDocumentLauncher.launch(
                                    data.filename.ifBlank {
                                        if (selectedFormat == RoulettePortabilityUtils.FORMAT_TDR) "ruleta.tdr" else "hifa-ruletas.json"
                                    }
                                )
                            }
                            "share" -> {
                                shareExportedRouletteFile(context, data)
                                    .onSuccess {
                                        onExportFeedback("Archivo listo para compartir: ${data.filename}")
                                        onDismiss()
                                    }
                                    .onFailure { err ->
                                        localError = err.message ?: "No se pudo compartir el archivo."
                                    }
                            }
                            "copy" -> {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(data.filename, data.content))
                                onExportFeedback("Contenido copiado al portapapeles (${data.filename}).")
                                onDismiss()
                            }
                        }
                    }
                    is ApiResult.Error -> localError = res.message
                }
            } finally {
                isExporting = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        icon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
        title = { Text("Exportar Ruletas", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Proveedor / Formato", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedFormat == RoulettePortabilityUtils.FORMAT_HIFA,
                        enabled = !isExporting,
                        onClick = { selectedFormat = RoulettePortabilityUtils.FORMAT_HIFA },
                        label = { Text("Hifa (.json)") }
                    )
                    FilterChip(
                        selected = selectedFormat == RoulettePortabilityUtils.FORMAT_TDR,
                        enabled = !isExporting,
                        onClick = { selectedFormat = RoulettePortabilityUtils.FORMAT_TDR },
                        label = { Text("Decision Roulette (.tdr)") }
                    )
                }

                Text(
                    text = RoulettePortabilityUtils.exportHint(
                        format = selectedFormat,
                        singleRoulette = selectedRouletteId != null
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Text("¿Qué ruleta exportar?", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedFormat == RoulettePortabilityUtils.FORMAT_HIFA) {
                        FilterChip(
                            selected = selectedRouletteId == null,
                            enabled = !isExporting,
                            onClick = { selectedRouletteId = null },
                            label = { Text("Todas (${roulettes.size})") }
                        )
                    }
                    roulettes.forEach { r ->
                        FilterChip(
                            selected = selectedRouletteId == r.id,
                            enabled = !isExporting,
                            onClick = { selectedRouletteId = r.id },
                            label = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Generando exportación...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { runExport("save") },
                        enabled = !isExporting && roulettes.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar archivo")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = { runExport("share") },
                            enabled = !isExporting && roulettes.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Compartir")
                        }
                        OutlinedButton(
                            onClick = { runExport("copy") },
                            enabled = !isExporting && roulettes.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copiar")
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(enabled = !isExporting, onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouletteImportDialog(
    repo: HifaRepository,
    onDismiss: () -> Unit,
    onImportSuccess: (RouletteImportCommitResponse) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedProvider by remember { mutableStateOf(RoulettePortabilityUtils.PROVIDER_AUTO) }
    var rawText by remember { mutableStateOf("") }
    var loadedFiles by remember { mutableStateOf<List<RouletteImportFileDto>>(emptyList()) }

    var preview by remember { mutableStateOf<RouletteImportPreviewResponse?>(null) }
    val includedMap = remember { mutableStateMapOf<Int, Boolean>() }
    var duplicateStrategy by remember { mutableStateOf(RoulettePortabilityUtils.STRATEGY_SKIP) }
    var commitIdempotencyKey by remember { mutableStateOf(UUID.randomUUID().toString()) }

    var isPreviewing by remember { mutableStateOf(false) }
    var isCommitting by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var localWarning by remember { mutableStateOf<String?>(null) }

    fun runPreview(filesToUse: List<RouletteImportFileDto>, textToUse: String, providerToUse: String) {
        if (isPreviewing || isCommitting) return
        val trimmedText = textToUse.trim()
        if (filesToUse.isEmpty() && trimmedText.isEmpty()) {
            localError = "Selecciona uno o más archivos (.json / .tdr) o pega el contenido para analizar."
            return
        }
        scope.launch {
            isPreviewing = true
            localError = null
            try {
                val res = if (filesToUse.isNotEmpty()) {
                    repo.previewRouletteImport(
                        provider = providerToUse,
                        files = filesToUse
                    )
                } else {
                    val guessedName = when (providerToUse) {
                        RoulettePortabilityUtils.PROVIDER_DECISION_ROULETTE -> "import.tdr"
                        RoulettePortabilityUtils.PROVIDER_HIFA -> "import.json"
                        else -> if (trimmedText.startsWith("{") || trimmedText.startsWith("[")) "import.json" else "import.tdr"
                    }
                    repo.previewRouletteImport(
                        provider = providerToUse,
                        filename = guessedName,
                        content = trimmedText
                    )
                }
                when (res) {
                    is ApiResult.Success -> {
                        preview = res.data
                        includedMap.clear()
                        res.data.items.forEachIndexed { idx, item ->
                            includedMap[idx] = item.valid
                        }
                        commitIdempotencyKey = UUID.randomUUID().toString()
                    }
                    is ApiResult.Error -> {
                        preview = null
                        localError = res.message
                    }
                }
            } finally {
                isPreviewing = false
            }
        }
    }

    val openFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            localError = null
            localWarning = null
            val (files, warn) = readImportFiles(context, uris)
            localWarning = warn
            if (files.isEmpty()) {
                localError = warn ?: "No se pudo leer contenido válido de los archivos seleccionados."
            } else {
                loadedFiles = files
                rawText = ""
                runPreview(files, "", selectedProvider)
            }
        }
    }

    val busy = isPreviewing || isCommitting
    val selectedCommitItems = remember(preview, includedMap.toMap()) {
        preview?.items?.mapIndexedNotNull { idx, item ->
            if (item.valid && includedMap[idx] == true) {
                RouletteImportCommitItem(included = true, name = item.name, options = item.options)
            } else {
                null
            }
        }.orEmpty()
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
        title = { Text("Importar Ruletas", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Proveedor", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        RoulettePortabilityUtils.PROVIDER_AUTO to "Auto",
                        RoulettePortabilityUtils.PROVIDER_HIFA to "Hifa (.json)",
                        RoulettePortabilityUtils.PROVIDER_DECISION_ROULETTE to "Decision Roulette (.tdr)"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = selectedProvider == key,
                            enabled = !busy,
                            onClick = {
                                selectedProvider = key
                                preview = null
                                localError = null
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Text(
                    text = RoulettePortabilityUtils.providerHint(selectedProvider),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = { openFilesLauncher.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Elegir archivo(s)")
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clipText.isNotBlank()) {
                                loadedFiles = emptyList()
                                rawText = clipText
                                localError = null
                                runPreview(emptyList(), clipText, selectedProvider)
                            } else {
                                localError = "El portapapeles está vacío."
                            }
                        },
                        enabled = !busy
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pegar")
                    }
                }

                if (loadedFiles.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${loadedFiles.size} archivo(s) cargado(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    loadedFiles.joinToString(", ") { it.filename },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                enabled = !busy,
                                onClick = {
                                    loadedFiles = emptyList()
                                    preview = null
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar archivos")
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = {
                            rawText = it
                            preview = null
                        },
                        enabled = !busy,
                        label = { Text("O pega aquí el JSON / .tdr") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (rawText.isNotBlank() && preview == null) {
                        FilledTonalButton(
                            onClick = { runPreview(emptyList(), rawText, selectedProvider) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analizar y previsualizar")
                        }
                    }
                }

                if (!localWarning.isNullOrBlank()) {
                    Text(
                        text = localWarning!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isPreviewing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Analizando archivo...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                preview?.let { prev ->
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Vista previa (${prev.summary.validCount}/${prev.summary.total})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        AssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text(RoulettePortabilityUtils.providerLabel(prev.provider)) }
                        )
                    }

                    prev.items.forEachIndexed { idx, item ->
                        val checked = includedMap[idx] == true
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.valid) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth().padding(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !busy && item.valid,
                                    onCheckedChange = { includedMap[idx] = it }
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f).padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = item.name.ifBlank { "(Sin nombre)" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${item.options.size} opciones: ${item.options.take(4).joinToString(" · ")}${if (item.options.size > 4) "…" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val colors = item.meta?.colors.orEmpty()
                                    if (colors.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            colors.take(8).forEach { hex ->
                                                RoulettePortabilityUtils.parseHexColorOrNull(hex)?.let { c ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(c)
                                                            .border(0.5.dp, Color.Black.copy(alpha = 0.25f), CircleShape)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (item.duplicateOfId != null) {
                                        val dupLabel = if (item.duplicateKind == "exact") {
                                            "Ya existe exactamente igual (${item.duplicateOfName ?: item.name})"
                                        } else {
                                            "Ya existe una ruleta llamada \"${item.duplicateOfName ?: item.name}\""
                                        }
                                        Text(
                                            text = dupLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (!item.valid && !item.error.isNullOrBlank()) {
                                        Text(
                                            text = item.error,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (prev.summary.duplicateCount > 0 || prev.summary.validCount > 0) {
                        Text(
                            "Si ya existe una ruleta con el mismo nombre:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                RoulettePortabilityUtils.STRATEGY_SKIP,
                                RoulettePortabilityUtils.STRATEGY_RENAME,
                                RoulettePortabilityUtils.STRATEGY_OVERWRITE
                            ).forEach { strategy ->
                                FilterChip(
                                    selected = duplicateStrategy == strategy,
                                    enabled = !busy,
                                    onClick = { duplicateStrategy = strategy },
                                    label = { Text(RoulettePortabilityUtils.duplicateStrategyLabel(strategy)) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy || selectedCommitItems.isEmpty()) return@Button
                    scope.launch {
                        isCommitting = true
                        localError = null
                        try {
                            when (
                                val res = repo.commitRouletteImport(
                                    roulettes = selectedCommitItems,
                                    duplicateStrategy = duplicateStrategy,
                                    idempotencyKey = commitIdempotencyKey
                                )
                            ) {
                                is ApiResult.Success -> onImportSuccess(res.data)
                                is ApiResult.Error -> localError = res.message
                            }
                        } finally {
                            isCommitting = false
                        }
                    }
                },
                enabled = !busy && selectedCommitItems.isNotEmpty()
            ) {
                if (isCommitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Importando...")
                } else {
                    Text("Importar (${selectedCommitItems.size})")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
