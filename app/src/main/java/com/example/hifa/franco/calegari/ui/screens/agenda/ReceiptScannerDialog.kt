package com.example.hifa.franco.calegari.ui.screens.agenda

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.core.scanner.LocalReceiptAnalysisResult
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.core.scanner.ReceiptScanHelper
import com.example.hifa.franco.calegari.core.scanner.ReceiptSocOptimizer
import com.example.hifa.franco.calegari.data.model.CommitReceiptResponse
import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.data.model.ProductDto
import com.example.hifa.franco.calegari.data.model.ProductUpsertRequest
import com.example.hifa.franco.calegari.data.model.ReceiptScannedItemDto
import com.example.hifa.franco.calegari.data.model.ScanReceiptResponse
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.MeasureInputGroup
import com.example.hifa.franco.calegari.ui.components.formatMoney
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

private data class ReceiptPhotoDraft(
    val id: Long,
    val bitmap: Bitmap
)

private enum class ReceiptDialogStep {
    CAPTURE,
    REVIEW
}

private val QUICK_RECEIPT_STORES = listOf(
    "Tadicor",
    "Carrefour",
    "ChangoMás",
    "Día",
    "Coto",
    "Feria",
    "Verdulería",
    "Farmacity"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScannerDialog(
    repo: HifaRepository,
    catalogProducts: List<ProductDto>,
    currency: String,
    debugMode: Boolean = false,
    onDismiss: () -> Unit,
    onCommitted: (CommitReceiptResponse) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val socProfile = remember(context) { ReceiptSocOptimizer.detectProfile(context) }
    val socTuning = remember(socProfile) { ReceiptSocOptimizer.tuningFor(socProfile) }

    var step by remember { mutableStateOf(ReceiptDialogStep.CAPTURE) }
    var nextPhotoId by remember { mutableLongStateOf(1L) }
    var photos by remember { mutableStateOf<List<ReceiptPhotoDraft>>(emptyList()) }
    var storeHint by remember { mutableStateOf("") }
    var manualRawText by remember { mutableStateOf("") }
    var showManualTextField by remember { mutableStateOf(false) }
    var enhanceAbbreviationsOnline by remember { mutableStateOf(false) }

    var showCameraCapture by remember { mutableStateOf(false) }
    var zoomBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var isImportingPhotos by remember { mutableStateOf(false) }
    var progressLabel by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    // Estado de revisión tras analizar el ticket localmente
    var localAnalysis by remember { mutableStateOf<LocalReceiptAnalysisResult?>(null) }
    var scanResponse by remember { mutableStateOf<ScanReceiptResponse?>(null) }
    var reviewItems by remember { mutableStateOf<List<ReceiptScannedItemDto>>(emptyList()) }
    var commitStoreLocation by remember { mutableStateOf("") }
    var commitVisibility by remember { mutableStateOf("private") } // private | public
    var reviewFilter by remember { mutableStateOf("all") } // all | new | diff
    var isCommitting by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            photos.forEach { draft ->
                if (!draft.bitmap.isRecycled) draft.bitmap.recycle()
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ReceiptScanHelper.MAX_RECEIPT_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val remaining = (ReceiptScanHelper.MAX_RECEIPT_PHOTOS - photos.size).coerceAtLeast(0)
            if (remaining == 0) {
                errorMsg = "Máximo ${ReceiptScanHelper.MAX_RECEIPT_PHOTOS} fotos por ticket."
                return@launch
            }
            isImportingPhotos = true
            errorMsg = null
            infoMsg = null
            val added = mutableListOf<ReceiptPhotoDraft>()
            var idCursor = nextPhotoId
            for (uri in uris.take(remaining)) {
                val bmp = MediaResolver.decodeBitmapFromUri(
                    context = context,
                    uri = uri,
                    maxDimension = MediaResolver.RECEIPT_MAX_DIMENSION
                )
                if (bmp != null) {
                    added += ReceiptPhotoDraft(id = idCursor++, bitmap = bmp)
                }
            }
            nextPhotoId = idCursor
            if (added.isNotEmpty()) {
                photos = photos + added
            }
            if (uris.size > remaining) {
                infoMsg = "Se agregaron $remaining foto(s) (límite ${ReceiptScanHelper.MAX_RECEIPT_PHOTOS})."
            }
            isImportingPhotos = false
        }
    }

    fun analyzeTicket() {
        if (isAnalyzing) return
        scope.launch {
            isAnalyzing = true
            errorMsg = null
            infoMsg = null
            progressLabel = "Analizando en el dispositivo..."

            var result = ReceiptScanHelper.analyzeReceiptLocally(
                context = context,
                bitmaps = photos.map { it.bitmap },
                catalogProducts = catalogProducts,
                storeHint = storeHint,
                manualRawText = manualRawText,
                onProgress = { label -> progressLabel = label }
            )
            if (enhanceAbbreviationsOnline &&
                !result.nanoRefined &&
                result.response.items.isNotEmpty()
            ) {
                progressLabel = "Aclarando nombres del ticket..."
                result = ReceiptScanHelper.refineNamesWithServerTextAiIfPossible(
                    repo = repo,
                    localResult = result,
                    catalogProducts = catalogProducts,
                    storeHint = storeHint
                )
            }
            val data = result.response
            localAnalysis = result
            scanResponse = data
            reviewItems = data.items
            commitStoreLocation = data.store.name.ifBlank { storeHint.trim() }
            reviewFilter = "all"

            if (data.items.isEmpty()) {
                errorMsg = if (debugMode && !data.message.isNullOrBlank()) {
                    data.message
                } else {
                    "No se pudieron detectar productos en el ticket. Probá con fotos más nítidas o pegando el texto."
                }
            } else {
                step = ReceiptDialogStep.REVIEW
            }
            isAnalyzing = false
            progressLabel = ""
        }
    }

    fun commitTicket() {
        if (isCommitting) return
        val req = ReceiptScanHelper.buildCommitRequest(
            storeLocation = commitStoreLocation,
            defaultVisibility = commitVisibility,
            items = reviewItems
        )
        val validSelected = req.items.count { it.included && it.commitAction != "skip" && it.name.isNotBlank() }
        if (validSelected == 0) {
            errorMsg = "Seleccioná al menos un producto válido para guardar."
            return
        }

        scope.launch {
            isCommitting = true
            errorMsg = null
            when (val res = repo.commitReceiptScan(req)) {
                is ApiResult.Success -> {
                    isCommitting = false
                    onCommitted(res.data)
                }
                is ApiResult.Error -> {
                    if (res.code == 404) {
                        // Respaldo si el servidor remoto todavía no desplegó /products/scan-receipt/commit
                        var created = 0
                        var updated = 0
                        val savedProducts = mutableListOf<ProductDto>()
                        var fallbackError: String? = null
                        for (item in req.items.filter { it.included && it.commitAction != "skip" && it.name.isNotBlank() }) {
                            val desc = listOfNotNull(
                                item.brand.takeIf { it.isNotBlank() }?.let { "Marca: $it" },
                                item.storeLocation.takeIf { it.isNotBlank() }?.let { "Ticket: $it" }
                            ).joinToString(" · ")
                            val targetId = item.matchedProductId ?: 0
                            val upsert = ProductUpsertRequest(
                                name = item.name,
                                description = desc,
                                price = item.unitPrice,
                                quantity = item.quantity,
                                measure_value = item.measureValue,
                                measure_unit = item.measureUnit,
                                is_pack = item.isPack,
                                category = item.category,
                                barcode = item.sku,
                                store_location = item.storeLocation,
                                visibility = req.defaultVisibility,
                                ocr_raw_text = item.rawName
                            )
                            val itemRes = if (item.commitAction == "update_price" && targetId > 0) {
                                repo.updateProduct(targetId, upsert)
                            } else {
                                repo.createProduct(upsert)
                            }
                            when (itemRes) {
                                is ApiResult.Success -> {
                                    if (item.commitAction == "update_price" && targetId > 0) updated++ else created++
                                    itemRes.data.product?.let { savedProducts += it }
                                }
                                is ApiResult.Error -> {
                                    fallbackError = itemRes.message
                                }
                            }
                        }
                        isCommitting = false
                        if (created + updated > 0) {
                            onCommitted(
                                CommitReceiptResponse(
                                    ok = true,
                                    createdCount = created,
                                    updatedCount = updated,
                                    skippedCount = req.items.size - (created + updated),
                                    products = savedProducts
                                )
                            )
                        } else {
                            errorMsg = fallbackError ?: res.message
                        }
                    } else {
                        errorMsg = res.message
                        isCommitting = false
                    }
                }
            }
        }
    }

    val filteredReviewItems = remember(reviewItems, reviewFilter) {
        when (reviewFilter) {
            "new" -> reviewItems.filter { it.matchStatus == "new" }
            "diff" -> reviewItems.filter { it.matchStatus == "existing_price_diff" }
            else -> reviewItems
        }
    }

    val selectedCount = remember(reviewItems) {
        reviewItems.count { it.included && it.commitAction != "skip" && it.name.isNotBlank() }
    }
    val createCount = remember(reviewItems) {
        reviewItems.count { it.included && it.commitAction == "create" && it.name.isNotBlank() }
    }
    val updateCount = remember(reviewItems) {
        reviewItems.count { it.included && it.commitAction == "update_price" && it.name.isNotBlank() }
    }

    Dialog(
        onDismissRequest = { if (!isAnalyzing && !isCommitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (step == ReceiptDialogStep.CAPTURE) "Escanear ticket" else "Revisar productos",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        if (step == ReceiptDialogStep.REVIEW) {
                            IconButton(
                                onClick = { if (!isCommitting) step = ReceiptDialogStep.CAPTURE }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a fotos")
                            }
                        } else {
                            IconButton(
                                onClick = { if (!isAnalyzing) onDismiss() }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                            }
                        }
                    },
                    actions = {
                        if (step == ReceiptDialogStep.REVIEW) {
                            IconButton(
                                onClick = { if (!isCommitting) onDismiss() }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (step == ReceiptDialogStep.CAPTURE) {
                            Button(
                                onClick = { analyzeTicket() },
                                enabled = !isAnalyzing && !isImportingPhotos &&
                                    (photos.isNotEmpty() || manualRawText.isNotBlank()),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                if (isAnalyzing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(progressLabel.ifBlank { "Analizando ticket..." })
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (photos.isEmpty()) "Analizar texto del ticket"
                                        else "Analizar ticket (${photos.size})"
                                    )
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "$selectedCount seleccionados · $createCount nuevos · $updateCount act.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatMoney(
                                        reviewItems.filter { it.included && it.commitAction != "skip" }
                                            .sumOf {
                                                if (it.netLineTotal > 0.0) it.netLineTotal else it.lineTotal
                                            },
                                        currency
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = { commitTicket() },
                                enabled = !isCommitting && selectedCount > 0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                if (isCommitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Guardando productos...")
                                } else {
                                    Icon(Icons.Rounded.Check, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Guardar en Productos ($selectedCount)")
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (!errorMsg.isNullOrBlank()) {
                    HifaErrorBanner(
                        message = errorMsg!!,
                        onDismiss = { errorMsg = null },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                if (!infoMsg.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                infoMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { infoMsg = null }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (step == ReceiptDialogStep.CAPTURE) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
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
                                        "Fotos del ticket",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    HifaBadge(text = "${photos.size} / ${ReceiptScanHelper.MAX_RECEIPT_PHOTOS}")
                                }

                                Text(
                                    "Si el ticket es largo, sacá varias fotos de arriba hacia abajo dejando un pequeño borde repetido.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = {
                                            errorMsg = null
                                            showCameraCapture = true
                                        },
                                        enabled = !isAnalyzing && !isImportingPhotos &&
                                            photos.size < ReceiptScanHelper.MAX_RECEIPT_PHOTOS,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Cámara")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            errorMsg = null
                                            galleryPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isAnalyzing && !isImportingPhotos &&
                                            photos.size < ReceiptScanHelper.MAX_RECEIPT_PHOTOS,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.PhotoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Galería")
                                    }
                                }

                                if (isImportingPhotos) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(
                                            "Preparando fotos...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (photos.isNotEmpty()) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        itemsIndexed(photos, key = { _, item -> item.id }) { idx, draft ->
                                            ReceiptPhotoQueueCard(
                                                draft = draft,
                                                index = idx,
                                                total = photos.size,
                                                onZoom = { zoomBitmap = draft.bitmap },
                                                onMoveLeft = {
                                                    if (idx > 0) {
                                                        val mutable = photos.toMutableList()
                                                        val moved = mutable.removeAt(idx)
                                                        mutable.add(idx - 1, moved)
                                                        photos = mutable
                                                    }
                                                },
                                                onMoveRight = {
                                                    if (idx < photos.lastIndex) {
                                                        val mutable = photos.toMutableList()
                                                        val moved = mutable.removeAt(idx)
                                                        mutable.add(idx + 1, moved)
                                                        photos = mutable
                                                    }
                                                },
                                                onRemove = {
                                                    val target = photos[idx]
                                                    photos = photos.filterNot { it.id == target.id }
                                                    if (!target.bitmap.isRecycled) target.bitmap.recycle()
                                                }
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        TextButton(
                                            onClick = {
                                                photos.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                                                photos = emptyList()
                                            },
                                            enabled = !isAnalyzing
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Limpiar fotos")
                                        }
                                    }
                                }
                            }
                        }

                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                OutlinedTextField(
                                    value = storeHint,
                                    onValueChange = { storeHint = it },
                                    label = { Text("Comercio / Lugar (opcional)") },
                                    placeholder = { Text("Ej: Tadicor Las Heras") },
                                    leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    QUICK_RECEIPT_STORES.forEach { preset ->
                                        FilterChip(
                                            selected = storeHint.equals(preset, ignoreCase = true),
                                            onClick = {
                                                storeHint = if (storeHint.equals(preset, ignoreCase = true)) "" else preset
                                            },
                                            label = { Text(preset) }
                                        )
                                    }
                                }
                            }
                        }

                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showManualTextField = !showManualTextField }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "O pegar texto del ticket",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Icon(
                                        if (showManualTextField) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null
                                    )
                                }

                                if (showManualTextField) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = manualRawText,
                                        onValueChange = { manualRawText = it },
                                        placeholder = {
                                            Text("Ej:\nTADICOR LAS HERAS\n2120978 BUD.PA.CH.CCH160 2598.00\nPAMELA 2x1299.00x UN")
                                        },
                                        minLines = 4,
                                        maxLines = 8,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { enhanceAbbreviationsOnline = !enhanceAbbreviationsOnline }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                                ) {
                                    Text(
                                        "Aclarar nombres abreviados",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "Opcional · expande siglas del ticket sin subir tus fotos",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = enhanceAbbreviationsOnline,
                                    onCheckedChange = { enhanceAbbreviationsOnline = it }
                                )
                            }
                        }
                    }
                } else {
                    // Paso 2: Revisar y editar productos detectados antes de guardar
                    val summary = remember(reviewItems) { ReceiptScanHelper.computeSummary(reviewItems) }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    OutlinedTextField(
                                        value = commitStoreLocation,
                                        onValueChange = { commitStoreLocation = it },
                                        label = { Text("Lugar donde conseguir (para todos)") },
                                        placeholder = { Text("Ej: Tadicor Las Heras") },
                                        leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    val detectedStore = scanResponse?.store
                                    if (detectedStore != null &&
                                        (detectedStore.date.isNotBlank() ||
                                            detectedStore.subtotal > 0.0 ||
                                            detectedStore.totalDiscounts > 0.0 ||
                                            detectedStore.total > 0.0)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        ) {
                                            if (detectedStore.date.isNotBlank()) {
                                                HifaBadge(
                                                    text = buildString {
                                                        append("Fecha: ")
                                                        append(detectedStore.date)
                                                        if (detectedStore.time.isNotBlank()) {
                                                            append(" ")
                                                            append(detectedStore.time)
                                                        }
                                                    }
                                                )
                                            }
                                            if (detectedStore.subtotal > 0.0) {
                                                HifaBadge(
                                                    text = "Subtotal: ${formatMoney(detectedStore.subtotal, currency)}"
                                                )
                                            }
                                            if (detectedStore.totalDiscounts > 0.0) {
                                                HifaBadge(
                                                    text = "Descuentos: -${formatMoney(detectedStore.totalDiscounts, currency)}",
                                                    containerColor = HifaSuccess.copy(alpha = 0.16f),
                                                    contentColor = HifaSuccess
                                                )
                                            }
                                            if (detectedStore.total > 0.0) {
                                                HifaBadge(
                                                    text = "Total ticket: ${formatMoney(detectedStore.total, currency)}"
                                                )
                                            }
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
                                            selected = commitVisibility == "private",
                                            onClick = { commitVisibility = "private" },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = { Text("Privados") }
                                        )
                                        FilterChip(
                                            selected = commitVisibility == "public",
                                            onClick = { commitVisibility = "public" },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = { Text("Públicos") }
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        HifaBadge(
                                            text = "${summary.newCount} nuevos",
                                            containerColor = HifaSuccess.copy(alpha = 0.16f),
                                            contentColor = HifaSuccess
                                        )
                                        if (summary.priceDiffCount > 0) {
                                            HifaBadge(
                                                text = "${summary.priceDiffCount} precio distinto",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                        if (summary.samePriceCount > 0) {
                                            HifaBadge(text = "${summary.samePriceCount} igual precio")
                                        }
                                    }

                                    if (debugMode) {
                                        val resp = scanResponse
                                        val analysis = localAnalysis
                                        Text(
                                            buildString {
                                                append("SoC: ${socProfile.vendor.displayName} (${socProfile.socLabel})")
                                                append(" · ${socProfile.cpuCores} núcleos · ${socProfile.totalRamMb} MB")
                                                append("\nPerfil: ${socTuning.strategySummary}")
                                                if (analysis != null) {
                                                    append(" · ${analysis.elapsedMs} ms")
                                                }
                                                if (resp != null && resp.provider.isNotBlank()) {
                                                    append(" · ${resp.provider}")
                                                }
                                                if (resp != null && resp.warnings.isNotEmpty()) {
                                                    append("\nAvisos: ${resp.warnings.joinToString(" | ")}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                                    FilterChip(
                                        selected = reviewFilter == "all",
                                        onClick = { reviewFilter = "all" },
                                        label = { Text("Todos (${reviewItems.size})") }
                                    )
                                    FilterChip(
                                        selected = reviewFilter == "new",
                                        onClick = { reviewFilter = "new" },
                                        label = { Text("Nuevos (${summary.newCount})") }
                                    )
                                    FilterChip(
                                        selected = reviewFilter == "diff",
                                        onClick = { reviewFilter = "diff" },
                                        label = { Text("Precio distinto (${summary.priceDiffCount})") }
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val visibleIndices = filteredReviewItems.map { it.index }.toSet()
                                    TextButton(
                                        onClick = {
                                            reviewItems = reviewItems.map { item ->
                                                if (item.index in visibleIndices) {
                                                    val nextAction = if (item.commitAction == "skip") {
                                                        if (item.matchedProduct?.can_edit == true) "update_price" else "create"
                                                    } else item.commitAction
                                                    item.copy(included = true, commitAction = nextAction)
                                                } else item
                                            }
                                        }
                                    ) {
                                        Text("Marcar visibles")
                                    }
                                    TextButton(
                                        onClick = {
                                            reviewItems = reviewItems.map { item ->
                                                item.copy(included = false)
                                            }
                                        }
                                    ) {
                                        Text("Desmarcar todos")
                                    }
                                }
                            }
                        }

                        if (filteredReviewItems.isEmpty()) {
                            item {
                                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "No hay ítems con el filtro seleccionado.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = filteredReviewItems,
                                key = { _, item -> item.index }
                            ) { _, item ->
                                ReceiptReviewItemCard(
                                    item = item,
                                    currency = currency,
                                    debugMode = debugMode,
                                    onUpdate = { updated ->
                                        reviewItems = reviewItems.map { current ->
                                            if (current.index == updated.index) updated else current
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCameraCapture) {
        ReceiptCameraCaptureDialog(
            existingCount = photos.size,
            onDismiss = { showCameraCapture = false },
            onPhotosCaptured = { capturedBitmaps ->
                showCameraCapture = false
                if (capturedBitmaps.isNotEmpty()) {
                    var idCursor = nextPhotoId
                    val drafts = capturedBitmaps.map { bmp ->
                        ReceiptPhotoDraft(id = idCursor++, bitmap = bmp)
                    }
                    nextPhotoId = idCursor
                    photos = (photos + drafts).take(ReceiptScanHelper.MAX_RECEIPT_PHOTOS)
                }
            }
        )
    }

    zoomBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { zoomBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { zoomBitmap = null }
            ) {
                if (!bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Vista ampliada del ticket",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }
                IconButton(
                    onClick = { zoomBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ReceiptPhotoQueueCard(
    draft: ReceiptPhotoDraft,
    index: Int,
    total: Int,
    onZoom: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(116.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clickable(onClick = onZoom)
            ) {
                if (!draft.bitmap.isRecycled) {
                    Image(
                        bitmap = draft.bitmap.asImageBitmap(),
                        contentDescription = "Parte ${index + 1} del ticket",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        "Parte ${index + 1}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Quitar foto",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            ) {
                IconButton(
                    onClick = onMoveLeft,
                    enabled = index > 0,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = "Mover antes",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveRight,
                    enabled = index < total - 1,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "Mover después",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptReviewItemCard(
    item: ReceiptScannedItemDto,
    currency: String,
    debugMode: Boolean,
    onUpdate: (ReceiptScannedItemDto) -> Unit
) {
    var priceText by remember(item.index, item.unitPrice) {
        mutableStateOf(
            if (item.unitPrice == 0.0) ""
            else if (abs(item.unitPrice - item.unitPrice.toLong()) < 0.005) item.unitPrice.toLong().toString()
            else item.unitPrice.toString()
        )
    }
    var measureValueText by remember(item.index) {
        mutableStateOf(MeasureHelper.formatMeasureNumber(item.measureValue))
    }
    LaunchedEffect(item.measureValue) {
        val currentParsed = MeasureHelper.normalizeMeasure(measureValueText, item.measureUnit).value
        if (currentParsed != item.measureValue) {
            measureValueText = MeasureHelper.formatMeasureNumber(item.measureValue)
        }
    }
    var showCategoryMenu by remember { mutableStateOf(false) }

    val borderColor = when {
        !item.included || item.commitAction == "skip" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        item.matchStatus == "existing_price_diff" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.cardColors(
            containerColor = if (item.included && item.commitAction != "skip") {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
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
                    checked = item.included && item.commitAction != "skip",
                    onCheckedChange = { checked ->
                        val nextAction = if (!checked) {
                            "skip"
                        } else if (item.commitAction == "skip") {
                            if (item.matchedProduct?.can_edit == true) "update_price" else "create"
                        } else {
                            item.commitAction
                        }
                        onUpdate(item.copy(included = checked, commitAction = nextAction))
                    }
                )

                val (badgeLabel, badgeBg, badgeFg) = when (item.matchStatus) {
                    "existing_price_diff" -> Triple(
                        "Precio distinto",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    "existing_same" -> Triple(
                        "Ya existe (mismo precio)",
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Triple(
                        "Nuevo",
                        HifaSuccess.copy(alpha = 0.16f),
                        HifaSuccess
                    )
                }
                HifaBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)

                Spacer(Modifier.weight(1f))

                Box {
                    AssistChip(
                        onClick = { showCategoryMenu = true },
                        label = {
                            Text(
                                item.category.ifBlank { "General" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.ArrowDropDown,
                                contentDescription = "Cambiar categoría",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    DropdownMenu(
                        expanded = showCategoryMenu,
                        onDismissRequest = { showCategoryMenu = false }
                    ) {
                        ProductLabelParser.DEFAULT_CATEGORIES.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    showCategoryMenu = false
                                    onUpdate(item.copy(category = cat))
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = item.name,
                onValueChange = { onUpdate(item.copy(name = it)) },
                label = { Text("Nombre del producto") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { raw ->
                        priceText = raw
                        val parsed = raw.replace(',', '.').toDoubleOrNull()
                        if (parsed != null && parsed >= 0.0) {
                            val newTotal = ((parsed * item.receiptUnits) * 100.0).roundToLong() / 100.0
                            val newNet = (((newTotal - item.discountAmount).coerceAtLeast(0.0)) * 100.0).roundToLong() / 100.0
                            onUpdate(
                                item.copy(
                                    unitPrice = parsed,
                                    lineTotal = newTotal,
                                    netLineTotal = newNet
                                )
                            )
                        }
                    },
                    label = { Text("Precio unitario") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.1f)
                )
                OutlinedTextField(
                    value = item.quantity,
                    onValueChange = { onUpdate(item.copy(quantity = it)) },
                    label = { Text("Cant. u.") },
                    placeholder = { Text("1") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
                FilterChip(
                    selected = item.isPack,
                    onClick = { onUpdate(item.copy(isPack = !item.isPack)) },
                    label = { Text("Pack") }
                )
            }

            MeasureInputGroup(
                valueText = measureValueText,
                onValueChange = { raw ->
                    measureValueText = raw
                    val normalized = MeasureHelper.normalizeMeasure(raw, item.measureUnit)
                    onUpdate(item.copy(measureValue = normalized.value))
                },
                unit = item.measureUnit,
                onUnitChange = { nextUnit ->
                    onUpdate(item.copy(measureUnit = MeasureHelper.normalizeMeasureUnit(nextUnit)))
                },
                valueLabel = "Contenido neto",
                valuePlaceholder = "Ej: 500, 1.5"
            )

            if (item.receiptUnits > 1.001 || item.unitMeasure == "kg") {
                val unitsText = if (abs(item.receiptUnits - item.receiptUnits.toLong()) < 0.005) {
                    item.receiptUnits.toLong().toString()
                } else {
                    item.receiptUnits.toString()
                }
                val unitSuffix = if (item.unitMeasure == "kg") " kg" else " u."
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "En el ticket: $unitsText$unitSuffix × ${formatMoney(item.unitPrice, currency)} = ${formatMoney(item.lineTotal, currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (item.discountAmount > 0.0) {
                Surface(
                    color = HifaSuccess.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Descuento ${item.discountLabel.ifBlank { "ticket" }}: -${formatMoney(item.discountAmount, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = HifaSuccess
                            )
                            Text(
                                "Neto unitario: ${formatMoney(item.discountedUnitPrice, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.discountedUnitPrice > 0.0 &&
                            abs(item.unitPrice - item.discountedUnitPrice) >= 0.01
                        ) {
                            TextButton(
                                onClick = {
                                    onUpdate(item.copy(unitPrice = item.discountedUnitPrice))
                                }
                            ) {
                                Text("Usar c/dto.")
                            }
                        }
                    }
                }
            }

            val matched = item.matchedProduct
            if (matched != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            "En catálogo: ${matched.name} (${formatMoney(matched.price, currency)})" +
                                if (matched.store_location.isNotBlank()) " · ${matched.store_location}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            if (matched.can_edit) {
                                FilterChip(
                                    selected = item.included && item.commitAction == "update_price",
                                    onClick = {
                                        onUpdate(item.copy(included = true, commitAction = "update_price"))
                                    },
                                    label = { Text("Actualizar precio") }
                                )
                            }
                            FilterChip(
                                selected = item.included && item.commitAction == "create",
                                onClick = {
                                    onUpdate(item.copy(included = true, commitAction = "create"))
                                },
                                label = { Text(if (matched.can_edit) "Crear nuevo" else "Crear propio") }
                            )
                            FilterChip(
                                selected = !item.included || item.commitAction == "skip",
                                onClick = {
                                    onUpdate(item.copy(included = false, commitAction = "skip"))
                                },
                                label = { Text("Omitir") }
                            )
                        }
                    }
                }
            }

            if (debugMode) {
                Text(
                    buildString {
                        append("Foto #${item.photoIndex + 1}")
                        if (item.sku.isNotBlank()) append(" · SKU: ${item.sku}")
                        if (item.rawName.isNotBlank() && item.rawName != item.name) {
                            append(" · Crudo: ${item.rawName}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Cámara CameraX dedicada a fotografiar varias partes consecutivas de un ticket largo
 * sin salir del visor (de arriba hacia abajo).
 */
@Composable
private fun ReceiptCameraCaptureDialog(
    existingCount: Int,
    onDismiss: () -> Unit,
    onPhotosCaptured: (List<Bitmap>) -> Unit
) {
    val maxPhotos = ReceiptScanHelper.MAX_RECEIPT_PHOTOS
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var captured by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var delivered by remember { mutableStateOf(false) }

    val totalCount = existingCount + captured.size
    val canCaptureMore = totalCount < maxPhotos

    DisposableEffect(Unit) {
        onDispose {
            if (!delivered) {
                captured.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (!hasCameraPermission) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        "Necesitamos permiso de cámara para fotografiar el ticket.",
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Permitir cámara")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cancelar", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            } else {
                val cameraController = remember(context) {
                    LifecycleCameraController(context).apply {
                        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                        imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    }
                }

                DisposableEffect(lifecycleOwner, cameraController) {
                    try {
                        cameraController.bindToLifecycle(lifecycleOwner)
                    } catch (e: Exception) {
                        cameraError = "No se pudo iniciar la cámara: ${e.message ?: "error"}"
                    }
                    onDispose {
                        runCatching { cameraController.unbind() }
                    }
                }

                LaunchedEffect(torchEnabled) {
                    runCatching { cameraController.enableTorch(torchEnabled) }
                }

                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            controller = cameraController
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Marco guía vertical para encuadrar el ticket
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.84f)
                        .fillMaxHeight(0.58f)
                        .border(
                            width = 2.dp,
                            color = Color.White.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(16.dp)
                        )
                )

                // Barra superior
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            if (canCaptureMore) "Foto ${totalCount + 1} de $maxPhotos · De arriba a abajo"
                            else "Límite de $maxPhotos fotos alcanzado",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = { torchEnabled = !torchEnabled },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Linterna",
                            tint = Color.White
                        )
                    }
                }

                // Controles inferiores
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    if (!cameraError.isNullOrBlank()) {
                        Text(
                            cameraError!!,
                            color = Color(0xFFFCA5A5),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (captured.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(captured) { idx, bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 70.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                ) {
                                    if (!bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Foto capturada ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(3.dp)
                                    ) {
                                        Text(
                                            "${existingCount + idx + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val removed = captured[idx]
                                            captured = captured.filterIndexed { i, _ -> i != idx }
                                            if (!removed.isRecycled) removed.recycle()
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.75f))
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Quitar",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                if (isCapturing || !canCaptureMore) return@Button
                                isCapturing = true
                                cameraError = null
                                val executor = ContextCompat.getMainExecutor(context)
                                cameraController.takePicture(
                                    executor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            try {
                                                val bmp = receiptImageProxyToBitmap(image)
                                                captured = captured + bmp
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } catch (e: Exception) {
                                                cameraError = "Error al procesar foto: ${e.message ?: "desconocido"}"
                                            } finally {
                                                image.close()
                                                isCapturing = false
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            cameraError = "No se pudo tomar la foto: ${exception.message ?: "error"}"
                                            isCapturing = false
                                        }
                                    }
                                )
                            },
                            enabled = !isCapturing && canCaptureMore,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Capturando...")
                            } else {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (captured.isEmpty()) "Sacar foto" else "Agregar otra parte")
                            }
                        }

                        if (captured.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    delivered = true
                                    onPhotosCaptured(captured)
                                },
                                enabled = !isCapturing,
                                shape = CircleShape,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Listo (${captured.size})")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun receiptImageProxyToBitmap(image: ImageProxy): Bitmap {
    val raw = image.toBitmap()
    val rotation = image.imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    return rotated
}
