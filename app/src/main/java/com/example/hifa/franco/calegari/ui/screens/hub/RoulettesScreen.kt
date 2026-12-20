package com.example.hifa.franco.calegari.ui.screens.hub

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.RouletteDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.ConfirmDeleteDialog
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.theme.HifaBrandLight
import com.example.hifa.franco.calegari.ui.theme.HifaLogoBlue
import com.example.hifa.franco.calegari.ui.theme.HifaLogoTeal
import com.example.hifa.franco.calegari.ui.theme.HifaWarning
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val wheelPalette = listOf(
    HifaBrandLight,
    HifaLogoTeal,
    HifaLogoBlue,
    HifaWarning,
    Color(0xFF8B5CF6),
    Color(0xFFEC4899),
    Color(0xFF10B981),
    Color(0xFFF97316)
)

private val roulettePresets = listOf(
    RouletteDto(
        id = -1,
        name = "¿Qué comemos hoy?",
        options = listOf("Pizza", "Sushi", "Hamburguesas", "Pastas", "Tacos", "Empanadas")
    ),
    RouletteDto(
        id = -2,
        name = "¿Quién lava los platos?",
        options = listOf("Yo", "Mi pareja", "Juntos con música", "Piedra, papel o tijera")
    ),
    RouletteDto(
        id = -3,
        name = "¿Qué vemos esta noche?",
        options = listOf("Comedia", "Terror", "Romance", "Serie nueva", "Documental", "Anime")
    ),
    RouletteDto(
        id = -4,
        name = "¿Plan para el fin de semana?",
        options = listOf("Cine y helado", "Picnic en parque", "Cocinar algo nuevo", "Maratón de pelis", "Escapada corta")
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoulettesScreen(
    repo: HifaRepository,
    onBack: () -> Unit
) {
    var roulettes by remember { mutableStateOf<List<RouletteDto>>(emptyList()) }
    var selected by remember { mutableStateOf<RouletteDto?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var winner by remember { mutableStateOf<String?>(null) }
    var soundEnabled by remember { mutableStateOf(true) }

    var showEditor by remember { mutableStateOf(false) }
    var editingRoulette by remember { mutableStateOf<RouletteDto?>(null) }
    var editorIdempotencyKey by remember { mutableStateOf("") }
    var confirmDeleteRoulette by remember { mutableStateOf<RouletteDto?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportTargetId by remember { mutableStateOf<Int?>(null) }

    val rotation = remember { Animatable(0f) }
    var isSpinning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    DisposableEffect(toneGen) {
        onDispose { runCatching { toneGen?.release() } }
    }

    suspend fun load(forceNetwork: Boolean = false, preferredId: Int? = null) {
        isLoading = true
        error = null
        when (val res = repo.getRoulettes(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                roulettes = res.data.roulettes
                val targetId = preferredId ?: selected?.id
                selected = roulettes.find { it.id == targetId } ?: roulettes.firstOrNull()
            }
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    // Track wedge crossing for subtle tick sound & haptic during spin
    val activeForDisplay = selected ?: roulettePresets.first()
    var lastWedgeIndex by remember(activeForDisplay.id) { mutableIntStateOf(-1) }
    LaunchedEffect(rotation.value, isSpinning, soundEnabled) {
        if (isSpinning && activeForDisplay.options.isNotEmpty()) {
            val sweep = 360f / activeForDisplay.options.size
            val norm = ((rotation.value % 360f) + 360f) % 360f
            val pointerAngle = (360f - norm) % 360f
            val idx = (pointerAngle / sweep).toInt().coerceIn(0, activeForDisplay.options.lastIndex)
            if (idx != lastWedgeIndex) {
                lastWedgeIndex = idx
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (soundEnabled) {
                    runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 25) }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ruletas en Pareja", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { soundEnabled = !soundEnabled }) {
                        Icon(
                            if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = if (soundEnabled) "Silenciar sonido" else "Activar sonido"
                        )
                    }
                    IconButton(
                        enabled = !isSaving,
                        onClick = {
                            editingRoulette = null
                            editorIdempotencyKey = UUID.randomUUID().toString()
                            showEditor = true
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nueva Ruleta")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading && roulettes.isEmpty()) {
            HifaLoadingBox("Cargando ruletas...", Modifier.padding(padding))
        } else {
            val isFallbackPreset = selected == null
            val active = activeForDisplay

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                HifaErrorBanner(message = error, onDismiss = { error = null })

                if (!statusNotice.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = statusNotice!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { statusNotice = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Cerrar aviso",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = { showImportDialog = true },
                        enabled = !isSpinning && !isSaving,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar")
                    }
                    OutlinedButton(
                        onClick = {
                            exportTargetId = null
                            showExportDialog = true
                        },
                        enabled = !isSpinning && !isSaving && roulettes.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar")
                    }
                }

                if (roulettes.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        items(roulettes, key = { it.id }) { r ->
                            FilterChip(
                                selected = selected?.id == r.id,
                                onClick = {
                                    if (!isSpinning) {
                                        selected = r
                                        winner = null
                                    }
                                },
                                label = { Text(r.name) }
                            )
                        }
                    }
                }

                // Quick presets row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (isFallbackPreset) "Plantillas rápidas (toca una para guardarla)" else "Crear desde plantilla",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(roulettePresets, key = { it.id }) { preset ->
                            AssistChip(
                                enabled = !isSpinning && !isSaving,
                                onClick = {
                                    if (!isSpinning && !isSaving) {
                                        scope.launch {
                                            isSaving = true
                                            error = null
                                            statusNotice = null
                                            val requestKey = UUID.randomUUID().toString()
                                            try {
                                                when (val res = repo.createRoulette(preset.name, preset.options, idempotencyKey = requestKey)) {
                                                    is ApiResult.Success -> {
                                                        val saved = res.data.roulette
                                                        val savedId = saved?.id ?: res.data.id.takeIf { it > 0 }
                                                        if (res.data.deduplicated) {
                                                            statusNotice = "La ruleta \"${saved?.name ?: preset.name}\" ya existía; se seleccionó sin duplicarla."
                                                        }
                                                        load(forceNetwork = true, preferredId = savedId)
                                                        if (saved != null && selected == null) {
                                                            selected = saved
                                                        }
                                                    }
                                                    is ApiResult.Error -> error = res.message
                                                }
                                            } finally {
                                                isSaving = false
                                            }
                                        }
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(preset.name) }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(active.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (isFallbackPreset) {
                            Text(
                                "Vista previa jugable · Toca + o una plantilla para guardar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!isFallbackPreset) {
                        Row {
                            IconButton(
                                enabled = !isSpinning && !isSaving,
                                onClick = {
                                    exportTargetId = active.id
                                    showExportDialog = true
                                }
                            ) {
                                Icon(Icons.Rounded.IosShare, contentDescription = "Exportar ruleta")
                            }
                            IconButton(onClick = {
                                editingRoulette = active
                                showEditor = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar")
                            }
                            IconButton(onClick = { confirmDeleteRoulette = active }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // Pointer + Wheel
                Box(contentAlignment = Alignment.TopCenter) {
                    Canvas(
                        modifier = Modifier
                            .padding(top = 18.dp)
                            .size(290.dp)
                    ) {
                        val opts = active.options
                        if (opts.isNotEmpty()) {
                            val sweep = 360f / opts.size
                            val radius = size.minDimension / 2f
                            rotate(degrees = rotation.value, pivot = center) {
                                opts.forEachIndexed { idx, label ->
                                    val startAngle = -90f + idx * sweep
                                    drawArc(
                                        color = wheelPalette[idx % wheelPalette.size],
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = true,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, size.height)
                                    )
                                    val midRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
                                    val textRadius = radius * 0.62f
                                    val tx = center.x + (textRadius * cos(midRad)).toFloat()
                                    val ty = center.y + (textRadius * sin(midRad)).toFloat()
                                    drawContext.canvas.nativeCanvas.apply {
                                        val paint = android.graphics.Paint().apply {
                                            color = android.graphics.Color.WHITE
                                            textSize = 28f
                                            textAlign = android.graphics.Paint.Align.CENTER
                                            isFakeBoldText = true
                                        }
                                        val shortLabel = if (label.length > 11) label.take(10) + "…" else label
                                        drawText(shortLabel, tx, ty + 10f, paint)
                                    }
                                }
                            }
                        }
                    }
                    // Top pointer triangle
                    Canvas(modifier = Modifier.size(28.dp)) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, size.height)
                            lineTo(0f, 0f)
                            lineTo(size.width, 0f)
                            close()
                        }
                        drawPath(path, color = Color(0xFF1E1B26))
                    }
                }

                if (!winner.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Text("¡Salió!", style = MaterialTheme.typography.labelLarge)
                            Text(winner!!, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                Button(
                    onClick = {
                        if (active.options.size >= 2 && !isSpinning) {
                            scope.launch {
                                isSpinning = true
                                winner = null
                                val extraSpins = 5 * 360f + Random.nextFloat() * 360f
                                val target = rotation.value + extraSpins
                                rotation.animateTo(
                                    targetValue = target,
                                    animationSpec = tween(durationMillis = 3200, easing = FastOutSlowInEasing)
                                )
                                val normalized = ((rotation.value % 360f) + 360f) % 360f
                                val pointerAngle = (360f - normalized) % 360f
                                val sweep = 360f / active.options.size
                                val index = (pointerAngle / sweep).toInt().coerceIn(0, active.options.lastIndex)
                                winner = active.options[index]
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (soundEnabled) {
                                    runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 180) }
                                }
                                isSpinning = false
                            }
                        }
                    },
                    enabled = !isSpinning && active.options.size >= 2,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSpinning) "Girando..." else "¡Girar Ruleta!", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showEditor) {
        var name by remember(editingRoulette?.id, editorIdempotencyKey) { mutableStateOf(editingRoulette?.name ?: "") }
        val options = remember(editingRoulette?.id, editorIdempotencyKey) {
            mutableStateListOf<String>().apply {
                addAll(editingRoulette?.options ?: listOf("Opción 1", "Opción 2"))
            }
        }
        var newOptionText by remember(editingRoulette?.id, editorIdempotencyKey) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showEditor = false },
            title = { Text(if (editingRoulette == null) "Nueva Ruleta" else "Editar Ruleta") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (editingRoulette == null) {
                        Text("Plantilla:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            roulettePresets.forEach { preset ->
                                FilterChip(
                                    selected = name == preset.name,
                                    enabled = !isSaving,
                                    onClick = {
                                        name = preset.name
                                        options.clear()
                                        options.addAll(preset.options)
                                    },
                                    label = { Text(preset.name) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        enabled = !isSaving,
                        label = { Text("Nombre *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Opciones (${options.size}, mín. 2):", style = MaterialTheme.typography.labelMedium)
                    options.forEachIndexed { idx, opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = opt,
                                onValueChange = { options[idx] = it },
                                enabled = !isSaving,
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val tmp = options[idx - 1]
                                        options[idx - 1] = options[idx]
                                        options[idx] = tmp
                                    }
                                },
                                enabled = !isSaving && idx > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Subir")
                            }
                            IconButton(
                                onClick = {
                                    if (idx < options.lastIndex) {
                                        val tmp = options[idx + 1]
                                        options[idx + 1] = options[idx]
                                        options[idx] = tmp
                                    }
                                },
                                enabled = !isSaving && idx < options.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bajar")
                            }
                            IconButton(
                                onClick = { if (options.size > 2) options.removeAt(idx) },
                                enabled = !isSaving && options.size > 2,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar")
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newOptionText,
                            onValueChange = { newOptionText = it },
                            enabled = !isSaving,
                            label = { Text("Nueva opción") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val trimmed = newOptionText.trim()
                                if (trimmed.isNotEmpty()) {
                                    options.add(trimmed)
                                    newOptionText = ""
                                }
                            },
                            enabled = !isSaving && newOptionText.isNotBlank()
                        ) { Text("Agregar") }
                    }
                }
            },
            confirmButton = {
                val pendingOption = newOptionText.trim()
                val cleaned = buildList {
                    options.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
                    if (pendingOption.isNotEmpty()) add(pendingOption)
                }
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        scope.launch {
                            isSaving = true
                            error = null
                            statusNotice = null
                            try {
                                val res = if (editingRoulette == null) {
                                    repo.createRoulette(
                                        name = name.trim(),
                                        options = cleaned,
                                        idempotencyKey = editorIdempotencyKey.ifBlank { UUID.randomUUID().toString() }
                                    )
                                } else {
                                    repo.updateRoulette(editingRoulette!!.id, name.trim(), cleaned)
                                }
                                when (res) {
                                    is ApiResult.Success -> {
                                        val saved = res.data.roulette
                                        val savedId = saved?.id ?: res.data.id.takeIf { it > 0 } ?: editingRoulette?.id
                                        if (res.data.deduplicated) {
                                            statusNotice = "La ruleta \"${saved?.name ?: name.trim()}\" ya existía; se seleccionó sin duplicarla."
                                        }
                                        showEditor = false
                                        winner = null
                                        load(forceNetwork = true, preferredId = savedId)
                                    }
                                    is ApiResult.Error -> error = res.message
                                }
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving && name.isNotBlank() && cleaned.size >= 2
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Guardando...")
                    } else {
                        Text("Guardar")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showEditor = false }
                ) { Text("Cancelar") }
            }
        )
    }

    confirmDeleteRoulette?.let { r ->
        ConfirmDeleteDialog(
            title = "Eliminar ruleta",
            message = "¿Seguro que quieres eliminar la ruleta \"${r.name}\"?",
            onDismiss = { confirmDeleteRoulette = null },
            onConfirm = {
                confirmDeleteRoulette = null
                if (isSaving) return@ConfirmDeleteDialog
                scope.launch {
                    isSaving = true
                    error = null
                    statusNotice = null
                    try {
                        when (val res = repo.deleteRoulette(r.id)) {
                            is ApiResult.Success -> {
                                if (selected?.id == r.id) winner = null
                                load(forceNetwork = true)
                            }
                            is ApiResult.Error -> error = res.message
                        }
                    } finally {
                        isSaving = false
                    }
                }
            }
        )
    }

    if (showImportDialog) {
        RouletteImportDialog(
            repo = repo,
            onDismiss = { showImportDialog = false },
            onImportSuccess = { result ->
                showImportDialog = false
                winner = null
                error = null
                statusNotice = RoulettePortabilityUtils.formatCommitSummary(result)
                scope.launch {
                    val preferred = result.roulettes.firstOrNull()?.id
                    load(forceNetwork = true, preferredId = preferred)
                }
            }
        )
    }

    if (showExportDialog) {
        RouletteExportDialog(
            repo = repo,
            roulettes = roulettes,
            initialRouletteId = exportTargetId,
            onDismiss = { showExportDialog = false },
            onExportFeedback = { msg ->
                error = null
                statusNotice = msg
            }
        )
    }
}

