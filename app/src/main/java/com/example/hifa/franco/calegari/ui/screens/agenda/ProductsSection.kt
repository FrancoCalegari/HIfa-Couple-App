package com.example.hifa.franco.calegari.ui.screens.agenda

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.core.scanner.HybridScanResult
import com.example.hifa.franco.calegari.core.scanner.ProductHybridPipeline
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.data.model.ProductDto
import com.example.hifa.franco.calegari.data.model.ProductUpsertRequest
import com.example.hifa.franco.calegari.data.model.ShoppingListDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.FullscreenImageDialog
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaNetworkImage
import com.example.hifa.franco.calegari.ui.components.MeasureInputGroup
import com.example.hifa.franco.calegari.ui.components.formatMoney
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductsTabContent(
    products: List<ProductDto>,
    lists: List<ShoppingListDto>,
    currency: String,
    onOpenNewProduct: () -> Unit,
    onOpenQuickScan: () -> Unit,
    onOpenReceiptScanner: () -> Unit,
    onEditProduct: (ProductDto) -> Unit,
    onDeleteProduct: (ProductDto) -> Unit,
    onAddProductToList: (ProductDto, ShoppingListDto) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var visibilityFilter by remember { mutableStateOf("all") } // all | mine | public
    var categoryFilter by remember { mutableStateOf("") }
    var zoomImageUrl by remember { mutableStateOf<Pair<String, String>?>(null) }
    var addToListProduct by remember { mutableStateOf<ProductDto?>(null) }

    val extraDynamicCategories = remember(products) {
        val quickNorms = ProductLabelParser.QUICK_PRODUCT_SECTIONS.map { ProductLabelParser.normalizeSearch(it) }.toSet()
        products.map { it.category.trim() }
            .filter { cat ->
                cat.isNotBlank() &&
                    ProductLabelParser.normalizeSearch(cat) !in quickNorms &&
                    !ProductLabelParser.matchesCategoryFilter(cat, "Frutas y verduras")
            }
            .distinctBy { ProductLabelParser.normalizeSearch(it) }
            .sorted()
    }

    val filteredProducts = remember(products, searchQuery, visibilityFilter, categoryFilter) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            when (visibilityFilter) {
                "mine" -> if (!p.can_edit) return@filter false
                "public" -> if (p.visibility != "public") return@filter false
            }
            if (categoryFilter.isNotBlank() && !ProductLabelParser.matchesCategoryFilter(p.category, categoryFilter)) {
                return@filter false
            }
            if (q.isNotBlank()) {
                val hay = "${p.name} ${p.description} ${p.category} ${p.barcode} ${p.store_location}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Productos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        HifaBadge(text = "${filteredProducts.size}")
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onOpenQuickScan,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Escanear")
                        }
                        OutlinedButton(
                            onClick = onOpenNewProduct,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Agregar")
                        }
                    }

                    FilledTonalButton(
                        onClick = onOpenReceiptScanner,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Escanear ticket de compra")
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar producto...") },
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
                            "all" to "Todos",
                            "mine" to "Nuestros",
                            "public" to "Públicos"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = visibilityFilter == key,
                                onClick = { visibilityFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = categoryFilter.isBlank(),
                            onClick = { categoryFilter = "" },
                            label = { Text("Todos") }
                        )
                        (ProductLabelParser.QUICK_PRODUCT_SECTIONS + extraDynamicCategories).forEach { cat ->
                            val isSelected = ProductLabelParser.normalizeSearch(categoryFilter) ==
                                ProductLabelParser.normalizeSearch(cat)
                            FilterChip(
                                selected = isSelected,
                                onClick = { categoryFilter = if (isSelected) "" else cat },
                                leadingIcon = if (cat == "Frutas y verduras") {
                                    {
                                        Icon(
                                            Icons.Rounded.Eco,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }
        }

        if (filteredProducts.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "Todavía no hay productos. Escanea o agrega uno.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredProducts, key = { it.id }) { prod ->
                ProductCard(
                    product = prod,
                    currency = currency,
                    hasLists = lists.isNotEmpty(),
                    onImageClick = {
                        if (prod.image_url.isNotBlank()) {
                            zoomImageUrl = prod.image_url to prod.name
                        }
                    },
                    onAddToList = {
                        if (lists.size == 1) {
                            onAddProductToList(prod, lists.first())
                        } else if (lists.isNotEmpty()) {
                            addToListProduct = prod
                        }
                    },
                    onEdit = { onEditProduct(prod) },
                    onDelete = { onDeleteProduct(prod) }
                )
            }
        }
    }

    zoomImageUrl?.let { (url, title) ->
        FullscreenImageDialog(
            url = url,
            title = title,
            onDismiss = { zoomImageUrl = null }
        )
    }

    addToListProduct?.let { prod ->
        AlertDialog(
            onDismissRequest = { addToListProduct = null },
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
                                addToListProduct = null
                                onAddProductToList(prod, list)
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
                TextButton(onClick = { addToListProduct = null }) { Text("Cancelar") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductCard(
    product: ProductDto,
    currency: String,
    hasLists: Boolean,
    onImageClick: () -> Unit,
    onAddToList: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isPublic = product.visibility == "public"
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
                if (product.image_url.isNotBlank()) {
                    HifaNetworkImage(
                        url = product.image_url,
                        contentDescription = product.name,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onImageClick)
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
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
                        HifaBadge(
                            text = if (isPublic) "Público" else "Privado",
                            containerColor = if (isPublic) HifaSuccess.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isPublic) HifaSuccess
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (product.is_pack) {
                            HifaBadge(text = "Pack")
                        }
                        HifaBadge(text = product.category.ifBlank { "General" })
                        if (product.store_location.isNotBlank()) {
                            HifaBadge(text = product.store_location)
                        }
                    }

                    Text(
                        product.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val measureText = remember(product.measure_value, product.measure_unit) {
                        product.measureLabel()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            formatMoney(product.price, currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "· Cant: ${product.quantity.ifBlank { "1" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (measureText.isNotBlank()) {
                            HifaBadge(text = measureText)
                        }
                    }

                    if (product.barcode.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                product.barcode,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (product.description.isNotBlank()) {
                Text(
                    product.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasLists) {
                    FilledTonalButton(
                        onClick = onAddToList,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("A lista", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Text(
                        "Crea una lista para sumarlo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (product.can_edit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar producto", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar producto",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        "Catálogo público",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun QuickAddProductToListDialog(
    listName: String,
    products: List<ProductDto>,
    currency: String,
    onDismiss: () -> Unit,
    onSelectProduct: (ProductDto) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(products, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) products
        else products.filter {
            "${it.name} ${it.category} ${it.barcode}".lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sumar a \"$listName\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filtrar producto...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (filtered.isEmpty()) {
                        Text(
                            "Sin coincidencias.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        filtered.forEach { prod ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectProduct(prod) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val measureLabel = prod.measureLabel()
                                        val metaText = buildString {
                                            append("${prod.quantity.ifBlank { "1" }} u.")
                                            if (measureLabel.isNotBlank()) append(" · $measureLabel")
                                            append(" · ${prod.category}")
                                        }
                                        Text(
                                            metaText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        formatMoney(prod.price, currency),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductEditorDialog(
    repo: HifaRepository,
    existingProduct: ProductDto? = null,
    initialBarcode: String = "",
    initialCapturedBitmap: Bitmap? = null,
    initialExtraBitmaps: List<Bitmap> = emptyList(),
    debugMode: Boolean = false,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isEdit = existingProduct != null && existingProduct.id > 0

    var name by remember { mutableStateOf(existingProduct?.name.orEmpty()) }
    var description by remember { mutableStateOf(existingProduct?.description.orEmpty()) }
    var priceText by remember {
        mutableStateOf(
            existingProduct?.price?.takeIf { it > 0.0 }?.let {
                if ((it % 1.0) == 0.0) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var quantity by remember { mutableStateOf(existingProduct?.quantity?.ifBlank { "1" } ?: "1") }
    var measureValueText by remember {
        mutableStateOf(MeasureHelper.formatMeasureNumber(existingProduct?.measure_value))
    }
    var measureUnit by remember {
        mutableStateOf(MeasureHelper.normalizeMeasureUnit(existingProduct?.measure_unit))
    }
    var isPack by remember { mutableStateOf(existingProduct?.is_pack == true) }
    var category by remember { mutableStateOf(existingProduct?.category?.ifBlank { "General" } ?: "General") }
    var storeLocation by remember { mutableStateOf(existingProduct?.store_location.orEmpty()) }
    var barcode by remember { mutableStateOf(existingProduct?.barcode?.ifBlank { initialBarcode } ?: initialBarcode) }
    var visibility by remember { mutableStateOf(if (existingProduct?.visibility == "public") "public" else "private") }
    var existingImageUrl by remember { mutableStateOf(existingProduct?.image_url.orEmpty()) }
    var existingExtraImages by remember { mutableStateOf(existingProduct?.extra_images.orEmpty()) }
    var ocrRawText by remember { mutableStateOf(existingProduct?.ocr_raw_text.orEmpty()) }

    var pendingMainBitmap by remember { mutableStateOf(initialCapturedBitmap) }
    var pendingMainUri by remember { mutableStateOf<Uri?>(null) }
    var pendingExtraBitmaps by remember { mutableStateOf(initialExtraBitmaps) }
    var pendingExtraUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    var showScanner by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var scanStatus by remember { mutableStateOf<String?>(null) }
    var lastScanResult by remember { mutableStateOf<HybridScanResult?>(null) }
    var showStructuredJson by remember { mutableStateOf(false) }
    var showRawOcrText by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun applyScanResult(res: HybridScanResult, overwriteExisting: Boolean) {
        lastScanResult = res
        if (res.barcode.isNotBlank() && (barcode.isBlank() || overwriteExisting)) {
            barcode = res.barcode
        }
        if (res.structured.nombre.isNotBlank() && (name.isBlank() || overwriteExisting)) {
            name = res.structured.nombre
        }
        if (res.description.isNotBlank() && (description.isBlank() || overwriteExisting)) {
            description = res.description
        }
        val matchedQty = res.matchedHifaProduct?.quantity.orEmpty().trim()
        if (matchedQty.isNotBlank() && (quantity.isBlank() || quantity == "1" || overwriteExisting)) {
            quantity = matchedQty
        }
        val scanMeasure = if (res.measureValue != null && res.measureValue > 0.0 && res.measureUnit.isNotBlank()) {
            MeasureHelper.normalizeMeasure(res.measureValue, res.measureUnit)
        } else {
            MeasureHelper.parseMeasureString(res.structured.contenido_neto)
        }
        if (scanMeasure.value != null && scanMeasure.unit.isNotBlank() && (measureValueText.isBlank() || overwriteExisting)) {
            measureValueText = MeasureHelper.formatMeasureNumber(scanMeasure.value)
            measureUnit = scanMeasure.unit
        } else if (res.structured.contenido_neto.isNotBlank() && (quantity.isBlank() || quantity == "1" || overwriteExisting)) {
            quantity = res.structured.contenido_neto
        }
        if (res.structured.categoria.isNotBlank() && (category.isBlank() || category == "General" || overwriteExisting)) {
            category = res.structured.categoria
        }
        if (res.storeLocation.isNotBlank() && (storeLocation.isBlank() || overwriteExisting)) {
            storeLocation = res.storeLocation
        }
        if (res.price != null && res.price > 0.0 && (priceText.isBlank() || overwriteExisting)) {
            priceText = if ((res.price % 1.0) == 0.0) res.price.toLong().toString() else res.price.toString()
        }
        if (res.isPack) isPack = true
        if (res.ocrRawText.isNotBlank()) ocrRawText = res.ocrRawText
        if (res.suggestedImageUrl.isNotBlank() && existingImageUrl.isBlank() && pendingMainBitmap == null && pendingMainUri == null) {
            existingImageUrl = res.suggestedImageUrl
        }
        scanStatus = buildString {
            append(res.sourceLabel.ifBlank { "Escaneo finalizado" })
            if (res.stepsExecuted.isNotEmpty()) {
                append(" · ")
                append(res.stepsExecuted.joinToString(" → "))
            }
        }
    }

    suspend fun collectAllLocalBitmaps(): List<Bitmap> {
        val list = mutableListOf<Bitmap>()
        pendingMainBitmap?.let { list += it }
        pendingMainUri?.let { uri ->
            MediaResolver.decodeBitmapFromUri(context, uri, maxDimension = 1280)?.let { list += it }
        }
        list += pendingExtraBitmaps
        pendingExtraUris.take(4).forEach { uri ->
            MediaResolver.decodeBitmapFromUri(context, uri, maxDimension = 1280)?.let { list += it }
        }
        return list
    }

    fun runBarcodeLookup(code: String) {
        val clean = code.trim()
        if (clean.isBlank()) {
            formError = "Ingresa o escanea un código de barras."
            return
        }
        scope.launch {
            isAnalyzing = true
            formError = null
            scanStatus = "Buscando código $clean en Hifa DB y Open Food Facts..."
            val res = ProductHybridPipeline.lookupByBarcode(repo, clean)
            applyScanResult(res, overwriteExisting = !isEdit)
            isAnalyzing = false
        }
    }

    fun runHybridOcrAndVlm(overwriteExisting: Boolean = true) {
        scope.launch {
            isAnalyzing = true
            formError = null
            scanStatus = "Ejecutando Pipeline Híbrido (ML Kit Barcode → OCR v2 → VLM)..."
            val bitmaps = collectAllLocalBitmaps()
            if (bitmaps.isEmpty() && barcode.isBlank()) {
                formError = "Saca o elige una foto, o ingresa un código de barras."
                isAnalyzing = false
                return@launch
            }
            val res = ProductHybridPipeline.runFullHybridPipeline(
                repo = repo,
                bitmaps = bitmaps,
                existingBarcode = barcode,
                currentDescription = description
            )
            applyScanResult(res, overwriteExisting = overwriteExisting)
            isAnalyzing = false
        }
    }

    // Auto-run pipeline if opened directly from Quick Scan
    LaunchedEffect(Unit) {
        if (!isEdit && (initialCapturedBitmap != null || initialExtraBitmaps.isNotEmpty() || initialBarcode.isNotBlank())) {
            if (initialCapturedBitmap != null || initialExtraBitmaps.isNotEmpty()) {
                runHybridOcrAndVlm(overwriteExisting = true)
            } else if (initialBarcode.isNotBlank()) {
                runBarcodeLookup(initialBarcode)
            }
        }
    }

    val mainPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingMainUri = uri
            pendingMainBitmap = null
            // Automatically inspect picked photo with ML Kit Barcode + OCR + VLM
            runHybridOcrAndVlm(overwriteExisting = !isEdit)
        }
    }

    val extraPhotosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingExtraUris = (pendingExtraUris + uris).distinct().take(5)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                if (isEdit) "Editar Producto" else "Cargar Producto",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (!formError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            formError!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Botones de escaneo y fotos (sin explicaciones técnicas)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = { showScanner = true },
                        enabled = !isAnalyzing && !isSaving,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Escanear", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            mainPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isAnalyzing && !isSaving,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Galería", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            extraPhotosPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isAnalyzing && !isSaving,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Fotos", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = { runHybridOcrAndVlm(overwriteExisting = true) },
                        enabled = !isAnalyzing && !isSaving,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (isAnalyzing) "Leyendo..." else "Autocompletar",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (isAnalyzing && !debugMode) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // Información técnica visible solo en Modo Debug (desde Configuración)
                if (debugMode && (!scanStatus.isNullOrBlank() || !lastScanResult?.rawStructuredJson.isNullOrBlank() || ocrRawText.isNotBlank())) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Text(
                                "Debug",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!scanStatus.isNullOrBlank()) {
                                Text(
                                    scanStatus!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            val structuredJson = lastScanResult?.rawStructuredJson
                            if (!structuredJson.isNullOrBlank() || ocrRawText.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!structuredJson.isNullOrBlank()) {
                                        TextButton(
                                            onClick = { showStructuredJson = !showStructuredJson },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                if (showStructuredJson) "Ocultar JSON" else "Ver JSON",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    if (ocrRawText.isNotBlank()) {
                                        TextButton(
                                            onClick = { showRawOcrText = !showRawOcrText },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                if (showRawOcrText) "Ocultar texto leído" else "Ver texto leído",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                            if (showStructuredJson && !structuredJson.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        structuredJson,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            if (showRawOcrText && ocrRawText.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        ocrRawText,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Image previews (1ª foto principal + 2ª/extra)
                val hasAnyImage = pendingMainBitmap != null || pendingMainUri != null ||
                    existingImageUrl.isNotBlank() || pendingExtraBitmaps.isNotEmpty() || pendingExtraUris.isNotEmpty()
                if (hasAnyImage) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        val hasMainPhoto = pendingMainBitmap != null || pendingMainUri != null || existingImageUrl.isNotBlank()
                        if (hasMainPhoto) {
                            Box {
                                when {
                                    pendingMainBitmap != null -> {
                                        Image(
                                            bitmap = pendingMainBitmap!!.asImageBitmap(),
                                            contentDescription = "Foto principal",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    pendingMainUri != null -> {
                                        AsyncImage(
                                            model = pendingMainUri,
                                            contentDescription = "Foto principal",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    existingImageUrl.isNotBlank() -> {
                                        HifaNetworkImage(
                                            url = existingImageUrl,
                                            contentDescription = "Foto principal",
                                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                                ) {
                                    Text(
                                        "1ª",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        pendingExtraBitmaps.forEachIndexed { idx, bmp ->
                            Box {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Foto adicional ${idx + 2}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                                ) {
                                    Text(
                                        "${idx + 2}ª",
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        pendingExtraUris.forEachIndexed { idx, uri ->
                            Box {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Foto adicional",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                                ) {
                                    Text(
                                        "${pendingExtraBitmaps.size + idx + 2}ª",
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Barcode + Lookup button
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Código de barras") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { runBarcodeLookup(barcode) },
                        enabled = barcode.isNotBlank() && !isAnalyzing && !isSaving
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar código")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Precio") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Cant. comprada (u.)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                MeasureInputGroup(
                    valueText = measureValueText,
                    onValueChange = { measureValueText = it },
                    unit = measureUnit,
                    onUnitChange = { measureUnit = it },
                    valueLabel = "Contenido neto",
                    valuePlaceholder = "Ej: 500, 1.5"
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ProductLabelParser.DEFAULT_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = storeLocation,
                    onValueChange = { storeLocation = it },
                    label = { Text("Lugar donde conseguir / Comercio") },
                    placeholder = { Text("Ej: Tadicor, Carrefour, Feria") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("Tadicor", "Carrefour", "ChangoMás", "Día", "Coto", "Feria", "Verdulería", "Farmacity").forEach { st ->
                        FilterChip(
                            selected = storeLocation.equals(st, ignoreCase = true),
                            onClick = {
                                storeLocation = if (storeLocation.equals(st, ignoreCase = true)) "" else st
                            },
                            label = { Text(st, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción") },
                    placeholder = { Text("Marca, sabor, detalles...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Es un pack", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPack, onCheckedChange = { isPack = it })
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = visibility == "private",
                        onClick = { visibility = "private" },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Privado") }
                    )
                    FilterChip(
                        selected = visibility == "public",
                        onClick = { visibility = "public" },
                        leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Público") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isBlank()) {
                        formError = "El nombre del producto es obligatorio."
                        return@Button
                    }
                    scope.launch {
                        isSaving = true
                        formError = null

                        // 1. Upload main image if new photo was captured/picked
                        var finalImageUrl = existingImageUrl
                        if (pendingMainBitmap != null) {
                            when (val up = repo.uploadBitmap(pendingMainBitmap!!, "producto_main.webp")) {
                                is ApiResult.Success -> finalImageUrl = up.data
                                is ApiResult.Error -> {
                                    formError = up.message
                                    isSaving = false
                                    return@launch
                                }
                            }
                        } else if (pendingMainUri != null) {
                            when (val up = repo.uploadImageUri(context, pendingMainUri!!)) {
                                is ApiResult.Success -> finalImageUrl = up.data
                                is ApiResult.Error -> {
                                    formError = up.message
                                    isSaving = false
                                    return@launch
                                }
                            }
                        }

                        // 2. Upload extra images if any
                        val extraUrls = existingExtraImages.toMutableList()
                        for ((idx, bmp) in pendingExtraBitmaps.withIndex()) {
                            val up = repo.uploadBitmap(bmp, "producto_extra_${idx + 1}.webp")
                            if (up is ApiResult.Success) {
                                extraUrls += up.data
                            }
                        }
                        for (uri in pendingExtraUris) {
                            val up = repo.uploadImageUri(context, uri)
                            if (up is ApiResult.Success) {
                                extraUrls += up.data
                            }
                        }

                        val resolvedMeasure = MeasureHelper.normalizeMeasure(measureValueText, measureUnit)
                        val payload = ProductUpsertRequest(
                            name = cleanName,
                            description = description.trim(),
                            price = priceText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            quantity = quantity.trim().ifBlank { "1" },
                            measure_value = resolvedMeasure.value,
                            measure_unit = resolvedMeasure.unit,
                            is_pack = isPack,
                            category = category.trim().ifBlank { "General" },
                            barcode = barcode.trim(),
                            store_location = storeLocation.trim(),
                            image_url = finalImageUrl,
                            extra_images = extraUrls.distinct(),
                            visibility = visibility,
                            ocr_raw_text = ocrRawText.trim()
                        )

                        val res = if (isEdit) {
                            repo.updateProduct(existingProduct.id, payload)
                        } else {
                            repo.createProduct(payload)
                        }

                        isSaving = false
                        when (res) {
                            is ApiResult.Success -> onSaved()
                            is ApiResult.Error -> formError = res.message
                        }
                    }
                },
                enabled = name.isNotBlank() && !isSaving && !isAnalyzing
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancelar") }
        }
    )

    if (showScanner) {
        ProductScannerDialog(
            debugMode = debugMode,
            onDismiss = { showScanner = false },
            onScanComplete = { result ->
                showScanner = false
                if (!result.barcode.isNullOrBlank()) {
                    barcode = result.barcode
                }
                val incomingMain = result.mainBitmap
                val incomingExtras = result.extraBitmaps
                if (pendingMainBitmap == null && pendingMainUri == null && existingImageUrl.isBlank()) {
                    if (incomingMain != null) {
                        pendingMainBitmap = incomingMain
                        if (incomingExtras.isNotEmpty()) {
                            pendingExtraBitmaps = pendingExtraBitmaps + incomingExtras
                        }
                    } else if (incomingExtras.isNotEmpty()) {
                        pendingMainBitmap = incomingExtras.first()
                        pendingExtraBitmaps = pendingExtraBitmaps + incomingExtras.drop(1)
                    }
                } else {
                    val allIncoming = listOfNotNull(incomingMain) + incomingExtras
                    pendingExtraBitmaps = pendingExtraBitmaps + allIncoming
                }
                runHybridOcrAndVlm(overwriteExisting = !isEdit)
            }
        )
    }
}
