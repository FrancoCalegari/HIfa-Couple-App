package com.example.hifa.franco.calegari.ui.screens.hub

import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.data.model.CreateSharedNoteRequest
import com.example.hifa.franco.calegari.data.model.NotitaDto
import com.example.hifa.franco.calegari.data.model.SharedNoteDto
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.ConfirmDeleteDialog
import com.example.hifa.franco.calegari.ui.components.FullscreenImageDialog
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.components.HifaNetworkImage
import com.example.hifa.franco.calegari.ui.theme.HifaBrandLight
import com.example.hifa.franco.calegari.ui.theme.HifaLogoBlue
import com.example.hifa.franco.calegari.ui.theme.HifaLogoTeal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

private data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val widthPx: Float = 10f
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotitasAndNotesScreen(
    repo: HifaRepository,
    user: UserDto,
    onBack: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0: Notitas en vivo, 1: Notas compartidas
    var notitas by remember { mutableStateOf<List<NotitaDto>>(emptyList()) }
    var notes by remember { mutableStateOf<List<SharedNoteDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showNewNoteDialog by remember { mutableStateOf(false) }
    var confirmDeleteNote by remember { mutableStateOf<SharedNoteDto?>(null) }
    var fullscreenImage by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Canvas state
    var notitaText by remember { mutableStateOf("") }
    var didSyncInitialText by remember { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var brushColor by remember { mutableStateOf(HifaBrandLight) }
    var brushWidthPx by remember { mutableFloatStateOf(12f) }
    var canvasSize by remember { mutableStateOf(IntSize(760, 400)) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun load(silent: Boolean = false) {
        if (!silent) {
            isLoading = true
            error = null
        }
        when (val r1 = repo.getNotitas()) {
            is ApiResult.Success -> {
                notitas = r1.data.notitas
                if (!didSyncInitialText) {
                    val mine = r1.data.notitas.find { it.author_user_id == user.id }
                    if (mine != null && notitaText.isBlank()) {
                        notitaText = mine.text_content
                    }
                    didSyncInitialText = true
                }
            }
            is ApiResult.Error -> if (!silent) error = r1.message
        }
        if (!silent) {
            when (val r2 = repo.getNotes()) {
                is ApiResult.Success -> notes = r2.data.notes
                is ApiResult.Error -> error = r2.message
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    LaunchedEffect(subTab) {
        if (subTab == 0) {
            while (true) {
                delay(12.seconds)
                load(silent = true)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notitas y Notas", fontWeight = FontWeight.Bold) },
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
            if (subTab == 1) {
                FloatingActionButton(onClick = { showNewNoteDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nueva Nota")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Notitas en Vivo") }
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("Notas con Fotos") }
            }

            HifaErrorBanner(
                message = error,
                onDismiss = { error = null },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            if (!statusMsg.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(statusMsg!!, modifier = Modifier.padding(10.dp))
                }
            }

            if (isLoading && notitas.isEmpty() && notes.isEmpty()) {
                HifaLoadingBox("Cargando notitas...")
            } else if (subTab == 0) {
                val partnerNotita = notitas.find { it.author_user_id != user.id }
                val myNotita = notitas.find { it.author_user_id == user.id }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // Partner live note
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("De tu pareja para vos", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            if (partnerNotita == null) {
                                Text("Tu pareja aún no dejó una notita.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                if (partnerNotita.text_content.isNotBlank()) {
                                    Text("${partnerNotita.first_name}: ${partnerNotita.text_content}", style = MaterialTheme.typography.bodyLarge)
                                }
                                if (partnerNotita.drawing_data_url.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    HifaNetworkImage(
                                        url = partnerNotita.drawing_data_url,
                                        contentDescription = "Dibujo de tu pareja",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .background(Color.White, RoundedCornerShape(12.dp))
                                            .clickable { fullscreenImage = partnerNotita.drawing_data_url to "Dibujo de ${partnerNotita.first_name}" }
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("Actualizado: ${partnerNotita.updated_at}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    if (myNotita != null) {
                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Tu notita visible actual", fontWeight = FontWeight.Bold)
                                if (myNotita.text_content.isNotBlank()) {
                                    Text(myNotita.text_content)
                                }
                                if (myNotita.drawing_data_url.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    HifaNetworkImage(
                                        url = myNotita.drawing_data_url,
                                        contentDescription = "Tu dibujo",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .background(Color.White, RoundedCornerShape(10.dp))
                                            .clickable { fullscreenImage = myNotita.drawing_data_url to "Tu notita" }
                                    )
                                }
                            }
                        }
                    }

                    // Editor + Drawing canvas
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Enviar nueva notita (sobrescribe la anterior)", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = notitaText,
                                onValueChange = { notitaText = it },
                                label = { Text("Mensaje corto") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    HifaBrandLight,
                                    HifaLogoTeal,
                                    HifaLogoBlue,
                                    Color.Black,
                                    Color(0xFFF59E0B),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF10B981),
                                    Color.White
                                ).forEach { c ->
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(
                                                width = if (brushColor == c) 3.dp else 1.dp,
                                                color = if (brushColor == c) MaterialTheme.colorScheme.onSurface else Color.Gray,
                                                shape = CircleShape
                                            )
                                            .clickable { brushColor = c }
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = {
                                    strokes.clear()
                                    currentPoints = emptyList()
                                }) {
                                    Text("Limpiar")
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Grosor:", style = MaterialTheme.typography.labelMedium)
                                listOf(6f to "Fino", 12f to "Medio", 20f to "Grueso").forEach { (w, lbl) ->
                                    FilterChip(
                                        selected = brushWidthPx == w,
                                        onClick = { brushWidthPx = w },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                    .onSizeChanged { canvasSize = it }
                                    .pointerInput(brushColor, brushWidthPx) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                currentPoints = listOf(offset)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                currentPoints = currentPoints + change.position
                                            },
                                            onDragEnd = {
                                                if (currentPoints.isNotEmpty()) {
                                                    strokes.add(DrawStroke(currentPoints, brushColor, brushWidthPx))
                                                    currentPoints = emptyList()
                                                }
                                            },
                                            onDragCancel = {
                                                currentPoints = emptyList()
                                            }
                                        )
                                    }
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val allStrokes = if (currentPoints.isNotEmpty()) {
                                        strokes + DrawStroke(currentPoints, brushColor, brushWidthPx)
                                    } else strokes.toList()

                                    allStrokes.forEach { stroke ->
                                        if (stroke.points.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(stroke.points.first().x, stroke.points.first().y)
                                                stroke.points.drop(1).forEach { lineTo(it.x, it.y) }
                                            }
                                            drawPath(
                                                path = path,
                                                color = stroke.color,
                                                style = Stroke(
                                                    width = stroke.widthPx,
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        val drawingUrl = if (strokes.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
                                            renderStrokesToDataUrl(strokes.toList(), canvasSize.width, canvasSize.height)
                                        } else ""
                                        when (val res = repo.saveNotita(notitaText, drawingUrl)) {
                                            is ApiResult.Success -> {
                                                statusMsg = "¡Notita enviada a tu pareja!"
                                                load()
                                            }
                                            is ApiResult.Error -> error = res.message
                                        }
                                        isBusy = false
                                    }
                                },
                                enabled = !isBusy && (notitaText.isNotBlank() || strokes.isNotEmpty()),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Enviar Notita Nueva")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (notes.isEmpty()) {
                        item {
                            Text("No hay notas compartidas aún. Toca + para crear una.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        items(notes, key = { it.id }) { n ->
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(n.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { confirmDeleteNote = n }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    if (n.content.isNotBlank()) {
                                        Text(n.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (n.photo_url.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        HifaNetworkImage(
                                            url = n.photo_url,
                                            contentDescription = n.title,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(190.dp)
                                                .clickable { fullscreenImage = n.photo_url to n.title }
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Por ${n.author_name ?: ""} · ${n.created_at}",
                                        style = MaterialTheme.typography.labelSmall,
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

    if (showNewNoteDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var photoUri by remember { mutableStateOf<Uri?>(null) }
        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) photoUri = uri }

        AlertDialog(
            onDismissRequest = { showNewNoteDialog = false },
            title = { Text("Nueva Nota Compartida") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Contenido") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoUri == null) "Adjuntar foto" else "Foto seleccionada ✓")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            var photoUrl = ""
                            if (photoUri != null) {
                                when (val up = repo.uploadImageUri(context, photoUri!!)) {
                                    is ApiResult.Success -> photoUrl = up.data
                                    is ApiResult.Error -> {
                                        error = up.message
                                        isBusy = false
                                        return@launch
                                    }
                                }
                            }
                            repo.createNote(CreateSharedNoteRequest(title, content, photoUrl))
                            showNewNoteDialog = false
                            isBusy = false
                            load()
                        }
                    },
                    enabled = !isBusy && title.isNotBlank()
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showNewNoteDialog = false }) { Text("Cancelar") } }
        )
    }

    confirmDeleteNote?.let { n ->
        ConfirmDeleteDialog(
            title = "Eliminar nota",
            message = "¿Seguro que quieres eliminar la nota \"${n.title}\"?",
            onDismiss = { confirmDeleteNote = null },
            onConfirm = {
                confirmDeleteNote = null
                scope.launch {
                    repo.deleteNote(n.id)
                    load()
                }
            }
        )
    }

    fullscreenImage?.let { (url, title) ->
        FullscreenImageDialog(
            url = url,
            title = title,
            onDismiss = { fullscreenImage = null }
        )
    }
}

private fun renderStrokesToDataUrl(strokes: List<DrawStroke>, width: Int, height: Int): String {
    val scale = 0.6f
    val bw = (width * scale).toInt().coerceIn(200, 760)
    val bh = (height * scale).toInt().coerceIn(120, 480)
    val bmp: Bitmap = createBitmap(bw, bh)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.WHITE)

    val paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { s ->
        if (s.points.size >= 2) {
            paint.color = s.color.toArgb()
            paint.strokeWidth = s.widthPx * scale
            val p = android.graphics.Path()
            p.moveTo(s.points.first().x * scale, s.points.first().y * scale)
            s.points.drop(1).forEach { pt -> p.lineTo(pt.x * scale, pt.y * scale) }
            canvas.drawPath(p, paint)
        }
    }
    val dataUrl = MediaResolver.bitmapToWebpDataUrl(
        bitmap = bmp,
        maxDimension = 480,
        quality = 78,
        targetMaxBytes = 90_000
    )
    bmp.recycle()
    return dataUrl
}
