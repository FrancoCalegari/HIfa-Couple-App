package com.example.hifa.franco.calegari.ui.screens.hub

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CreateGoalRequest
import com.example.hifa.franco.calegari.data.model.GoalDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    repo: HifaRepository,
    currency: String,
    onBack: () -> Unit
) {
    var goals by remember { mutableStateOf<List<GoalDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var monetaryAddGoal by remember { mutableStateOf<GoalDto?>(null) }
    var confirmDeleteGoal by remember { mutableStateOf<GoalDto?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowMillis = System.currentTimeMillis()
        }
    }

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getGoals()) {
            is ApiResult.Success -> goals = res.data.goals
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Metas y Proyectos", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { load() } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Nueva meta")
            }
        }
    ) { padding ->
        if (isLoading && goals.isEmpty()) {
            HifaLoadingBox("Cargando metas...", Modifier.padding(padding))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                if (!error.isNullOrBlank()) {
                    item { HifaErrorBanner(message = error, onDismiss = { error = null }) }
                }

                if (goals.isEmpty()) {
                    item {
                        Text("No hay metas todavía. Toca + para crear una.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(goals, key = { it.id }) { g ->
                        val typeLabel = when (g.goal_type) {
                            "monetary" -> "Monetaria"
                            "habit" -> "Rutina (${g.frequency})"
                            else -> "Cuenta Regresiva"
                        }
                        val pct = if (g.finished == 1) 1f
                        else if (g.goal_type == "time") computeTimeFraction(g.created_at, g.target_date, nowMillis)
                        else (g.current_value / g.target_value.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

                        Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        HifaBadge(text = typeLabel)
                                        if (g.finished == 1) {
                                            HifaBadge(
                                                text = "Finalizado ✓",
                                                containerColor = HifaSuccess.copy(alpha = 0.2f),
                                                contentColor = HifaSuccess
                                            )
                                        }
                                    }
                                    IconButton(onClick = { confirmDeleteGoal = g }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                    }
                                }

                                Text(g.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (g.description.isNotBlank()) {
                                    Text(g.description, style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier.fillMaxWidth().height(8.dp)
                                )
                                Spacer(Modifier.height(8.dp))

                                when (g.goal_type) {
                                    "monetary" -> {
                                        Text(
                                            "Ahorrado: ${formatMoney(g.current_value, currency)} / ${formatMoney(g.target_value, currency)} (${(pct * 100).toInt()}%)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    "habit" -> {
                                        Text(
                                            "Progreso: ${g.current_value.toInt()} / ${g.target_value.toInt()} (${g.frequency})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    else -> {
                                        val countdownText = if (g.finished == 1) {
                                            "¡Proyecto Finalizado!"
                                        } else {
                                            formatCountdown(g.target_date, nowMillis)
                                        }
                                        Text(
                                            text = countdownText,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (g.finished == 0) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (g.goal_type == "monetary") {
                                            Button(onClick = { monetaryAddGoal = g }) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Sumar aporte")
                                            }
                                        } else if (g.goal_type == "habit") {
                                            Button(onClick = {
                                                scope.launch {
                                                    repo.addGoalProgress(g.id, 1.0)
                                                    load()
                                                }
                                            }) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Cumplí hoy")
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                repo.finishGoal(g.id)
                                                load()
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Finalizar")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var goalType by remember { mutableStateOf("monetary") }
        var targetValText by remember { mutableStateOf("100") }
        var frequency by remember { mutableStateOf("diaria") }
        var targetDate by remember { mutableStateOf(nowIsoDateTime()) }
        var description by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Nueva Meta / Proyecto") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("monetary" to "Monetaria", "habit" to "Rutina", "time" to "Tiempo").forEach { (k, lbl) ->
                            FilterChip(selected = goalType == k, onClick = { goalType = k }, label = { Text(lbl) })
                        }
                    }
                    if (goalType != "time") {
                        OutlinedTextField(
                            value = targetValText,
                            onValueChange = { targetValText = it },
                            label = { Text(if (goalType == "monetary") "Meta en dinero *" else "Cantidad de cumplimientos *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (goalType == "habit") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("diaria", "semanal", "mensual", "anual").forEach { f ->
                                FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f) })
                            }
                        }
                    }
                    if (goalType == "time") {
                        DateTimePickerField(label = "Fecha objetivo", value = targetDate, onValueChange = { targetDate = it })
                    }
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descripción") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repo.createGoal(
                                CreateGoalRequest(
                                    title = title,
                                    goal_type = goalType,
                                    target_value = targetValText.replace(",", ".").toDoubleOrNull() ?: 1.0,
                                    frequency = frequency,
                                    target_date = if (goalType == "time") targetDate else "",
                                    description = description
                                )
                            )
                            showCreateDialog = false
                            load()
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") } }
        )
    }

    if (monetaryAddGoal != null) {
        var deltaText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { monetaryAddGoal = null },
            title = { Text("Sumar aporte a ${monetaryAddGoal!!.title}") },
            text = {
                OutlinedTextField(
                    value = deltaText,
                    onValueChange = { deltaText = it },
                    label = { Text("Monto a sumar") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val d = deltaText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (d > 0) {
                            scope.launch {
                                repo.addGoalProgress(monetaryAddGoal!!.id, d)
                                monetaryAddGoal = null
                                load()
                            }
                        }
                    },
                    enabled = (deltaText.replace(",", ".").toDoubleOrNull() ?: 0.0) > 0
                ) { Text("Sumar") }
            },
            dismissButton = { TextButton(onClick = { monetaryAddGoal = null }) { Text("Cancelar") } }
        )
    }

    confirmDeleteGoal?.let { g ->
        ConfirmDeleteDialog(
            title = "Eliminar meta",
            message = "¿Seguro que quieres eliminar la meta \"${g.title}\"?",
            onDismiss = { confirmDeleteGoal = null },
            onConfirm = {
                confirmDeleteGoal = null
                scope.launch {
                    repo.deleteGoal(g.id)
                    load()
                }
            }
        )
    }
}

private fun parseIsoToMillis(raw: String): Long? {
    if (raw.isBlank()) return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd")
    for (p in patterns) {
        runCatching {
            return SimpleDateFormat(p, Locale.US).parse(raw)?.time
        }
    }
    return null
}

private fun computeTimeFraction(createdAt: String, targetDate: String, nowMs: Long): Float {
    val start = parseIsoToMillis(createdAt) ?: return 0.5f
    val end = parseIsoToMillis(targetDate) ?: return 0.5f
    if (end <= start) return 1f
    return ((nowMs - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
}

private fun formatCountdown(targetDate: String, nowMs: Long): String {
    val end = parseIsoToMillis(targetDate) ?: return "Sin fecha válida"
    val diff = (end - nowMs).coerceAtLeast(0L)
    val days = diff / 86_400_000L
    val hours = (diff % 86_400_000L) / 3_600_000L
    val mins = (diff % 3_600_000L) / 60_000L
    val secs = (diff % 60_000L) / 1000L
    return "${days}d ${hours}h ${mins}m ${secs}s"
}
