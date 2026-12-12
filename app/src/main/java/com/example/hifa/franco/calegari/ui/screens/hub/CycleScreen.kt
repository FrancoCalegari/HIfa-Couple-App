package com.example.hifa.franco.calegari.ui.screens.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CycleLogDto
import com.example.hifa.franco.calegari.data.model.CycleLogRequest
import com.example.hifa.franco.calegari.data.model.CycleResponse
import com.example.hifa.franco.calegari.data.model.CycleSettingsRequest
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.HifaBrandLight
import com.example.hifa.franco.calegari.ui.theme.HifaDanger
import com.example.hifa.franco.calegari.ui.theme.HifaLogoTeal
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import com.example.hifa.franco.calegari.ui.theme.HifaWarning
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private val contraceptiveMethods = listOf(
    "pastillas_28" to "Pastillas 28 (21+7)",
    "pastillas_24_4" to "Pastillas 28 (24+4)",
    "pastillas_21" to "Pastillas 21",
    "diu_hormonal" to "DIU Hormonal",
    "diu_cobre" to "DIU de Cobre",
    "implante" to "Implante",
    "inyeccion" to "Inyección",
    "parche" to "Parche",
    "preservativo" to "Preservativo",
    "ritmo_natural" to "Ritmo / Natural",
    "ninguno" to "Sin método"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleScreen(
    repo: HifaRepository,
    onBack: () -> Unit
) {
    var currentMonth by remember { mutableStateOf(currentMonthIso()) }
    var cycleData by remember { mutableStateOf<CycleResponse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    var selectedDayDate by remember { mutableStateOf<String?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    suspend fun load(month: String = currentMonth) {
        isLoading = true
        error = null
        when (val res = repo.getCycle(month)) {
            is ApiResult.Success -> cycleData = res.data
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(currentMonth) { load(currentMonth) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ciclo Menstrual", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Configurar ciclo")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading && cycleData == null) {
            HifaLoadingBox("Cargando ciclo...", Modifier.padding(padding))
        } else {
            val data = cycleData ?: CycleResponse()
            val logsByDate = remember(data.logs) { data.logs.associateBy { it.date } }
            val today = remember { todayIsoDate() }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                HifaErrorBanner(message = error, onDismiss = { error = null })

                // Calibration banner / Algorithmic summary
                if (data.analysis.algorithmActive) {
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HifaBadge(
                                    text = "Algoritmo Activo (${data.analysis.cyclesRecorded} ciclos)",
                                    containerColor = HifaSuccess.copy(alpha = 0.16f),
                                    contentColor = HifaSuccess
                                )
                                Text(
                                    data.analysis.regularity,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (data.projections.nextPeriodStart.isNotBlank()) {
                                    "Próximo período: ${data.projections.nextPeriodStart} al ${data.projections.nextPeriodEnd}"
                                } else {
                                    "Registra un inicio de período para activar proyecciones"
                                },
                                fontWeight = FontWeight.Medium
                            )
                            if (data.projections.ovulationDate.isNotBlank()) {
                                Text("Ovulación estimada: ${data.projections.ovulationDate}", style = MaterialTheme.typography.bodySmall)
                                Text("Ventana fértil: ${data.projections.fertileWindow}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    if (data.settings.showCalibrationBanner) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = HifaWarning.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    HifaBadge(
                                        text = "Calibración (${data.analysis.cyclesRecorded}/3 ciclos)",
                                        containerColor = HifaWarning.copy(alpha = 0.22f),
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                repo.setCycleCalibrationBannerVisible(false)
                                                load()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Ocultar", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Text(
                                    "Período de aprendizaje en curso",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "El algoritmo requiere al menos 3 ciclos menstruales para calcular con precisión estadística las próximas fechas de menstruación y ovulación.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(
                                    progress = { (data.analysis.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                                OutlinedButton(
                                    onClick = { showSettingsDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cargar Períodos Anteriores")
                                }
                            }
                        }
                    }

                    // Basic projections summary when calibration is not ready yet
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Proyección Estimada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (data.projections.nextPeriodStart.isNotBlank()) {
                                    "Próximo período: ${data.projections.nextPeriodStart} al ${data.projections.nextPeriodEnd}"
                                } else {
                                    "Registra un inicio de período para activar proyecciones"
                                },
                                fontWeight = FontWeight.Medium
                            )
                            if (data.projections.ovulationDate.isNotBlank()) {
                                Text("Ovulación estimada: ${data.projections.ovulationDate}", style = MaterialTheme.typography.bodySmall)
                                Text("Ventana fértil: ${data.projections.fertileWindow}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                // Month switcher
                Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(onClick = { currentMonth = shiftMonth(currentMonth, -1) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mes anterior")
                            }
                            Text(
                                text = currentMonth,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { currentMonth = shiftMonth(currentMonth, 1) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Mes siguiente")
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { currentMonth = currentMonthIso() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hoy")
                            }
                            Button(
                                onClick = { selectedDayDate = today },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Registrar Hoy")
                            }
                        }

                        if (!data.analysis.algorithmActive && !data.settings.showCalibrationBanner) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        repo.setCycleCalibrationBannerVisible(true)
                                        load()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Icon(Icons.Rounded.HourglassBottom, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ver calibración (${data.analysis.cyclesRecorded}/3)")
                            }
                        }

                        // Day headers
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("L", "M", "X", "J", "V", "S", "D").forEach { d ->
                                Text(
                                    text = d,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))

                        val (startOffset, daysInMonth) = monthGridInfo(currentMonth)
                        val totalCells = startOffset + daysInMonth
                        val rows = (totalCells + 6) / 7

                        for (r in 0 until rows) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            ) {
                                for (c in 0 until 7) {
                                    val idx = r * 7 + c
                                    val dayNum = idx - startOffset + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val dateStr = String.format(Locale.US, "%s-%02d", currentMonth, dayNum)
                                        val log = logsByDate[dateStr]
                                        val isToday = dateStr == today
                                        val isPredPeriod = data.projections.upcomingCycles.any {
                                            dateStr >= it.periodStart && dateStr <= it.periodEnd
                                        }
                                        val isPredOvul = data.projections.upcomingCycles.any { dateStr == it.ovulationDate }
                                        val isPredFertile = data.projections.upcomingCycles.any {
                                            dateStr >= it.fertileStart && dateStr <= it.fertileEnd
                                        }

                                        val bgColor = when {
                                            log != null && log.flow != "ninguno" -> HifaBrandLight.copy(alpha = 0.28f)
                                            isPredPeriod -> HifaBrandLight.copy(alpha = 0.12f)
                                            isPredOvul -> HifaLogoTeal.copy(alpha = 0.25f)
                                            isPredFertile -> HifaLogoTeal.copy(alpha = 0.11f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bgColor)
                                                .then(
                                                    if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                                    else Modifier
                                                )
                                                .clickable { selectedDayDate = dateStr }
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                                modifier = Modifier.align(Alignment.TopStart)
                                            )
                                            if (!log?.notes.isNullOrBlank()) {
                                                Text(
                                                    text = "•",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.align(Alignment.TopEnd)
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.align(Alignment.BottomCenter)
                                            ) {
                                                if (log?.is_period_start == 1) {
                                                    Text("★", color = HifaBrandLight, style = MaterialTheme.typography.labelSmall)
                                                }
                                                if (log != null && log.flow != "ninguno") {
                                                    Text("🩸", style = MaterialTheme.typography.labelSmall)
                                                }
                                                if (log?.intimacy == 1) {
                                                    Text("🔥", style = MaterialTheme.typography.labelSmall)
                                                }
                                                when (log?.contraceptive) {
                                                    "tomado" -> Text("✓", color = HifaSuccess, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                    "doble" -> Text("×2", color = HifaWarning, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelSmall)
                                                    "olvidado" -> Text("✕", color = HifaDanger, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                    "placebo" -> Text("P", color = HifaWarning, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f).height(52.dp))
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            "★ Inicio · 🩸 Flujo · 🔥 Intimidad · ✓ Tomada · ×2 Pastilla doble · ✕ Olvidada · P Placebo · • Notas",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Upcoming cycles list
                if (data.projections.upcomingCycles.isNotEmpty()) {
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Próximos Ciclos Estimados", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            data.projections.upcomingCycles.forEach { uc ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            "Ciclo #${uc.cycleNumber}: ${uc.periodStart} → ${uc.periodEnd}",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "Ovulación: ${uc.ovulationDate} · Fértil: ${uc.fertileStart} → ${uc.fertileEnd}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedDayDate != null) {
        val dateStr = selectedDayDate!!
        val existing = cycleData?.logs?.find { it.date == dateStr }
        CycleDayDialog(
            date = dateStr,
            existing = existing,
            onDismiss = { selectedDayDate = null },
            onSave = { req ->
                scope.launch {
                    repo.saveCycleLog(req)
                    selectedDayDate = null
                    load()
                }
            },
            onDelete = {
                scope.launch {
                    repo.deleteCycleLog(dateStr)
                    selectedDayDate = null
                    load()
                }
            }
        )
    }

    if (showSettingsDialog) {
        val st = cycleData?.settings
        var method by remember { mutableStateOf(st?.contraceptive_method ?: "pastillas_28") }
        var cycleDays by remember { mutableStateOf((st?.cycleDays ?: 28).toString()) }
        var periodDays by remember { mutableStateOf((st?.periodDays ?: 5).toString()) }
        var lastStart by remember { mutableStateOf(st?.lastStart ?: "") }
        var historyRaw by remember { mutableStateOf((st?.history ?: emptyList()).joinToString(", ")) }
        var notes by remember { mutableStateOf(st?.notes ?: "") }
        var showCalibrationBanner by remember { mutableStateOf(st?.showCalibrationBanner ?: true) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("Configurar Ciclo") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    DatePickerField(label = "Último inicio", value = lastStart, onValueChange = { lastStart = it })
                    OutlinedTextField(
                        value = historyRaw,
                        onValueChange = { historyRaw = it },
                        label = { Text("Historial de inicios anteriores (coma)") },
                        placeholder = { Text("Ej: 2026-08-14, 2026-09-11, 2026-10-09") },
                        supportingText = { Text("Con 3 fechas pasadas activas el algoritmo predictivo de inmediato.") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cycleDays,
                            onValueChange = { cycleDays = it.filter { c -> c.isDigit() } },
                            label = { Text("Días ciclo") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = periodDays,
                            onValueChange = { periodDays = it.filter { c -> c.isDigit() } },
                            label = { Text("Días sangrado") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Método anticonceptivo", style = MaterialTheme.typography.labelMedium)
                    contraceptiveMethods.forEach { (k, lbl) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { method = k }
                        ) {
                            RadioButton(selected = method == k, onClick = { method = k })
                            Text(lbl, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notas") }, modifier = Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCalibrationBanner = !showCalibrationBanner }
                    ) {
                        Checkbox(
                            checked = showCalibrationBanner,
                            onCheckedChange = { showCalibrationBanner = it }
                        )
                        Text(
                            "Mostrar cartel de \"Calibración Algorítmica\"",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
                    val parsedHistory = historyRaw
                        .split(",")
                        .map { it.trim() }
                        .filter { dateRegex.matches(it) }
                    scope.launch {
                        repo.updateCycleSettings(
                            CycleSettingsRequest(
                                contraceptive_method = method,
                                cycleDays = cycleDays.toIntOrNull() ?: 28,
                                periodDays = periodDays.toIntOrNull() ?: 5,
                                lastStart = lastStart,
                                notes = notes,
                                showCalibrationBanner = showCalibrationBanner,
                                history = parsedHistory
                            )
                        )
                        showSettingsDialog = false
                        load()
                    }
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showSettingsDialog = false }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CycleDayDialog(
    date: String,
    existing: CycleLogDto?,
    onDismiss: () -> Unit,
    onSave: (CycleLogRequest) -> Unit,
    onDelete: () -> Unit
) {
    var flow by remember { mutableStateOf(existing?.flow ?: "ninguno") }
    var contraceptive by remember { mutableStateOf(existing?.contraceptive ?: "") }
    var intimacy by remember { mutableStateOf(existing?.intimacy == 1) }
    var isPeriodStart by remember { mutableStateOf(existing?.is_period_start == 1) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registro $date") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Flujo menstrual", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("ninguno", "ligero", "moderado", "abundante").forEach { f ->
                        FilterChip(selected = flow == f, onClick = { flow = f }, label = { Text(f) })
                    }
                }

                Text("Anticonceptivo", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "" to "N/A",
                        "tomado" to "Tomado",
                        "doble" to "Pastilla doble (×2)",
                        "olvidado" to "Olvidado",
                        "placebo" to "Placebo"
                    ).forEach { (k, lbl) ->
                        FilterChip(selected = contraceptive == k, onClick = { contraceptive = k }, label = { Text(lbl) })
                    }
                }
                Text(
                    "Usa Pastilla doble (×2) cuando ese día se tomaron dos pastillas por olvido en días anteriores.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = intimacy, onCheckedChange = { intimacy = it })
                    Text("Intimidad 🔥")
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = isPeriodStart, onCheckedChange = { isPeriodStart = it })
                    Text("Inicio de período ★")
                }

                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Síntomas / Notas") }, modifier = Modifier.fillMaxWidth())

                if (existing != null) {
                    TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text("Borrar registro de este día")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    CycleLogRequest(
                        date = date,
                        contraceptive = contraceptive,
                        intimacy = intimacy,
                        flow = flow,
                        is_period_start = isPeriodStart,
                        notes = notes
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun shiftMonth(monthStr: String, delta: Int): String {
    val parts = monthStr.split("-")
    val y = parts[0].toIntOrNull() ?: 2026
    val m = parts[1].toIntOrNull() ?: 1
    val cal = Calendar.getInstance().apply {
        set(y, m - 1, 1)
        add(Calendar.MONTH, delta)
    }
    return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
}

private fun monthGridInfo(monthStr: String): Pair<Int, Int> {
    val parts = monthStr.split("-")
    val y = parts[0].toIntOrNull() ?: 2026
    val m = parts[1].toIntOrNull() ?: 1
    val cal = Calendar.getInstance().apply {
        set(y, m - 1, 1)
    }
    val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2 .. Sat=7
    val startOffset = (dow + 5) % 7 // Mon=0 .. Sun=6
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return startOffset to daysInMonth
}
