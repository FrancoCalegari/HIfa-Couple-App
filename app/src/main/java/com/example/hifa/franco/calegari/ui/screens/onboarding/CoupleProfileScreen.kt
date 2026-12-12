package com.example.hifa.franco.calegari.ui.screens.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.data.model.CoupleDto
import com.example.hifa.franco.calegari.data.model.TastesDto
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.ui.components.DatePickerField
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.todayIsoDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoupleProfileScreen(
    user: UserDto,
    partner: UserDto?,
    couple: CoupleDto?,
    isBusy: Boolean,
    error: String?,
    statusMessage: String?,
    onClearMessages: () -> Unit,
    onRefresh: () -> Unit,
    onSave: (relationshipStart: String, motto: String, tastes: TastesDto) -> Unit,
    onLogout: (() -> Unit)? = null,
    isStandaloneOnboarding: Boolean = true
) {
    var relStart by remember(couple?.relationship_start) {
        mutableStateOf(couple?.relationship_start?.ifBlank { todayIsoDate() } ?: todayIsoDate())
    }
    var motto by remember(couple?.shared_info?.motto) {
        mutableStateOf(couple?.shared_info?.motto ?: "")
    }
    val initialTastes = user.tastes
    var shirtSize by remember(initialTastes) { mutableStateOf(initialTastes.shirt_size) }
    var pantsSize by remember(initialTastes) { mutableStateOf(initialTastes.pants_size) }
    var shoeSize by remember(initialTastes) { mutableStateOf(initialTastes.shoe_size) }
    var coatSize by remember(initialTastes) { mutableStateOf(initialTastes.coat_size) }
    var favFood by remember(initialTastes) { mutableStateOf(initialTastes.favorite_food) }
    var favFlowers by remember(initialTastes) { mutableStateOf(initialTastes.favorite_flowers) }
    var favBrands by remember(initialTastes) { mutableStateOf(initialTastes.favorite_brands) }
    var favMovies by remember(initialTastes) { mutableStateOf(initialTastes.favorite_series_movies) }
    var favColor by remember(initialTastes) { mutableStateOf(initialTastes.favorite_color) }
    var favWeather by remember(initialTastes) { mutableStateOf(initialTastes.favorite_weather) }
    var favPlan by remember(initialTastes) { mutableStateOf(initialTastes.favorite_plan) }
    var extraTastes by remember(initialTastes) { mutableStateOf(initialTastes.additional_tastes) }

    Scaffold(
        topBar = {
            if (isStandaloneOnboarding) {
                TopAppBar(
                    title = { Text("Perfil de Pareja") },
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !isBusy) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                        }
                        if (onLogout != null) {
                            IconButton(onClick = onLogout) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Salir")
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            HifaErrorBanner(message = error, onDismiss = onClearMessages)

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Estado de la pareja",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HifaBadge(
                            text = if (user.profile_completed == 1) "${user.first_name}: Listo ✓" else "${user.first_name}: Pendiente"
                        )
                        HifaBadge(
                            text = if (partner?.profile_completed == 1) "${partner.first_name}: Listo ✓" else "${partner?.first_name ?: "Pareja"}: Pendiente"
                        )
                    }
                    if (isStandaloneOnboarding && user.profile_completed == 1 && (partner?.profile_completed ?: 0) == 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Ya guardaste tu formulario. Toca el botón actualizar arriba cuando ${partner?.first_name ?: "tu pareja"} complete el suyo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        text = "Datos de la relación",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    DatePickerField(
                        label = "Fecha de inicio de la relación *",
                        value = relStart,
                        onValueChange = { relStart = it }
                    )
                    OutlinedTextField(
                        value = motto,
                        onValueChange = { motto = it },
                        label = { Text("Lema, canción o acuerdo compartido") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Mis Gustos y Talles (${user.first_name})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = shirtSize,
                            onValueChange = { shirtSize = it },
                            label = { Text("Talle remera") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pantsSize,
                            onValueChange = { pantsSize = it },
                            label = { Text("Talle pantalón") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = shoeSize,
                            onValueChange = { shoeSize = it },
                            label = { Text("Talle calzado") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = coatSize,
                            onValueChange = { coatSize = it },
                            label = { Text("Abrigo / Vestido") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = favFood,
                        onValueChange = { favFood = it },
                        label = { Text("Comida favorita") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = favFlowers,
                        onValueChange = { favFlowers = it },
                        label = { Text("Flores favoritas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = favBrands,
                        onValueChange = { favBrands = it },
                        label = { Text("Marcas favoritas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = favMovies,
                        onValueChange = { favMovies = it },
                        label = { Text("Series o películas favoritas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = favColor,
                            onValueChange = { favColor = it },
                            label = { Text("Color favorito") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = favWeather,
                            onValueChange = { favWeather = it },
                            label = { Text("Clima favorito") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = favPlan,
                        onValueChange = { favPlan = it },
                        label = { Text("Plan favorito") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = extraTastes,
                        onValueChange = { extraTastes = it },
                        label = { Text("Gustos adicionales / Alergias / Snacks") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (partner != null && partner.profile_completed == 1) {
                PartnerTastesCard(partner = partner)
            }

            Button(
                onClick = {
                    onSave(
                        relStart,
                        motto,
                        TastesDto(
                            shirt_size = shirtSize,
                            pants_size = pantsSize,
                            shoe_size = shoeSize,
                            coat_size = coatSize,
                            favorite_food = favFood,
                            favorite_flowers = favFlowers,
                            favorite_brands = favBrands,
                            favorite_series_movies = favMovies,
                            favorite_color = favColor,
                            favorite_weather = favWeather,
                            favorite_plan = favPlan,
                            additional_tastes = extraTastes
                        )
                    )
                },
                enabled = !isBusy && relStart.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Guardar Información de la Pareja", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PartnerTastesCard(partner: UserDto) {
    val t = partner.tastes
    val items = listOf(
        "Remera" to t.shirt_size,
        "Pantalón" to t.pants_size,
        "Calzado" to t.shoe_size,
        "Abrigo" to t.coat_size,
        "Comida" to t.favorite_food,
        "Flores" to t.favorite_flowers,
        "Marcas" to t.favorite_brands,
        "Series/Pelis" to t.favorite_series_movies,
        "Color" to t.favorite_color,
        "Clima" to t.favorite_weather,
        "Plan" to t.favorite_plan,
        "Extras" to t.additional_tastes
    ).filter { it.second.isNotBlank() }

    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Gustos y Talles de ${partner.first_name}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text("Sin detalles cargados aún.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items.forEach { (k, v) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(12.dp))
                        Text(v, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
