package com.example.hifa.franco.calegari.core.scanner

import android.content.Context
import android.graphics.Bitmap
import android.os.Process
import android.os.SystemClock
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CommitReceiptItemRequest
import com.example.hifa.franco.calegari.data.model.CommitReceiptRequest
import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.data.model.OcrLineBoxDto
import com.example.hifa.franco.calegari.data.model.OcrPagePayloadDto
import com.example.hifa.franco.calegari.data.model.ProductDto
import com.example.hifa.franco.calegari.data.model.ReceiptScanSummaryDto
import com.example.hifa.franco.calegari.data.model.ReceiptScannedItemDto
import com.example.hifa.franco.calegari.data.model.ReceiptStoreDto
import com.example.hifa.franco.calegari.data.model.ScanReceiptRequest
import com.example.hifa.franco.calegari.data.model.ScanReceiptResponse
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class LocalReceiptAnalysisResult(
    val response: ScanReceiptResponse,
    val socProfile: SocHardwareProfile,
    val tuning: ReceiptProcessingTuning,
    val elapsedMs: Long,
    val ocrPages: List<OcrPagePayloadDto> = emptyList(),
    val nanoRefined: Boolean = false
)

object ReceiptScanHelper {

    const val MAX_RECEIPT_PHOTOS = 8

