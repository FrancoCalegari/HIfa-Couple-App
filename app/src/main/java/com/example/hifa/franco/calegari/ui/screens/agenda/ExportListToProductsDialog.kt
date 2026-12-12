package com.example.hifa.franco.calegari.ui.screens.agenda

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.MeasureInputGroup
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class ExportListItemDraft(
    val index: Int,
    val itemId: Int,
    val name: String,
    val priceText: String,
    val quantity: String,
    val measureValueText: String,
    val measureUnit: String,
    val category: String,
    val storeLocation: String,
    val isLinked: Boolean,
    val productName: String,
    val checked: Boolean,
    val included: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportListToProductsDialog(
    repo: HifaRepository,
    list: ShoppingListDto,
    catalogProducts: List<ProductDto>,
    debugMode: Boolean = false,
    onDismiss: () -> Unit,
    onExported: (ExportListToProductsResponse) -> Unit
) {
    val scope = rememberCoroutineScope()

    var storeLocation by remember(list.id) { mutableStateOf("") }
    var defaultVisibility by remember(list.id) { mutableStateOf("private") }
    var defaultCategory by remember(list.id) { mutableStateOf("") }
    var linkItems by remember(list.id) { mutableStateOf(true) }
    var filter by remember(list.id) { mutableStateOf("all") } // all | plain | checked

    var drafts by remember(list.id) {
        val items = list.items
        val hasPlain = items.any { it.product_id == null }
        mutableStateOf(
            items.mapIndexed { idx, it ->
                val rawMeasureVal = it.effectiveMeasureValue()
                val rawMeasureUnit = it.effectiveMeasureUnit()
                val cleanPrice = if (it.price <= 0.0) ""
                else if (abs(it.price - it.price.toLong()) < 0.005) it.price.toLong().toString()
                else it.price.toString()
                ExportListItemDraft(
                    index = idx,
                    itemId = it.id,
                    name = it.name,
                    priceText = cleanPrice,
                    quantity = it.quantity.ifBlank { "1" },
                    measureValueText = MeasureHelper.formatMeasureNumber(rawMeasureVal),
                    measureUnit = rawMeasureUnit,
                    category = it.category.ifBlank { it.product_category }.ifBlank { "General" },
                    storeLocation = "",
                    isLinked = it.product_id != null,
                    productName = it.product_name,
                    checked = it.checked == 1,
                    included = if (hasPlain) it.product_id == null else true
                )
            }
        )
    }

    var isExporting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val originSuggestions = remember(catalogProducts) {
        (listOf("Tadicor", "Vea", "Carrefour", "ChangoMás", "Feria", "Verdulería") +
            catalogProducts.map { it.store_location.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    val selectedCount = remember(drafts) { drafts.count { it.included && it.name.isNotBlank() } }
    val plainCount = remember(drafts) { drafts.count { !it.isLinked } }
    val linkedCount = remember(drafts) { drafts.size - plainCount }

    val visibleDrafts = remember(drafts, filter) {
        when (filter) {
            "plain" -> drafts.filter { !it.isLinked }
            "checked" -> drafts.filter { it.checked }
            else -> drafts
        }
    }

    fun submitExport() {
        val selected = drafts.filter { it.included && it.name.isNotBlank() }
        if (selected.isEmpty()) {
            errorMessage = "Selecciona al menos un producto para exportar."
            return
        }
        scope.launch {
            isExporting = true
            errorMessage = null

            val requestItems = selected.map { d ->
                val resolvedMeasure = MeasureHelper.normalizeMeasure(d.measureValueText, d.measureUnit)
                val parsedPrice = d.priceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                ExportListProductItemRequest(
                    included = true,
                    itemId = d.itemId,
                    name = d.name.trim(),
                    price = parsedPrice,
                    quantity = d.quantity.trim().ifBlank { "1" },
                    measure_value = resolvedMeasure.value,
                    measure_unit = resolvedMeasure.unit,
                    category = d.category.trim().ifBlank { defaultCategory.ifBlank { "General" } },
                    storeLocation = d.storeLocation.trim().ifBlank { storeLocation.trim() }
                )
            }

            when (
                val res = repo.exportListToProducts(
                    listId = list.id,
                    req = ExportListToProductsRequest(
                        storeLocation = storeLocation.trim(),
                        defaultVisibility = defaultVisibility,
                        defaultCategory = defaultCategory.trim(),
                        linkItems = linkItems,
                        items = requestItems
                    )
                )
            ) {
                is ApiResult.Success -> {
                    isExporting = false
                    onExported(res.data)
                }
                is ApiResult.Error -> {
                    isExporting = false
                    errorMessage = if (res.code == 404 && !debugMode) {
                        "No se pudo exportar la lista en este momento."
                    } else {
                        res.message
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Exportar \"${list.name}\"",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (!isExporting) onDismiss() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                        }
                    },
                    actions = {
                        Button(
                            onClick = { submitExport() },
                            enabled = selectedCount > 0 && !isExporting,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Exportar ($selectedCount)")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (!errorMessage.isNullOrBlank()) {
                    item {
                        HifaErrorBanner(
                            message = errorMessage,
                            onDismiss = { errorMessage = null }
                        )
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                "Selecciona los ítems que quieres guardar en Productos y define su origen o comercio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = storeLocation,
                                onValueChange = { storeLocation = it },
                                label = { Text("Origen / Comercio (opcional)") },
                                placeholder = { Text("Ej: Tadicor, Vea, Feria") },
                                leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                originSuggestions.take(8).forEach { st ->
                                    FilterChip(
                                        selected = storeLocation.equals(st, ignoreCase = true),
                                        onClick = {
                                            storeLocation = if (storeLocation.equals(st, ignoreCase = true)) "" else st
                                        },
                                        label = { Text(st, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Visibilidad:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilterChip(
                                    selected = defaultVisibility == "private",
                                    onClick = { defaultVisibility = "private" },
                                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Privados") }
                                )
                                FilterChip(
                                    selected = defaultVisibility == "public",
                                    onClick = { defaultVisibility = "public" },
                                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Públicos") }
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Categoría por defecto (para ítems sin categoría):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    FilterChip(
                                        selected = defaultCategory.isBlank(),
                                        onClick = { defaultCategory = "" },
                                        label = { Text("Cada ítem / General", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    ProductLabelParser.DEFAULT_CATEGORIES.filter { it != "General" }.forEach { cat ->
                                        val isSel = defaultCategory.equals(cat, ignoreCase = true)
                                        FilterChip(
                                            selected = isSel,
                                            onClick = {
                                                val next = if (isSel) "" else cat
                                                defaultCategory = next
                                                if (next.isNotBlank()) {
                                                    drafts = drafts.map { d ->
                                                        if (d.category.isBlank() || d.category == "General") {
                                                            d.copy(category = next)
                                                        } else {
                                                            d
                                                        }
                                                    }
                                                }
                                            },
                                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { linkItems = !linkItems }
                            ) {
                                Text(
                                    "Vincular automáticamente ítems de texto plano",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Switch(checked = linkItems, onCheckedChange = { linkItems = it })
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            HifaBadge(
                                text = "$selectedCount seleccionado(s)",
                                containerColor = HifaSuccess.copy(alpha = 0.16f),
                                contentColor = HifaSuccess
                            )
                            HifaBadge(text = "$plainCount texto plano")
                            if (linkedCount > 0) {
                                HifaBadge(text = "$linkedCount ya vinculados")
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = filter == "all",
                                onClick = { filter = "all" },
                                label = { Text("Todos") }
                            )
                            FilterChip(
                                selected = filter == "plain",
                                onClick = { filter = "plain" },
                                label = { Text("Solo texto plano") }
                            )
                            FilterChip(
                                selected = filter == "checked",
                                onClick = { filter = "checked" },
                                label = { Text("Solo comprados") }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val visibleIndices = visibleDrafts.map { it.index }.toSet()
                            TextButton(
                                onClick = {
                                    drafts = drafts.map { d ->
                                        if (d.index in visibleIndices) d.copy(included = true) else d
                                    }
                                }
                            ) {
                                Text("Marcar visibles")
                            }
                            TextButton(
                                onClick = {
                                    drafts = drafts.map { it.copy(included = false) }
                                }
                            ) {
                                Text("Desmarcar todos")
                            }
                        }
                    }
                }

                if (visibleDrafts.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No hay ítems en este filtro.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(visibleDrafts, key = { it.index }) { draft ->
                        ExportItemDraftCard(
                            draft = draft,
                            onUpdate = { updated ->
                                drafts = drafts.map { if (it.index == updated.index) updated else it }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportItemDraftCard(
    draft: ExportListItemDraft,
    onUpdate: (ExportListItemDraft) -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (draft.included) MaterialTheme.colorScheme.outlineVariant
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (draft.included) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = draft.included,
                    onCheckedChange = { onUpdate(draft.copy(included = it)) }
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (draft.isLinked) {
                        HifaBadge(text = "Ya vinculado (creará nuevo)")
                    } else {
                        HifaBadge(
                            text = "Texto plano (se vinculará)",
                            containerColor = HifaSuccess.copy(alpha = 0.16f),
                            contentColor = HifaSuccess
                        )
                    }
                    HifaBadge(text = if (draft.checked) "Comprado" else "Pendiente")
                }

                Box {
                    AssistChip(
                        onClick = { showCategoryMenu = true },
                        label = {
                            Text(
                                draft.category.ifBlank { "General" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.ArrowDropDown,
                                contentDescription = "Categoría",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    DropdownMenu(
                        expanded = showCategoryMenu,
                        onDismissRequest = { showCategoryMenu = false }
                    ) {
                        val cats = (ProductLabelParser.DEFAULT_CATEGORIES + draft.category)
                            .filter { it.isNotBlank() }
                            .distinct()
                        cats.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    showCategoryMenu = false
                                    onUpdate(draft.copy(category = cat))
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draft.name,
                onValueChange = { onUpdate(draft.copy(name = it)) },
                label = { Text("Nombre del producto") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = draft.priceText,
                    onValueChange = { raw ->
                        onUpdate(draft.copy(priceText = raw.filter { it.isDigit() || it == '.' || it == ',' }))
                    },
                    label = { Text("Precio") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.quantity,
                    onValueChange = { onUpdate(draft.copy(quantity = it)) },
                    label = { Text("Cant.") },
                    singleLine = true,
                    modifier = Modifier.weight(0.75f)
                )
            }

            MeasureInputGroup(
                valueText = draft.measureValueText,
                onValueChange = { onUpdate(draft.copy(measureValueText = it)) },
                unit = draft.measureUnit,
                onUnitChange = { onUpdate(draft.copy(measureUnit = it)) },
                valueLabel = "Peso / Vol.",
                valuePlaceholder = "Ej: 500, 1.5"
            )

            OutlinedTextField(
                value = draft.storeLocation,
                onValueChange = { onUpdate(draft.copy(storeLocation = it)) },
                label = { Text("Origen (opcional, hereda el global)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
