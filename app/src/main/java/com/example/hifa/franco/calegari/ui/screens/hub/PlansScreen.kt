package com.example.hifa.franco.calegari.ui.screens.hub

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.data.model.PlanDto
import com.example.hifa.franco.calegari.data.model.PlanMediaDto
import com.example.hifa.franco.calegari.data.model.PlanUpsertRequest
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.HifaWarning
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansScreen(
    repo: HifaRepository,
    user: UserDto,
    onBack: () -> Unit
) {
    var plans by remember { mutableStateOf<List<PlanDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var filter by remember { mutableStateOf("all") } // all, pending, completed, ai
    var search by remember { mutableStateOf("") }
    var editingPlan by remember { mutableStateOf<PlanDto?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var activeVideoMedia by remember { mutableStateOf<PlanMediaDto?>(null) }
    var activeImageMedia by remember { mutableStateOf<PlanMediaDto?>(null) }
    var confirmDeletePlan by remember { mutableStateOf<PlanDto?>(null) }

    val scope = rememberCoroutineScope()

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getPlans()) {
            is ApiResult.Success -> plans = res.data.plans
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    val filteredPlans = remember(plans, filter, search) {
        val q = search.trim().lowercase()
        plans.filter { p ->
            val passFilter = when (filter) {
                "pending" -> p.status != "completed"
                "completed" -> p.status == "completed"
                "ai" -> p.source == "ai"
                else -> true
            }
            val passSearch = q.isBlank() || listOf(
                p.title, p.category, p.location, p.planned_by, p.journal_text, p.mood, p.description
            ).any { it.lowercase().contains(q) }
            passFilter && passSearch
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Planes y Citas", fontWeight = FontWeight.Bold) },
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
            FloatingActionButton(onClick = {
                editingPlan = null
                showEditor = true
            }) {
                Icon(Icons.Rounded.Add, contentDescription = "Nuevo Plan")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HifaErrorBanner(message = error, onDismiss = { error = null }, modifier = Modifier.padding(horizontal = 16.dp))
            if (!statusMsg.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(statusMsg!!, modifier = Modifier.padding(10.dp))
                }
            }

            // Action bar: Random + AI
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            when (val res = repo.pickRandomPlan()) {
                                is ApiResult.Success -> {
                                    statusMsg = "Plan de la semana: ${res.data.chosen?.title ?: ""}"
                                    load()
                                }
                                is ApiResult.Error -> error = res.message
                            }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Al azar")
                }
                Button(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            when (val res = repo.generateAiPlans()) {
                                is ApiResult.Success -> {
                                    statusMsg = "${res.data.plans.size} planes generados con ${res.data.provider}"
                                    load()
                                }
                                is ApiResult.Error -> error = res.message
                            }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("3 Planes IA")
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Buscar por título, lugar, mood...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "all" to "Todos",
                    "pending" to "Pendientes",
                    "completed" to "Realizadas",
                    "ai" to "Con IA"
                )
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }

            if (isLoading && plans.isEmpty()) {
                HifaLoadingBox("Cargando planes...")
            } else {
                val weekPlan = remember(plans) { plans.firstOrNull { it.selected_for_week == 1 } }
                val completedPlans = remember(plans) { plans.count { it.status == "completed" } }
                val ratedPlans = remember(plans) { plans.filter { it.rating > 0 } }
                val avgRating = remember(ratedPlans) {
                    if (ratedPlans.isEmpty()) 0.0 else ratedPlans.map { it.rating }.average()
                }
                val totalMediaCount = remember(plans) { plans.sumOf { it.media.size } }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Journal Stats Card
                    item {
                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(14.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("${plans.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Planes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("$completedPlans", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Realizadas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (avgRating > 0) String.format(java.util.Locale.US, "★ %.1f", avgRating) else "—",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = HifaWarning
                                    )
                                    Text("Promedio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("$totalMediaCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Recuerdos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Highlighted Plan de la Semana Banner
                    if (weekPlan != null) {
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Star, contentDescription = null, tint = HifaWarning)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Plan de la Semana", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Text(weekPlan.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            listOfNotNull(
                                                weekPlan.category.takeIf { it.isNotBlank() },
                                                weekPlan.location.takeIf { it.isNotBlank() }
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = {
                                        editingPlan = weekPlan
                                        showEditor = true
                                    }) {
                                        Text("Escribir Journal")
                                    }
                                }
                            }
                        }
                    }

                    items(filteredPlans, key = { it.id }) { p ->
                        Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HifaBadge(text = if (p.status == "completed") "Realizada" else "Pendiente")
                                    HifaBadge(text = p.category)
                                    if (p.selected_for_week == 1) {
                                        HifaBadge(
                                            text = "★ Semana",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    if (p.source == "ai") HifaBadge(text = "IA")
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (p.planned_date.isNotBlank() || p.location.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        listOfNotNull(
                                            p.planned_date.takeIf { it.isNotBlank() },
                                            p.location.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (p.rating > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        repeat(p.rating) {
                                            Icon(Icons.Rounded.Star, contentDescription = null, tint = HifaWarning, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text("${p.rating}/5", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (p.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(p.description, style = MaterialTheme.typography.bodySmall)
                                }
                                if (p.journal_text.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Journal: ${p.journal_text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                if (p.media.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(p.media) { m ->
                                            if (m.type == "video") {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(110.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                                        .clickable { activeVideoMedia = m }
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            Icons.Rounded.PlayCircleFilled,
                                                            contentDescription = "Reproducir video",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(40.dp)
                                                        )
                                                        Spacer(Modifier.height(4.dp))
                                                        Text(
                                                            text = m.name.ifBlank { "Video" },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 6.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                HifaNetworkImage(
                                                    url = m.url,
                                                    contentDescription = m.name,
                                                    modifier = Modifier
                                                        .size(110.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { activeImageMedia = m }
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            repo.selectWeekPlan(p.id)
                                            load()
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Semana")
                                    }
                                    Button(onClick = {
                                        editingPlan = p
                                        showEditor = true
                                    }) {
                                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Journal / Editar")
                                    }
                                    if (p.couple_id != null) {
                                        IconButton(onClick = { confirmDeletePlan = p }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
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

    if (showEditor) {
        PlanEditorDialog(
            existing = editingPlan,
            defaultPlanner = user.first_name,
            repo = repo,
            onDismiss = { showEditor = false },
            onError = { error = it },
            onSubmit = { req ->
                scope.launch {
                    val res = if (editingPlan == null) {
                        repo.createPlan(req)
                    } else {
                        repo.updatePlan(editingPlan!!.id, req)
                    }
                    when (res) {
                        is ApiResult.Success -> {
                            showEditor = false
                            load()
                        }
                        is ApiResult.Error -> error = res.message
                    }
                }
            }
        )
    }
    if (activeVideoMedia != null) {
        VideoPlayerDialog(
            media = activeVideoMedia!!,
            onDismiss = { activeVideoMedia = null }
        )
    }
    if (activeImageMedia != null) {
        FullscreenImageDialog(
            url = activeImageMedia!!.url,
            title = activeImageMedia!!.name,
            onDismiss = { activeImageMedia = null }
        )
    }
    confirmDeletePlan?.let { p ->
        ConfirmDeleteDialog(
            title = "Eliminar plan",
            message = "¿Seguro que quieres eliminar \"${p.title}\"?",
            onDismiss = { confirmDeletePlan = null },
            onConfirm = {
                confirmDeletePlan = null
                scope.launch {
                    repo.deletePlan(p.id)
                    load()
                }
            }
        )
    }
}

@Composable
private fun VideoPlayerDialog(
    media: PlanMediaDto,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedUrl = remember(media.url) { MediaResolver.resolveUrl(media.url).orEmpty() }
    val exoPlayer = remember(resolvedUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(resolvedUrl))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Cerrar video",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanEditorDialog(
    existing: PlanDto?,
    defaultPlanner: String,
    repo: HifaRepository,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    onSubmit: (PlanUpsertRequest) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Cita") }
    var weather by remember { mutableStateOf(existing?.weather ?: "Cualquiera") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var plannedDate by remember { mutableStateOf(existing?.planned_date ?: "") }
    var plannedBy by remember { mutableStateOf(existing?.planned_by?.ifBlank { defaultPlanner } ?: defaultPlanner) }
    var status by remember { mutableStateOf(existing?.status ?: "pending") }
    var rating by remember { mutableIntStateOf(existing?.rating ?: 0) }
    var mood by remember { mutableStateOf(existing?.mood ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var journalText by remember { mutableStateOf(existing?.journal_text ?: "") }
    var mediaList by remember { mutableStateOf(existing?.media ?: emptyList()) }
    var uploading by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uploading = true
                for (uri in uris) {
                    when (val res = repo.uploadMediaUri(context, uri)) {
                        is ApiResult.Success -> {
                            mediaList = mediaList + res.data
                        }
                        is ApiResult.Error -> onError(res.message)
                    }
                }
                uploading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Plan / Cita" else "Journal y Detalles") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Categoría", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cita", "Comida", "Casa", "Aventura", "Viaje", "Sorpresa").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Categoría personalizada") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Clima ideal", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cualquiera", "Soleado", "Lluvioso", "Noche").forEach { w ->
                        FilterChip(selected = weather == w, onClick = { weather = w }, label = { Text(w) })
                    }
                }
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lugar") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DatePickerField(label = "Fecha de la cita", value = plannedDate, onValueChange = { plannedDate = it })
                OutlinedTextField(value = plannedBy, onValueChange = { plannedBy = it }, label = { Text("Quién planeó") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "pending", onClick = { status = "pending" }, label = { Text("Pendiente") })
                    FilterChip(selected = status == "completed", onClick = { status = "completed" }, label = { Text("Realizada") })
                }
                Text("Calificación", style = MaterialTheme.typography.labelMedium)
                Row {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = if (rating == star) 0 else star }) {
                            Icon(
                                if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star estrellas",
                                tint = HifaWarning
                            )
                        }
                    }
                }
                Text("Mood", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Romántica", "Divertida", "Relajada", "Especial").forEach { m ->
                        FilterChip(selected = mood == m, onClick = { mood = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text("Mood personalizado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descripción") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = journalText, onValueChange = { journalText = it }, label = { Text("Journal (¿Cómo fue?)") }, minLines = 3, modifier = Modifier.fillMaxWidth())

                if (mediaList.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(mediaList) { idx, m ->
                            Box(modifier = Modifier.size(84.dp)) {
                                if (m.type == "video") {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Icon(Icons.Rounded.Videocam, contentDescription = m.name)
                                    }
                                } else {
                                    HifaNetworkImage(
                                        url = m.url,
                                        contentDescription = m.name,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        mediaList = mediaList.filterIndexed { i, _ -> i != idx }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Quitar archivo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    enabled = !uploading
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (uploading) "Subiendo..." else "Adjuntar fotos o videos (${mediaList.size})")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        PlanUpsertRequest(
                            title = title,
                            category = category,
                            weather = weather,
                            description = description,
                            location = location,
                            planned_by = plannedBy,
                            planned_date = plannedDate,
                            status = status,
                            rating = rating,
                            journal_text = journalText,
                            mood = mood,
                            media = mediaList
                        )
                    )
                },
                enabled = !uploading && title.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
