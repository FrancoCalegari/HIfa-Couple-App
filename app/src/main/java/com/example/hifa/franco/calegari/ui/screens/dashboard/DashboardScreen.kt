package com.example.hifa.franco.calegari.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.DashboardResponse
import com.example.hifa.franco.calegari.data.model.NotificationDto
import com.example.hifa.franco.calegari.data.model.TastesDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    repo: HifaRepository,
    currency: String,
    notifications: List<NotificationDto>,
    unreadCount: Int,
    onMarkNotificationsRead: () -> Unit,
    onRefreshSession: () -> Unit,
    onNavigateToTab: (String) -> Unit,
    syncRevision: Long = 0L
) {
    val initialCached = remember { repo.getCachedDashboard()?.data }
    var dashboard by remember { mutableStateOf(initialCached) }
    var isLoading by remember { mutableStateOf(initialCached == null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showNotifSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load(refresh: Boolean = false) {
        if (refresh) isRefreshing = true else if (dashboard == null) isLoading = true
        error = null
        when (val res = repo.getDashboard(forceNetwork = refresh)) {
            is ApiResult.Success -> dashboard = res.data
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
        isRefreshing = false
    }

    LaunchedEffect(Unit) { load() }

    LaunchedEffect(syncRevision) {
        if (syncRevision > 0L) {
            repo.getCachedDashboard()?.data?.let { cached ->
                dashboard = cached
                isLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hifa Parejas", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        showNotifSheet = true
                        onMarkNotificationsRead()
                    }) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(unreadCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notificaciones")
                        }
                    }
                    IconButton(onClick = {
                        scope.launch {
                            onRefreshSession()
                            load(refresh = true)
                        }
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    onRefreshSession()
                    load(refresh = true)
                }
            },
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            if (isLoading && dashboard == null) {
                HifaLoadingBox("Cargando tu dashboard...")
            } else {
                val d = dashboard
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (!error.isNullOrBlank()) {
                        item {
                            HifaErrorBanner(message = error, onDismiss = { error = null })
                        }
                    }

                    if (d != null) {
                        // Hero Card
                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    HifaBrandLight.copy(alpha = 0.14f),
                                                    HifaLogoTeal.copy(alpha = 0.14f)
                                                )
                                            )
                                        )
                                        .padding(20.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            HifaAvatar(d.me.avatar_url, d.me.first_name, size = 62.dp)
                                            Icon(
                                                Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                            HifaAvatar(d.partner.avatar_url, d.partner.first_name, size = 62.dp)
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = "${d.me.first_name} & ${d.partner.first_name}",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${d.days_together} días juntos",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Desde el ${d.relationship_start}" +
                                                if (d.motto.isNotBlank()) " · “${d.motto}”" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Key Metrics Row
                        item {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).clickable { onNavigateToTab("economy") }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.AccountBalanceWallet,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Balance", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = formatMoney(d.balance, currency),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Mes: -${formatMoney(d.month_expense, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f).clickable { onNavigateToTab("daily") }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.LocalFireDepartment,
                                                contentDescription = null,
                                                tint = HifaDanger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Racha", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "${d.streak_count} días",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Récord ${d.longest_streak} · Hoy ${d.answered_today}/2",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Highlights Card (Cravings, Capsule, Cycle)
                        item {
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("cravings") }
                                    ) {
                                        Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = if (d.pending_cravings > 0) "${d.pending_cravings} antojo(s) por responder" else "Sin antojos pendientes",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (d.pending_cravings > 0) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("capsules") }
                                    ) {
                                        Icon(Icons.Rounded.HourglassBottom, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = if (d.next_capsule != null) "Próxima cápsula: ${d.next_capsule.title} (${d.next_capsule.unlock_at.replace("T", " ")})" else "Sin cápsulas selladas",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    if (d.next_period.isNotBlank()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("cycle") }
                                        ) {
                                            Icon(Icons.Rounded.Spa, contentDescription = null, tint = HifaBrandDark)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "Próximo ciclo estimado: ${d.next_period}",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Week Plan
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("plans") }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = HifaWarning)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Plan de la semana", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Ver planes →", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (d.week_plan != null) {
                                        Text(d.week_plan.title, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.height(4.dp))
                                        HifaBadge(text = d.week_plan.category)
                                    } else {
                                        Text("Aún no eligieron el plan de esta semana.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        // Pending Tasks
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("agenda") }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Checklist, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Tareas pendientes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Ir a Agenda →", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (d.pending_tasks.isEmpty()) {
                                        Text("¡Todo al día!", color = HifaSuccess, fontWeight = FontWeight.Medium)
                                    } else {
                                        d.pending_tasks.forEach { t ->
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(t.title, fontWeight = FontWeight.Medium)
                                                    if (t.due_datetime.isNotBlank()) {
                                                        Text(
                                                            t.due_datetime.replace("T", " "),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                HifaBadge(text = t.priority)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Upcoming Events
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("agenda") }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Próximos eventos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (d.upcoming_events.isEmpty()) {
                                        Text("Sin eventos próximos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        d.upcoming_events.forEach { e ->
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                            ) {
                                                Text(e.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                                Text(
                                                    e.start_datetime.replace("T", " "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Active Goals
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("goals") }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Metas activas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Ver metas →", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    if (d.active_goals.isEmpty()) {
                                        Text("Sin metas activas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        d.active_goals.forEach { g ->
                                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                Text(g.title, fontWeight = FontWeight.Medium)
                                                if (g.goal_type != "time") {
                                                    val pct = (g.current_value / g.target_value.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                                                    Spacer(Modifier.height(4.dp))
                                                    LinearProgressIndicator(
                                                        progress = { pct },
                                                        modifier = Modifier.fillMaxWidth().height(7.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quick Tastes ("Gustos rápidos")
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigateToTab("profile") }
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Gustos rápidos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        Text("Ver perfil →", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                    }
                                    TasteQuickBlock(personName = d.partner.first_name.ifBlank { "Pareja" }, tastes = d.partner.tastes)
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                    TasteQuickBlock(personName = d.me.first_name.ifBlank { "Yo" }, tastes = d.me.tastes)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotifSheet) {
        ModalBottomSheet(onDismissRequest = { showNotifSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Notificaciones", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (notifications.isEmpty()) {
                    Text("No hay notificaciones todavía.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 420.dp)
                    ) {
                        items(notifications, key = { it.id }) { n ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (n.read == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(n.title, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(n.body, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        n.created_at,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteQuickBlock(
    personName: String,
    tastes: TastesDto
) {
    val entries = buildList {
        if (tastes.favorite_food.isNotBlank()) add("Comida" to tastes.favorite_food)
        if (tastes.favorite_flowers.isNotBlank()) add("Flores" to tastes.favorite_flowers)
        if (tastes.favorite_color.isNotBlank()) add("Color" to tastes.favorite_color)
        if (tastes.favorite_brands.isNotBlank()) add("Marcas" to tastes.favorite_brands)
        if (tastes.favorite_series_movies.isNotBlank()) add("Series/Pelis" to tastes.favorite_series_movies)
        if (tastes.favorite_plan.isNotBlank()) add("Plan fav." to tastes.favorite_plan)
        if (tastes.favorite_weather.isNotBlank()) add("Clima" to tastes.favorite_weather)
        val sizes = listOfNotNull(
            tastes.shirt_size.takeIf { it.isNotBlank() }?.let { "Remera $it" },
            tastes.pants_size.takeIf { it.isNotBlank() }?.let { "Pant. $it" },
            tastes.shoe_size.takeIf { it.isNotBlank() }?.let { "Calz. $it" },
            tastes.coat_size.takeIf { it.isNotBlank() }?.let { "Abrigo $it" }
        ).joinToString(" · ")
        if (sizes.isNotBlank()) add("Talles" to sizes)
        if (tastes.additional_tastes.isNotBlank()) add("Extra" to tastes.additional_tastes)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(personName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (entries.isEmpty()) {
            Text(
                "Sin gustos cargados todavía.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                entries.forEach { (k, v) ->
                    HifaBadge(text = "$k: $v")
                }
            }
        }
    }
}
