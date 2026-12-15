package com.example.hifa.franco.calegari.ui.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.diagnostics.BugReportCategory
import com.example.hifa.franco.calegari.core.diagnostics.BugReportEmailHelper
import com.example.hifa.franco.calegari.core.diagnostics.HifaDiagnosticLog
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncManager
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.theme.HifaTheme
import kotlinx.coroutines.launch

@Composable
fun BugReportScreen(
    repo: HifaRepository,
    user: UserDto?,
    chunkedSyncManager: ChunkedSyncManager?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isOnline by (chunkedSyncManager?.isOnline?.collectAsState()
        ?: remember { mutableStateOf(repo.isOnlineNow()) })
    val syncState by (chunkedSyncManager?.state?.collectAsState()
        ?: remember { mutableStateOf(null) })
    val cacheSummary by (repo.cacheSummaryFlow?.collectAsState()
        ?: remember { mutableStateOf(repo.getCacheSummary()) })

    var logVersion by remember { mutableIntStateOf(0) }
    val capturedErrorsCount = remember(logVersion) { HifaDiagnosticLog.errorCount() }
    val diagnosticPreview = remember(logVersion, isOnline, cacheSummary, syncState?.lastSuccessfulSyncAtMs) {
        HifaDiagnosticLog.buildDeviceDiagnosticText(
            isOnline = isOnline,
            cacheSummary = cacheSummary,
            lastSyncAtMs = syncState?.lastSuccessfulSyncAtMs
        )
    }

    val reporterName = remember(user) {
        user?.let { "${it.first_name} ${it.last_name}".trim() }?.takeIf { it.isNotBlank() }
    }

    BugReportContent(
        recipientEmail = BugReportEmailHelper.BUG_REPORT_EMAIL,
        capturedErrorsCount = capturedErrorsCount,
        diagnosticPreview = diagnosticPreview,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onClearDiagnosticLog = {
            HifaDiagnosticLog.clear()
            logVersion++
            scope.launch {
                snackbarHostState.showSnackbar("Registro de errores locales limpiado.")
            }
        },
        onSendEmail = { category, area, title, description, steps, includeDiagnostics ->
            val subject = BugReportEmailHelper.buildSubject(category, area, title)
            val body = BugReportEmailHelper.buildBody(
                category = category,
                area = area,
                title = title,
                description = description,
                stepsToReproduce = steps,
                reporterName = reporterName,
                reporterEmail = user?.email,
                diagnosticBlock = if (includeDiagnostics) diagnosticPreview else null
            )
            val opened = BugReportEmailHelper.openEmailApp(
                context = context,
                subject = subject,
                body = body
            )
            scope.launch {
                if (opened) {
                    snackbarHostState.showSnackbar("Abriendo tu app de correo hacia ${BugReportEmailHelper.BUG_REPORT_EMAIL}...")
                } else {
                    clipboard.setText(AnnotatedString("Para: ${BugReportEmailHelper.BUG_REPORT_EMAIL}\nAsunto: $subject\n\n$body"))
                    snackbarHostState.showSnackbar("No encontramos una app de correo instalada. Copiamos el reporte al portapapeles.")
                }
            }
        },
        onCopyReport = { category, area, title, description, steps, includeDiagnostics ->
            val subject = BugReportEmailHelper.buildSubject(category, area, title)
            val body = BugReportEmailHelper.buildBody(
                category = category,
                area = area,
                title = title,
                description = description,
                stepsToReproduce = steps,
                reporterName = reporterName,
                reporterEmail = user?.email,
                diagnosticBlock = if (includeDiagnostics) diagnosticPreview else null
            )
            val fullText = "Para: ${BugReportEmailHelper.BUG_REPORT_EMAIL}\nAsunto: $subject\n\n$body"
            clipboard.setText(AnnotatedString(fullText))
            scope.launch {
                snackbarHostState.showSnackbar("Reporte copiado al portapapeles.")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BugReportContent(
    recipientEmail: String,
    capturedErrorsCount: Int,
    diagnosticPreview: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onClearDiagnosticLog: () -> Unit,
    onSendEmail: (
        category: BugReportCategory,
        area: String,
        title: String,
        description: String,
        steps: String,
        includeDiagnostics: Boolean
    ) -> Unit,
    onCopyReport: (
        category: BugReportCategory,
        area: String,
        title: String,
        description: String,
        steps: String,
        includeDiagnostics: Boolean
    ) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(BugReportCategory.BUG) }
    var selectedArea by remember { mutableStateOf(BugReportEmailHelper.AFFECTED_AREAS.first()) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var stepsToReproduce by remember { mutableStateOf("") }
    var includeDiagnostics by remember { mutableStateOf(true) }
    var showDiagnosticDetails by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bug Report y Feedback", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 516.dp)
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (selectedCategory == BugReportCategory.IMPROVEMENT) {
                                Icons.Rounded.TipsAndUpdates
                            } else {
                                Icons.Rounded.BugReport
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Ayúdanos a mejorar Hifa",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            "Se abrirá tu app de correo para enviar el reporte a $recipientEmail",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        HifaBadge(
                            text = if (capturedErrorsCount > 0) {
                                "$capturedErrorsCount error(es) capturados automáticamente"
                            } else {
                                "Diagnóstico técnico listo"
                            }
                        )
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "Tipo de mensaje",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BugReportCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Sección de la app",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BugReportEmailHelper.AFFECTED_AREAS.forEach { area ->
                            FilterChip(
                                selected = selectedArea == area,
                                onClick = { selectedArea = area },
                                label = { Text(area) }
                            )
                        }
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "Detalle del reporte",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            if (validationError != null) validationError = null
                        },
                        label = { Text("Título breve") },
                        placeholder = {
                            Text(
                                if (selectedCategory == BugReportCategory.IMPROVEMENT) {
                                    "Ej: Agregar filtro rápido por supermercado"
                                } else {
                                    "Ej: Error al sincronizar economía sin señal"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = {
                            description = it
                            if (validationError != null) validationError = null
                        },
                        label = {
                            Text(
                                if (selectedCategory == BugReportCategory.IMPROVEMENT) {
                                    "Contanos tu idea o mejora"
                                } else {
                                    "¿Qué ocurrió?"
                                }
                            )
                        },
                        placeholder = {
                            Text("Describe con detalle qué estabas haciendo o qué te gustaría sumar...")
                        },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedCategory == BugReportCategory.BUG || selectedCategory == BugReportCategory.CONNECTION) {
                        OutlinedTextField(
                            value = stepsToReproduce,
                            onValueChange = { stepsToReproduce = it },
                            label = { Text("Pasos para reproducirlo (opcional)") },
                            placeholder = { Text("1. Abrí Economía\n2. Toqué actualizar sin conexión...") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!validationError.isNullOrBlank()) {
                        Text(
                            validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Incluir diagnóstico técnico",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Adjunta versión, dispositivo, estado de caché y los últimos errores capturados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeDiagnostics,
                            onCheckedChange = { includeDiagnostics = it }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = { showDiagnosticDetails = !showDiagnosticDetails },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = if (showDiagnosticDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (showDiagnosticDetails) "Ocultar diagnóstico" else "Ver diagnóstico")
                        }

                        if (capturedErrorsCount > 0) {
                            TextButton(
                                onClick = onClearDiagnosticLog,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Limpiar")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showDiagnosticDetails) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = diagnosticPreview,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        if (title.isBlank() && description.isBlank()) {
                            validationError = "Escribe al menos un título o una breve descripción antes de enviar."
                        } else {
                            validationError = null
                            onSendEmail(
                                selectedCategory,
                                selectedArea,
                                title,
                                description,
                                stepsToReproduce,
                                includeDiagnostics
                            )
                        }
                    },
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir app de correo")
                }

                OutlinedButton(
                    onClick = {
                        onCopyReport(
                            selectedCategory,
                            selectedArea,
                            title,
                            description,
                            stepsToReproduce,
                            includeDiagnostics
                        )
                    },
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Copiar reporte")
                }
            }

            Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Preview(name = "Bug Report - Claro", showSystemUi = true)
@Composable
private fun BugReportLightPreview() {
    HifaTheme(themePreference = "light") {
        BugReportContent(
            recipientEmail = BugReportEmailHelper.BUG_REPORT_EMAIL,
            capturedErrorsCount = 2,
            diagnosticPreview = """
                --- Diagnóstico técnico Hifa ---
                App: v1.0.5 (build 6)
                Conectividad: En línea
                Caché local: 12 entradas (148 KB)
                Eventos / errores recientes (2):
                - [2026-12-14 15:10:02] ERROR (NET:economy): timeout
            """.trimIndent(),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onClearDiagnosticLog = {},
            onSendEmail = { _, _, _, _, _, _ -> },
            onCopyReport = { _, _, _, _, _, _ -> }
        )
    }
}

@Preview(name = "Bug Report - Oscuro", showSystemUi = true)
@Composable
private fun BugReportDarkPreview() {
    HifaTheme(themePreference = "dark") {
        BugReportContent(
            recipientEmail = BugReportEmailHelper.BUG_REPORT_EMAIL,
            capturedErrorsCount = 0,
            diagnosticPreview = """
                --- Diagnóstico técnico Hifa ---
                App: v1.0.5 (build 6)
                Conectividad: Sin conexión (modo caché)
                Caché local: 8 entradas (92 KB)
            """.trimIndent(),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onClearDiagnosticLog = {},
            onSendEmail = { _, _, _, _, _, _ -> },
            onCopyReport = { _, _, _, _, _, _ -> }
        )
    }
}
