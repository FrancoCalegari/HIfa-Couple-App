package com.example.hifa.franco.calegari.ui.screens.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.data.model.GlobalEconomyProductDto
import com.example.hifa.franco.calegari.data.model.ShoppingListDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.FullscreenImageDialog
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.components.HifaNetworkImage
import com.example.hifa.franco.calegari.ui.components.formatMoney
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalEconomyTabContent(
    repo: HifaRepository,
    lists: List<ShoppingListDto>,
    productsVersion: Int,
    currency: String,
    debugMode: Boolean = false,
    onAddItemToList: (GlobalEconomyProductDto, ShoppingListDto) -> Unit
) {
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var selectedStore by remember { mutableStateOf("") }
    var selectedSort by remember { mutableStateOf("recent") }
    var offset by remember { mutableIntStateOf(0) }
    val pageSize = 40

    val initialCached = remember {
        repo.getCachedGlobalEconomy(limit = pageSize, offset = 0)?.data
    }
    var response by remember { mutableStateOf(initialCached) }
    var isLoading by remember { mutableStateOf(initialCached == null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var addToListItem by remember { mutableStateOf<GlobalEconomyProductDto?>(null) }
    var zoomImage by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(searchQuery) {
        delay(250)
        debouncedQuery = searchQuery.trim()
        offset = 0
    }

    LaunchedEffect(debouncedQuery, selectedCategory, selectedStore, selectedSort, offset, productsVersion, reloadNonce) {
        val cachedForQuery = repo.getCachedGlobalEconomy(
            query = debouncedQuery,
            category = selectedCategory,
            store = selectedStore,
            sort = selectedSort,
            limit = pageSize,
            offset = offset
        )?.data
        if (cachedForQuery != null) {
            response = cachedForQuery
            isLoading = false
        } else {
            isLoading = true
        }
        when (
            val res = repo.getProductsGlobalEconomy(
                query = debouncedQuery,
                category = selectedCategory,
                store = selectedStore,
                sort = selectedSort,
                limit = pageSize,
                offset = offset,
                forceNetwork = reloadNonce > 0
            )
        ) {
            is ApiResult.Success -> {
                response = res.data
                errorMessage = null
            }
            is ApiResult.Error -> {
                errorMessage = if (res.code == 404) {
                    if (debugMode) {
                        "El servidor actual aún no tiene publicado /api/v1/products/global-economy (HTTP 404)."
                    } else {
                        "Economía Global todavía no está disponible en el servidor."
                    }
                } else {
                    res.message
                }
            }
        }
        isLoading = false
    }

    val data = response
    if (isLoading && data == null) {
        HifaLoadingBox("Cargando economía global...")
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!errorMessage.isNullOrBlank()) {
            item {
                HifaErrorBanner(
                    message = errorMessage!!,
                    onDismiss = { errorMessage = null }
                )
            }
        }

        if (data != null) {
            val s = data.summary
            // Métricas resumen
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EconomyStatCard(
                            title = "Productos",
                            value = "${s.totalProducts}",
                            subtitle = "${s.publicCount} públicos · ${s.privateCount} privados",
                            modifier = Modifier.weight(1f)
                        )
                        EconomyStatCard(
                            title = "Precio promedio",
                            value = formatMoney(s.avgPrice, currency),
                            subtitle = "Mín ${formatMoney(s.minPrice, currency)} · Máx ${formatMoney(s.maxPrice, currency)}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EconomyStatCard(
                            title = "Lugares / Comercios",
                            value = "${s.storesCount}",
                            subtitle = "${s.categoriesCount} categorías activas",
                            modifier = Modifier.weight(1f)
                        )
                        EconomyStatCard(
                            title = "Comparativas",
                            value = "${data.cheapestComparisons.size}",
                            subtitle = "Productos con varios precios",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Lugares donde conseguir (filtro por comercio)
            if (data.storesSummary.isNotEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Lugares donde conseguir",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = selectedStore.isBlank(),
                                    onClick = {
                                        selectedStore = ""
                                        offset = 0
                                    },
                                    label = { Text("Todos") }
                                )
                                data.storesSummary.forEach { st ->
                                    val isSel = ProductLabelParser.normalizeSearch(selectedStore) ==
                                        ProductLabelParser.normalizeSearch(st.store_location)
                                    FilterChip(
                                        selected = isSel,
                                        onClick = {
                                            selectedStore = if (isSel) "" else st.store_location
                                            offset = 0
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = {
                                            Text("${st.store_location} (${st.count} · ${formatMoney(st.avgPrice, currency)})")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Comparativas de dónde es más barato conseguir
            if (data.cheapestComparisons.isNotEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Savings,
                                    contentDescription = null,
                                    tint = HifaSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Dónde está más barato conseguir",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            data.cheapestComparisons.take(8).forEach { comp ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                comp.name,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (comp.savingsAmount > 0.0) {
                                                HifaBadge(
                                                    text = "Ahorrás ${formatMoney(comp.savingsAmount, currency)}",
                                                    containerColor = HifaSuccess.copy(alpha = 0.16f),
                                                    contentColor = HifaSuccess
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "Más barato: ${comp.cheapestStore} (${formatMoney(comp.cheapestPrice, currency)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HifaSuccess
                                            )
                                        }
                                        Text(
                                            "Más caro: ${comp.highestStore} (${formatMoney(comp.highestPrice, currency)}) · ${comp.offersCount} precios",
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

            // Buscador y filtros
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Todos los productos (${data.totalFiltered})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { scope.launch { reloadNonce++ } },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                            }
                        }

                        if (isLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar producto, comercio, código...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "recent" to "Más recientes",
                                "cheapest" to "Más baratos",
                                "expensive" to "Más caros",
                                "name" to "A–Z"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedSort == key,
                                    onClick = {
                                        selectedSort = key
                                        offset = 0
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        if (data.categories.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = selectedCategory.isBlank(),
                                    onClick = {
                                        selectedCategory = ""
                                        offset = 0
                                    },
                                    label = { Text("Todas las categorías") }
                                )
                                data.categories.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory.equals(cat, ignoreCase = true),
                                        onClick = {
                                            selectedCategory = if (selectedCategory.equals(cat, ignoreCase = true)) "" else cat
                                            offset = 0
                                        },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (data.items.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No hay productos que coincidan con estos filtros.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(data.items, key = { it.id }) { prod ->
                    val hasCheaperElsewhere = prod.cheapest_store.isNotBlank() &&
                        ProductLabelParser.normalizeSearch(prod.cheapest_store) !=
                        ProductLabelParser.normalizeSearch(prod.store_location) &&
                        prod.cheapest_price < prod.price

                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (prod.image_url.isNotBlank()) {
                                    HifaNetworkImage(
                                        url = prod.image_url,
                                        contentDescription = prod.name,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { zoomImage = prod.image_url to prod.name }
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Inventory2,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        HifaBadge(text = prod.category.ifBlank { "General" })
                                        if (prod.store_location.isNotBlank()) {
                                            HifaBadge(text = prod.store_location)
                                        }
                                    }
                                    Text(
                                        prod.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val measureText = remember(prod.measure_value, prod.measure_unit) {
                                        prod.measureLabel()
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            formatMoney(prod.price, currency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "· Cant: ${prod.quantity.ifBlank { "1" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (measureText.isNotBlank()) {
                                            HifaBadge(text = measureText)
                                        }
                                    }
                                    when {
                                        hasCheaperElsewhere -> {
                                            HifaBadge(
                                                text = "Más barato en ${prod.cheapest_store} (${formatMoney(prod.cheapest_price, currency)})",
                                                containerColor = HifaSuccess.copy(alpha = 0.16f),
                                                contentColor = HifaSuccess
                                            )
                                        }
                                        prod.cheapest_store.isNotBlank() && prod.price > 0.0 -> {
                                            Text(
                                                "${prod.cheapest_store} · Mejor precio",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HifaSuccess
                                            )
                                        }
                                    }
                                }
                            }

                            if (lists.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            if (lists.size == 1) {
                                                onAddItemToList(prod, lists.first())
                                            } else {
                                                addToListItem = prod
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.AddShoppingCart,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("A lista", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // Paginación
                val endIdx = (offset + data.items.size).coerceAtMost(data.totalFiltered)
                if (data.totalFiltered > pageSize || offset > 0) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Mostrando ${if (data.totalFiltered == 0) 0 else offset + 1}–$endIdx de ${data.totalFiltered}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { offset = (offset - pageSize).coerceAtLeast(0) },
                                    enabled = offset > 0 && !isLoading
                                ) {
                                    Text("Anterior")
                                }
                                OutlinedButton(
                                    onClick = { offset += pageSize },
                                    enabled = endIdx < data.totalFiltered && !isLoading
                                ) {
                                    Text("Siguiente")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomImage?.let { (url, title) ->
        FullscreenImageDialog(
            url = url,
            title = title,
            onDismiss = { zoomImage = null }
        )
    }

    addToListItem?.let { prod ->
        AlertDialog(
            onDismissRequest = { addToListItem = null },
            title = { Text("Sumar a una lista") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Elige en qué lista agregar \"${prod.name}\" (${formatMoney(prod.price, currency)}):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    lists.forEach { list ->
                        FilledTonalButton(
                            onClick = {
                                addToListItem = null
                                onAddItemToList(prod, list)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(list.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { addToListItem = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun EconomyStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
