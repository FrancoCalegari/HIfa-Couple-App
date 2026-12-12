package com.example.hifa.franco.calegari.ui.screens.hub

import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CravingDto
import com.example.hifa.franco.calegari.data.model.CreateCravingRequest
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CravingsScreen(
    repo: HifaRepository,
    user: UserDto,
    partner: UserDto?,
    currency: String,
    onBack: () -> Unit
) {
    var cravings by remember { mutableStateOf<List<CravingDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var confirmDeleteCraving by remember { mutableStateOf<CravingDto?>(null) }
    var fullscreenImage by remember { mutableStateOf<Pair<String, String>?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getCravings()) {
            is ApiResult.Success -> cravings = res.data.cravings
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    val pendingForMe = cravings.filter { it.status == "suggested" && it.owner_user_id == user.id }
    val myActive = cravings.filter { it.status == "active" && it.owner_user_id == user.id }
    val partnerActive = cravings.filter { it.status == "active" && it.owner_user_id != user.id }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Antojos en Pareja", fontWeight = FontWeight.Bold) },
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
                Icon(Icons.Rounded.Add, contentDescription = "Nuevo antojo")
            }
        }
    ) { padding ->
        if (isLoading && cravings.isEmpty()) {
            HifaLoadingBox("Cargando antojos...", Modifier.padding(padding))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                if (!error.isNullOrBlank()) {
                    item { HifaErrorBanner(message = error, onDismiss = { error = null }) }
                }

                if (pendingForMe.isNotEmpty()) {
                    item {
                        Text(
                            "Sugerencias de tu pareja (${pendingForMe.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(pendingForMe, key = { it.id }) { c ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(c.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Sugerido por ${c.suggested_by_name ?: "tu pareja"}" + if (c.price > 0) " · ${formatMoney(c.price, currency)}" else "")
                                if (c.description.isNotBlank()) Text(c.description, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        scope.launch {
                                            repo.respondCraving(c.id, true)
                                            load()
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Aceptar")
                                    }
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            repo.respondCraving(c.id, false)
                                            load()
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Rechazar")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Antojos de ${partner?.first_name ?: "tu pareja"} (${partnerActive.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (partnerActive.isEmpty()) {
                    item { Text("Sin antojos cargados.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(partnerActive, key = { it.id }) { c ->
                        CravingCard(
                            craving = c,
                            currency = currency,
                            onOpenUrl = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            onImageClick = { fullscreenImage = c.photo_url to c.title },
                            onDelete = { confirmDeleteCraving = c }
                        )
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Mis Antojos (${myActive.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (myActive.isEmpty()) {
                    item { Text("Sin antojos cargados.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    items(myActive, key = { it.id }) { c ->
                        CravingCard(
                            craving = c,
                            currency = currency,
                            onOpenUrl = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            onImageClick = { fullscreenImage = c.photo_url to c.title },
                            onDelete = { confirmDeleteCraving = c }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var suggestToPartner by remember { mutableStateOf(false) }
        var priceText by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var photoUri by remember { mutableStateOf<Uri?>(null) }
        var isBusy by remember { mutableStateOf(false) }

        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) photoUri = uri }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Nuevo Antojo") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("¿Qué quieren? *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !suggestToPartner, onClick = { suggestToPartner = false }, label = { Text("Para mí") })
                        FilterChip(selected = suggestToPartner, onClick = { suggestToPartner = true }, label = { Text("Sugerir a pareja") })
                    }
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Precio estimado") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL producto (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Detalles (talle, sabor...)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoUri == null) "Adjuntar foto" else "Foto lista ✓")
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
                            repo.createCraving(
                                CreateCravingRequest(
                                    title = title,
                                    suggest_to_partner = suggestToPartner,
                                    price = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0,
                                    url = url,
                                    photo_url = photoUrl,
                                    description = description
                                )
                            )
                            showCreateDialog = false
                            isBusy = false
                            load()
                        }
                    },
                    enabled = !isBusy && title.isNotBlank()
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") } }
        )
    }

    confirmDeleteCraving?.let { c ->
        ConfirmDeleteDialog(
            title = "Eliminar antojo",
            message = "¿Seguro que quieres eliminar \"${c.title}\"?",
            onDismiss = { confirmDeleteCraving = null },
            onConfirm = {
                confirmDeleteCraving = null
                scope.launch {
                    repo.deleteCraving(c.id)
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

@Composable
private fun CravingCard(
    craving: CravingDto,
    currency: String,
    onOpenUrl: (String) -> Unit,
    onImageClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(craving.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    if (craving.price > 0) {
                        Spacer(Modifier.height(4.dp))
                        HifaBadge(text = formatMoney(craving.price, currency))
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                }
            }
            if (craving.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(craving.description, style = MaterialTheme.typography.bodySmall)
            }
            if (craving.url.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { onOpenUrl(craving.url) }, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ver producto")
                }
            }
            if (craving.photo_url.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                HifaNetworkImage(
                    url = craving.photo_url,
                    contentDescription = craving.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clickable { onImageClick() }
                )
            }
        }
    }
}
