package com.example.hifa.franco.calegari.ui.screens.hub

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CapsuleDto
import com.example.hifa.franco.calegari.data.model.CreateCapsuleRequest
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsulesScreen(
    repo: HifaRepository,
    onBack: () -> Unit
) {
    var capsules by remember { mutableStateOf<List<CapsuleDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var confirmDeleteCapsule by remember { mutableStateOf<CapsuleDto?>(null) }
    var fullscreenImage by remember { mutableStateOf<Pair<String, String>?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getCapsules()) {
            is ApiResult.Success -> capsules = res.data.capsules
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cápsula del Tiempo", fontWeight = FontWeight.Bold) },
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
                Icon(Icons.Rounded.Add, contentDescription = "Sellar Cápsula")
            }
        }
    ) { padding ->
        if (isLoading && capsules.isEmpty()) {
            HifaLoadingBox("Cargando cápsulas...", Modifier.padding(padding))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                if (!error.isNullOrBlank()) {
                    item { HifaErrorBanner(message = error, onDismiss = { error = null }) }
                }

                if (capsules.isEmpty()) {
                    item {
                        Text("Aún no hay cartas en la cápsula del tiempo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(capsules, key = { it.id }) { c ->
                        Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    HifaBadge(
                                        text = if (c.locked) "🔒 Bloqueada" else "🔓 Desbloqueada",
                                        containerColor = if (c.locked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer
                                    )
                                    IconButton(onClick = { confirmDeleteCapsule = c }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "De ${c.author_name ?: ""} · Desbloqueo: ${c.unlock_at.replace("T", " ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(c.body, style = MaterialTheme.typography.bodyMedium)
                                if (!c.locked && c.photo_url.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    HifaNetworkImage(
                                        url = c.photo_url,
                                        contentDescription = c.title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(190.dp)
                                            .clickable { fullscreenImage = c.photo_url to c.title }
                                    )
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
        var unlockAt by remember { mutableStateOf(nowIsoDateTime()) }
        var body by remember { mutableStateOf("") }
        var photoUri by remember { mutableStateOf<Uri?>(null) }
        var isBusy by remember { mutableStateOf(false) }

        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) photoUri = uri }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Sellar Cápsula del Tiempo") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DateTimePickerField(label = "Fecha y hora de desbloqueo *", value = unlockAt, onValueChange = { unlockAt = it })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Carta para el futuro *") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoUri == null) "Foto recuerdo (opcional)" else "Foto lista ✓")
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
                            repo.createCapsule(CreateCapsuleRequest(title, body, unlockAt, photoUrl))
                            showCreateDialog = false
                            isBusy = false
                            load()
                        }
                    },
                    enabled = !isBusy && title.isNotBlank() && body.isNotBlank() && unlockAt.isNotBlank()
                ) { Text("Sellar") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") } }
        )
    }

    confirmDeleteCapsule?.let { c ->
        ConfirmDeleteDialog(
            title = "Eliminar cápsula",
            message = "¿Seguro que quieres eliminar la cápsula \"${c.title}\"?",
            onDismiss = { confirmDeleteCapsule = null },
            onConfirm = {
                confirmDeleteCapsule = null
                scope.launch {
                    repo.deleteCapsule(c.id)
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