    private val vlmJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Analiza 1 o varias fotos consecutivas de un ticket (o texto manual) 100% en el dispositivo,
     * aplicando optimizaciones por fabricante de SoC (Qualcomm Snapdragon, MediaTek y Unisoc):
     * - Reutiliza una única instancia nativa de TextRecognizer para todas las páginas.
     * - Ajusta concurrencia, resolución máxima y reciclado de Bitmaps según el SoC y RAM.
     * - Aplica LUT adaptativo de contraste en enteros para tinta térmica descolorida.
     * - Reconstruye filas horizontales usando bounding boxes (evita separación columna izq/der).
     * - Opcionalmente refina abreviaturas con Gemini Nano on-device solo en SoCs compatibles.
     */
    suspend fun analyzeReceiptLocally(
        context: Context,
        bitmaps: List<Bitmap>,
        catalogProducts: List<ProductDto>,
        storeHint: String = "",
        manualRawText: String = "",
        onProgress: (String) -> Unit = {}
    ): LocalReceiptAnalysisResult {
        val startedAt = SystemClock.elapsedRealtime()
        val profile = ReceiptSocOptimizer.detectProfile(context)
        val tuning = ReceiptSocOptimizer.tuningFor(profile)
        val cleanHint = storeHint.trim()
        val cleanManual = manualRawText.trim()
        val cappedBitmaps = bitmaps.take(MAX_RECEIPT_PHOTOS)

        if (cappedBitmaps.isEmpty() && cleanManual.isBlank()) {
            return LocalReceiptAnalysisResult(
                response = ScanReceiptResponse(
                    ok = false,
                    provider = "local-${profile.vendor.name.lowercase()}",
                    model = tuning.strategySummary,
                    message = "Agregá al menos una foto del ticket o ingresá el texto."
                ),
                socProfile = profile,
                tuning = tuning,
                elapsedMs = SystemClock.elapsedRealtime() - startedAt
            )
        }

        if (cappedBitmaps.isEmpty()) {
            onProgress("Analizando texto del ticket en el dispositivo...")
            val page = LocalReceiptParser.parseReceiptTextLocal(
                rawText = cleanManual,
                storeHint = cleanHint,
                photoIndex = 0
            )
            val merged = LocalReceiptParser.mergePages(listOf(page))
            val (refined, nanoApplied) = maybeRefineWithOnDeviceNano(merged.items, tuning)
            val matched = LocalReceiptParser.matchWithCatalog(refined, catalogProducts)
            val engineName = "local-${profile.vendor.name.lowercase()}-text"
            val finalResp = merged.copy(
                provider = engineName,
                ocrEngine = engineName,
                aiRefined = nanoApplied,
                model = tuning.strategySummary,
                imagesReceived = 0,
                items = matched,
                summary = computeSummary(matched),
                rawText = cleanManual
            )
            return LocalReceiptAnalysisResult(
                response = finalResp,
                socProfile = profile,
                tuning = tuning,
                elapsedMs = SystemClock.elapsedRealtime() - startedAt,
                ocrPages = listOf(OcrPagePayloadDto(photoIndex = 0, rawText = cleanManual)),
                nanoRefined = nanoApplied
            )
        }

        onProgress(
            if (cappedBitmaps.size == 1) "Leyendo ticket en el dispositivo..."
            else "Leyendo ${cappedBitmaps.size} fotos en el dispositivo..."
        )

        val ocrDispatcher = ReceiptSocOptimizer.createOcrDispatcher(tuning)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        data class PageOcrCapture(
            val rawText: String,
            val parsed: ParsedReceiptPage,
            val payload: OcrPagePayloadDto
        )

        val pageResults: List<PageOcrCapture> = try {
            val semaphore = Semaphore(tuning.ocrConcurrency.coerceIn(1, 4))
            var completedCount = 0
            val progressLock = Any()

            coroutineScope {
                cappedBitmaps.mapIndexed { idx, srcBitmap ->
                    async(ocrDispatcher) {
                        semaphore.withPermit {
                            val prevPriority = runCatching {
                                Process.getThreadPriority(Process.myTid())
                            }.getOrNull()
                            runCatching { Process.setThreadPriority(tuning.workerThreadPriority) }

                            var processedBitmap: Bitmap? = null
                            try {
                                processedBitmap = ReceiptSocOptimizer.preprocessReceiptBitmap(
                                    source = srcBitmap,
                                    tuning = tuning
                                )
                                val result = recognizer.process(
                                    InputImage.fromBitmap(processedBitmap, 0)
                                ).await()

                                val boxes = result.textBlocks.flatMap { block ->
                                    block.lines.mapNotNull { line ->
                                        val txt = line.text.trim()
                                        val box = line.boundingBox
                                        val rawConf = line.confidence
                                        val conf = if (rawConf.isFinite() && rawConf >= 0f) rawConf else 1.0f
                                        if (txt.isNotBlank() && box != null) {
                                            OcrBoxLine(
                                                text = txt,
                                                left = box.left,
                                                top = box.top,
                                                right = box.right,
                                                bottom = box.bottom,
                                                confidence = conf
                                            )
                                        } else {
                                            null
                                        }
                                    }
                                }

                                val reconstructed = LocalReceiptParser.reconstructLinesFromOcr(boxes)
                                val pageText = if (reconstructed.isNotEmpty()) {
                                    reconstructed.joinToString("\n")
                                } else {
                                    result.text.trim()
                                }

                                val parsed = LocalReceiptParser.parseReceiptTextLocal(
                                    rawText = pageText,
                                    storeHint = cleanHint,
                                    photoIndex = idx
                                )
                                val payloadLines = boxes
                                    .filter { it.confidence >= 0.15f }
                                    .map { b ->
                                        OcrLineBoxDto(
                                            text = b.text,
                                            bbox = listOf(
                                                b.left.toDouble(),
                                                b.top.toDouble(),
                                                b.right.toDouble(),
                                                b.bottom.toDouble()
                                            ),
                                            confidence = round2(b.confidence.toDouble())
                                        )
                                    }
                                PageOcrCapture(
                                    rawText = pageText,
                                    parsed = parsed,
                                    payload = OcrPagePayloadDto(
                                        photoIndex = idx,
                                        lines = payloadLines,
                                        rawText = pageText
                                    )
                                )
                            } catch (_: Exception) {
                                PageOcrCapture(
                                    rawText = "",
                                    parsed = ParsedReceiptPage(photoIndex = idx),
                                    payload = OcrPagePayloadDto(photoIndex = idx)
                                )
                            } finally {
                                if (processedBitmap != null &&
                                    processedBitmap !== srcBitmap &&
                                    tuning.eagerRecycleAfterOcr &&
                                    !processedBitmap.isRecycled
                                ) {
                                    processedBitmap.recycle()
                                }
                                if (prevPriority != null) {
                                    runCatching { Process.setThreadPriority(prevPriority) }
                                }
                                synchronized(progressLock) {
                                    completedCount++
                                    if (cappedBitmaps.size > 1) {
                                        onProgress("Procesadas $completedCount de ${cappedBitmaps.size} fotos...")
                                    }
                                }
                            }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            runCatching { recognizer.close() }
        }

        val pages = pageResults.map { it.parsed }.toMutableList()
        val rawTexts = pageResults.map { it.rawText }.filter { it.isNotBlank() }.toMutableList()
        val payloads = pageResults.map { it.payload }.toMutableList()

        if (cleanManual.isNotBlank()) {
            val manualIdx = pages.size
            pages += LocalReceiptParser.parseReceiptTextLocal(
                rawText = cleanManual,
                storeHint = cleanHint,
                photoIndex = manualIdx
            )
            rawTexts += cleanManual
            payloads += OcrPagePayloadDto(photoIndex = manualIdx, rawText = cleanManual)
        }

        onProgress("Unificando ítems y comparando precios...")
        val merged = LocalReceiptParser.mergePages(pages)
        val (refinedItems, nanoApplied) = maybeRefineWithOnDeviceNano(merged.items, tuning)
        val matchedItems = LocalReceiptParser.matchWithCatalog(refinedItems, catalogProducts)
        val engineName = "local-${profile.vendor.name.lowercase()}-ocr"

        val finalResp = merged.copy(
            provider = engineName,
            ocrEngine = engineName,
            aiRefined = nanoApplied,
            model = tuning.strategySummary,
            imagesReceived = cappedBitmaps.size,
            items = matchedItems,
            summary = computeSummary(matchedItems),
            rawText = rawTexts.joinToString("\n---\n")
        )

        return LocalReceiptAnalysisResult(
            response = finalResp,
            socProfile = profile,
            tuning = tuning,
            elapsedMs = SystemClock.elapsedRealtime() - startedAt,
            ocrPages = payloads.filter { it.lines.isNotEmpty() || it.rawText.isNotBlank() },
            nanoRefined = nanoApplied
        )
    }

    /**
     * Refinamiento opcional solo de texto (nombres abreviados, marca y categoría) enviando únicamente
     * cajas OCR livianas (~2-4 KB, sin fotos) al endpoint híbrido /products/scan-receipt.
     * Invariante crítica: jamás modifica precios, cantidades, pesos ni descuentos locales.
     */
    suspend fun refineNamesWithServerTextAiIfPossible(
        repo: HifaRepository,
        localResult: LocalReceiptAnalysisResult,
        catalogProducts: List<ProductDto>,
        storeHint: String = ""
    ): LocalReceiptAnalysisResult {
        val currentItems = localResult.response.items
        if (currentItems.isEmpty() || localResult.nanoRefined || localResult.ocrPages.isEmpty()) {
            return localResult
        }

        val hasCrypticNames = currentItems.any { item ->
            val raw = item.rawName.ifBlank { item.name }
            '.' in raw || (raw == raw.uppercase() && raw.length >= 6)
        }
        if (!hasCrypticNames) return localResult

        val req = ScanReceiptRequest(
            ocrPages = localResult.ocrPages.take(MAX_RECEIPT_PHOTOS),
            ocrEngine = "mlkit-android-${localResult.socProfile.vendor.name.lowercase()}",
            storeHint = storeHint.trim(),
            useAiRefinement = true
        )

        val remote = withTimeoutOrNull(8000.milliseconds) {
            repo.scanReceipt(req)
        } ?: return localResult

        if (remote !is ApiResult.Success || !remote.data.aiRefined || remote.data.items.isEmpty()) {
            return localResult
        }

        val remoteItems = remote.data.items
        val updatedItems = currentItems.mapIndexed { idx, localItem ->
            val match = remoteItems.firstOrNull { r ->
                (localItem.sku.isNotBlank() && r.sku.equals(localItem.sku, ignoreCase = true)) ||
                    (localItem.rawName.isNotBlank() &&
                        ProductLabelParser.normalizeSearch(r.rawName) == ProductLabelParser.normalizeSearch(localItem.rawName))
            } ?: remoteItems.getOrNull(idx)?.takeIf {
                abs(it.unitPrice - localItem.unitPrice) <= 0.05
            }

            if (match != null) {
                localItem.copy(
                    name = match.name.trim().ifBlank { localItem.name },
                    brand = match.brand.trim().ifBlank { localItem.brand },
                    category = match.category.trim().ifBlank { localItem.category }
                )
            } else {
                localItem
            }
        }

        val rematched = LocalReceiptParser.matchWithCatalog(updatedItems, catalogProducts)
        return localResult.copy(
            response = localResult.response.copy(
                provider = "${localResult.response.ocrEngine.ifBlank { localResult.response.provider }}+ai-text",
                aiRefined = true,
                items = rematched,
                summary = computeSummary(rematched)
            )
        )
    }

    /**
     * En dispositivos Qualcomm Snapdragon / MediaTek Dimensity compatibles con Gemini Nano (AICore),
     * expande abreviaturas crípticas del ticket (ej. "BUD.PA.CH.CCH160") sin enviar datos fuera del teléfono.
     * En Unisoc o equipos sin AICore se omite inmediatamente sin latencia.
     */
    private suspend fun maybeRefineWithOnDeviceNano(
        items: List<ReceiptScannedItemDto>,
        tuning: ReceiptProcessingTuning
    ): Pair<List<ReceiptScannedItemDto>, Boolean> {
        if (!tuning.allowOnDeviceVlm || items.isEmpty()) return items to false

        // Solo vale la pena invocar Gemini Nano si hay ítems con abreviaturas crípticas
        val crypticIndices = items.mapIndexedNotNull { idx, item ->
            val raw = item.rawName.ifBlank { item.name }
            val hasAbbrev = '.' in raw || raw == raw.uppercase() && raw.length >= 6
            if (hasAbbrev) idx else null
        }.take(15)

        if (crypticIndices.isEmpty()) return items to false

        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            val model = runCatching { Generation.getClient() }.getOrNull() ?: return@withContext (items to false)
            try {
                val status = withTimeoutOrNull(800.milliseconds) { model.checkStatus() } ?: return@withContext (items to false)
                if (status != FeatureStatus.AVAILABLE) return@withContext (items to false)

                val categoriesCsv = ProductLabelParser.DEFAULT_CATEGORIES.joinToString(", ")
                val linesPayload = crypticIndices.joinToString("\n") { idx ->
                    val it = items[idx]
                    "$idx|${it.rawName.ifBlank { it.name }}|${it.brand}"
                }
                val prompt = buildString {
                    append("Expande brevemente nombres abreviados de tickets de supermercado argentino. ")
                    append("Devuelve SOLO un JSON array con objetos {\"i\":numero,\"name\":\"...\",\"category\":\"...\"} ")
                    append("donde category sea una de [$categoriesCsv]. No inventes productos.\n")
                    append(linesPayload)
                }

                val req = generateContentRequest(TextPart(prompt)) {
                    temperature = 0.1f
                    topK = 8
                    maxOutputTokens = 512
                }
                val response = withTimeoutOrNull(4500.milliseconds) { model.generateContent(req) }
                    ?: return@withContext (items to false)
                val text = response.candidates.firstOrNull()?.text.orEmpty()
                val match = Regex("""\[[\s\S]*]""").find(text)?.value ?: return@withContext (items to false)
                val arr = runCatching { vlmJson.parseToJsonElement(match) as? JsonArray }.getOrNull()
                    ?: return@withContext (items to false)

                var changed = false
                val mutable = items.toMutableList()
                for (elem in arr) {
                    val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
                    val idx = obj["i"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: continue
                    if (idx !in mutable.indices) continue
                    val newName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val newCat = obj["category"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val current = mutable[idx]
                    val updatedName = if (newName.length >= 3) ProductLabelParser.sanitizeTitle(newName) else current.name
                    val updatedCat = if (newCat.isNotBlank()) ProductLabelParser.mapToHifaCategory(newCat) else current.category
                    if (updatedName != current.name || updatedCat != current.category) changed = true
                    mutable[idx] = current.copy(
                        name = updatedName,
                        category = updatedCat
                    )
                }
                mutable to changed
            } catch (_: Throwable) {
                items to false
            } finally {
                runCatching { model.close() }
            }
        }
    }

    /**
     * Fusiona respuestas de múltiples lotes (se conserva para compatibilidad y tests).
     */
    fun mergeBatchResponses(responses: List<ScanReceiptResponse>): ScanReceiptResponse {
        if (responses.isEmpty()) return ScanReceiptResponse(ok = true)
        if (responses.size == 1) {
            val single = responses.first()
            return single.copy(
                items = single.items.mapIndexed { idx, it -> it.copy(index = idx) },
                summary = computeSummary(single.items)
            )
        }

        var store = ReceiptStoreDto()
        val warnings = mutableListOf<String>()
        val rawTexts = mutableListOf<String>()
        val mergedItems = mutableListOf<ReceiptScannedItemDto>()
        var totalImages = 0
        var provider = ""
        var model: String? = null
        var message: String? = null

        for ((respIdx, resp) in responses.withIndex()) {
            totalImages += resp.imagesReceived
            if (provider.isBlank() && resp.provider.isNotBlank()) provider = resp.provider
            if (model == null && !resp.model.isNullOrBlank()) model = resp.model
            if (message == null && !resp.message.isNullOrBlank()) message = resp.message

            store = ReceiptStoreDto(
                name = store.name.ifBlank { resp.store.name.trim() },
                address = store.address.ifBlank { resp.store.address.trim() },
                cuit = store.cuit.ifBlank { resp.store.cuit.trim() },
                date = store.date.ifBlank { resp.store.date.trim() },
                time = store.time.ifBlank { resp.store.time.trim() },
                subtotal = if (resp.store.subtotal > 0.0) resp.store.subtotal else store.subtotal,
                totalDiscounts = if (resp.store.totalDiscounts > 0.0) resp.store.totalDiscounts else store.totalDiscounts,
                total = if (resp.store.total > 0.0) resp.store.total else store.total
            )

            for (w in resp.warnings) {
                if (w.isNotBlank() && w !in warnings) warnings += w
            }
            if (resp.rawText.isNotBlank()) rawTexts += resp.rawText.trim()

            val batchItems = resp.items
            if (batchItems.isEmpty()) continue

            var startOffset = 0
            if (mergedItems.isNotEmpty()) {
                val prevTail = mergedItems.takeLast(3)
                val maxOverlap = min(prevTail.size, batchItems.size)
                for (k in maxOverlap downTo 1) {
                    val tailSlice = prevTail.takeLast(k)
                    val headSlice = batchItems.take(k)
                    val allMatch = tailSlice.indices.all { i ->
                        areReceiptItemsEquivalent(tailSlice[i], headSlice[i])
                    }
                    if (allMatch) {
                        startOffset = k
                        warnings += "Se omitieron $k línea(s) solapadas entre el lote $respIdx y el lote ${respIdx + 1}."
                        break
                    }
                }
            }

            for (item in batchItems.drop(startOffset)) {
                val existingIdx = mergedItems.indexOfFirst { areReceiptItemsEquivalent(it, item) }
                if (existingIdx >= 0) {
                    val existing = mergedItems[existingIdx]
                    val combinedUnits = existing.receiptUnits + item.receiptUnits
                    val combinedLineTotal = round2(existing.lineTotal + item.lineTotal)
                    mergedItems[existingIdx] = existing.copy(
                        receiptUnits = combinedUnits,
                        lineTotal = combinedLineTotal,
                        sku = existing.sku.ifBlank { item.sku },
                        brand = existing.brand.ifBlank { item.brand },
                        duplicateInReceipt = true
                    )
                } else {
                    mergedItems += item
                }
            }
        }

        val indexed = mergedItems.mapIndexed { idx, it -> it.copy(index = idx) }
        return ScanReceiptResponse(
            ok = true,
            ready = true,
            provider = provider,
            model = model,
            imagesReceived = totalImages,
            store = store,
            items = indexed,
            summary = computeSummary(indexed),
            rawText = rawTexts.joinToString("\n"),
            warnings = warnings,
            message = message
        )
    }

    fun areReceiptItemsEquivalent(a: ReceiptScannedItemDto, b: ReceiptScannedItemDto): Boolean {
        if (abs(a.unitPrice - b.unitPrice) > 0.02) return false
        val skuA = a.sku.trim()
        val skuB = b.sku.trim()
        if (skuA.isNotBlank() && skuB.isNotBlank() && skuA.equals(skuB, ignoreCase = true)) {
            return true
        }
        val rawA = ProductLabelParser.normalizeSearch(a.rawName.ifBlank { a.name })
        val rawB = ProductLabelParser.normalizeSearch(b.rawName.ifBlank { b.name })
        if (rawA.isNotBlank() && rawB.isNotBlank() && rawA == rawB) {
            return true
        }
        val nameA = ProductLabelParser.normalizeSearch(a.name)
        val nameB = ProductLabelParser.normalizeSearch(b.name)
        return nameA.isNotBlank() && nameB.isNotBlank() && nameA == nameB
    }

    fun computeSummary(items: List<ReceiptScannedItemDto>): ReceiptScanSummaryDto {
        return ReceiptScanSummaryDto(
            totalItems = items.size,
            newCount = items.count { it.matchStatus == "new" },
            priceDiffCount = items.count { it.matchStatus == "existing_price_diff" },
            samePriceCount = items.count { it.matchStatus == "existing_same" },
            estimatedTicketTotal = round2(items.sumOf { if (it.netLineTotal > 0.0) it.netLineTotal else it.lineTotal })
        )
    }

    fun buildCommitRequest(
        storeLocation: String,
        defaultVisibility: String,
        items: List<ReceiptScannedItemDto>
    ): CommitReceiptRequest {
        val cleanStore = storeLocation.trim()
        val cleanVisibility = if (defaultVisibility == "public") "public" else "private"
        return CommitReceiptRequest(
            storeLocation = cleanStore,
            defaultVisibility = cleanVisibility,
            items = items.map { item ->
                val action = when {
                    !item.included -> "skip"
                    item.commitAction in setOf("create", "update_price", "skip") -> item.commitAction
                    else -> "create"
                }
                val resolvedMeasure = if (item.measureValue != null) {
                    MeasureHelper.normalizeMeasure(item.measureValue, item.measureUnit)
                } else {
                    MeasureHelper.parseMeasureString(item.quantity)
                }
                CommitReceiptItemRequest(
                    included = item.included && action != "skip",
                    commitAction = action,
                    matchedProductId = item.matchedProduct?.id?.takeIf { it > 0 && action == "update_price" },
                    name = item.name.trim(),
                    brand = item.brand.trim(),
                    unitPrice = round2(item.unitPrice.coerceAtLeast(0.0)),
                    quantity = item.quantity.trim().ifBlank { "1" },
                    measureValue = resolvedMeasure.value,
                    measureUnit = resolvedMeasure.unit,
                    isPack = item.isPack,
                    category = item.category.trim().ifBlank { "General" },
                    sku = item.sku.trim(),
                    rawName = item.rawName.trim(),
                    storeLocation = cleanStore
                )
            }
        )
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
