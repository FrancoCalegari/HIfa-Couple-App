package com.example.hifa.franco.calegari.core.scanner

import android.graphics.Bitmap
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.data.model.ProductAiScanRequest
import com.example.hifa.franco.calegari.data.model.ProductDto
import com.example.hifa.franco.calegari.data.model.ProductScanImageDto
import com.example.hifa.franco.calegari.data.model.StructuredProductJson
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class HybridScanResult(
    val barcode: String = "",
    val ocrRawText: String = "",
    val structured: StructuredProductJson = StructuredProductJson(),
    val measureValue: Double? = null,
    val measureUnit: String = "",
    val description: String = "",
    val price: Double? = null,
    val isPack: Boolean = false,
    val storeLocation: String = "",
    val suggestedImageUrl: String = "",
    val matchedHifaProduct: ProductDto? = null,
    val sourceLabel: String = "",
    val stepsExecuted: List<String> = emptyList(),
    val rawStructuredJson: String = ""
)

object ProductHybridPipeline {

    fun createBarcodeScannerOptions(): BarcodeScannerOptions {
        return BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE
            )
            .build()
    }

    /**
     * Etapa 1A: Lectura determinista de código de barras (ML Kit Barcode Scanning) sobre un Bitmap.
     */
    suspend fun detectBarcodeFromBitmap(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
        val scanner = BarcodeScanning.getClient(createBarcodeScannerOptions())
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val barcodes = scanner.process(image).await()
            barcodes.firstNotNullOfOrNull { it.rawValue?.trim()?.takeIf { v -> v.isNotBlank() } }
        } catch (_: Exception) {
            null
        } finally {
            scanner.close()
        }
    }

    /**
     * Etapa 1B: Consulta rápida por código de barras:
     * 1) Base de datos propia de Hifa (/api/v1/products/lookup)
     * 2) Open Food Facts API (EAN/UPC)
     */
    suspend fun lookupByBarcode(
        repo: HifaRepository,
        barcode: String
    ): HybridScanResult {
        val cleanCode = barcode.trim()
        val steps = mutableListOf<String>()
        if (cleanCode.isBlank()) return HybridScanResult()

        // 1. Base de datos Hifa (propios + catálogo público)
        steps += "ML Kit / Código: $cleanCode"
        when (val hifaRes = repo.lookupProductByBarcode(cleanCode)) {
            is ApiResult.Success -> {
                val p = hifaRes.data.product
                if (hifaRes.data.found && p != null) {
                    steps += "Encontrado en catálogo Hifa"
                    val resolvedMeasure = if (p.measure_value != null) {
                        MeasureHelper.normalizeMeasure(p.measure_value, p.measure_unit)
                    } else {
                        MeasureHelper.parseMeasureString(p.quantity)
                    }
                    val structured = StructuredProductJson(
                        nombre = p.name,
                        marca = "",
                        contenido_neto = MeasureHelper.formatMeasureLabel(resolvedMeasure.value, resolvedMeasure.unit)
                            .ifBlank { p.quantity },
                        categoria = p.category.ifBlank { "General" },
                        descripcion = p.description
                    )
                    return HybridScanResult(
                        barcode = cleanCode,
                        ocrRawText = p.ocr_raw_text,
                        structured = structured,
                        measureValue = resolvedMeasure.value,
                        measureUnit = resolvedMeasure.unit,
                        description = p.description,
                        price = p.price.takeIf { it > 0.0 },
                        isPack = p.is_pack,
                        storeLocation = p.store_location,
                        suggestedImageUrl = p.image_url,
                        matchedHifaProduct = p,
                        sourceLabel = "Catálogo Hifa (Código de barras)",
                        stepsExecuted = steps,
                        rawStructuredJson = ProductLabelParser.formatStructuredJson(structured)
                    )
                }
            }
            is ApiResult.Error -> {
                steps += "Hifa lookup sin resultado (${hifaRes.message})"
            }
        }

        // 2. Open Food Facts (API pública EAN/UPC)
        val offMatch = OpenFoodFactsClient.lookup(cleanCode)
        if (offMatch != null) {
            steps += "Encontrado en Open Food Facts"
            val desc = ProductLabelParser.buildProductDescription(offMatch.structured, offMatch.genericDescription)
            val isPack = offMatch.structured.contenido_neto.contains("x", ignoreCase = true) ||
                offMatch.structured.nombre.contains("pack", ignoreCase = true)
            val parsedMeasure = MeasureHelper.parseMeasureString(offMatch.structured.contenido_neto)
            return HybridScanResult(
                barcode = cleanCode,
                structured = offMatch.structured,
                measureValue = parsedMeasure.value,
                measureUnit = parsedMeasure.unit,
                description = desc,
                isPack = isPack,
                suggestedImageUrl = offMatch.imageUrl,
                sourceLabel = "Open Food Facts (EAN/UPC)",
                stepsExecuted = steps,
                rawStructuredJson = ProductLabelParser.formatStructuredJson(offMatch.structured)
            )
        }

        steps += "Sin coincidencia en Hifa ni Open Food Facts"
        return HybridScanResult(
            barcode = cleanCode,
            sourceLabel = "Código detectado (sin ficha previa)",
            stepsExecuted = steps
        )
    }

    /**
     * Etapa 2: Extracción offline de texto + altura de fuente con ML Kit Text Recognition v2.
     * La primera imagen de la lista corresponde al frente del producto.
     */
    suspend fun extractOcrDetailsOffline(
        bitmaps: List<Bitmap>
    ): Pair<String, List<OcrLineCandidate>> = withContext(Dispatchers.Default) {
        if (bitmaps.isEmpty()) return@withContext "" to emptyList()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val chunks = mutableListOf<String>()
            val lineCandidates = mutableListOf<OcrLineCandidate>()
            for ((idx, bmp) in bitmaps.take(5).withIndex()) {
                val res = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                val text = res.text.trim()
                if (text.isNotBlank()) chunks += text
                val isFront = idx == 0
                for (block in res.textBlocks) {
                    for (line in block.lines) {
                        val lineText = line.text.replace(Regex("\\s+"), " ").trim()
                        if (lineText.length >= 2) {
                            val box = line.boundingBox
                            lineCandidates += OcrLineCandidate(
                                text = lineText,
                                heightPx = box?.height() ?: 0,
                                isFrontImage = isFront,
                                topPx = box?.top ?: 0
                            )
                        }
                    }
                }
            }
            chunks.joinToString("\n---\n") to lineCandidates
        } catch (_: Exception) {
            "" to emptyList()
        } finally {
            recognizer.close()
        }
    }

    suspend fun extractOcrTextOffline(bitmaps: List<Bitmap>): String =
        extractOcrDetailsOffline(bitmaps).first

    /**
     * Etapa 3A: Estructuración con VLM/LLM on-device (Gemini Nano vía ML Kit GenAI Prompt API).
     * Pasa la imagen frontal recortada + texto OCR frontal para devolver JSON limpio:
     * { "nombre", "marca", "contenido_neto", "categoria", "descripcion" }.
     */
    private suspend fun structureWithOnDeviceGeminiNano(
        primaryBitmap: Bitmap?,
        frontOcrText: String,
        barcode: String
    ): Pair<StructuredProductJson?, String?> = withContext(Dispatchers.IO) {
        val model = runCatching { Generation.getClient() }.getOrNull()
            ?: return@withContext null to null
        var cropped: Bitmap? = null
        try {
            val status = model.checkStatus()
            if (status != FeatureStatus.AVAILABLE) {
                val note = when (status) {
                    FeatureStatus.DOWNLOADABLE -> "Gemini Nano disponible para descarga"
                    FeatureStatus.DOWNLOADING -> "Gemini Nano descargando"
                    else -> null
                }
                return@withContext null to note
            }

            val categoriesList = ProductLabelParser.DEFAULT_CATEGORIES.joinToString(", ")
            val prompt = buildString {
                append("Analiza este producto y devuelve SOLO un JSON válido sin texto adicional con exactamente las claves: ")
                append("""{"nombre":"","marca":"","contenido_neto":"","categoria":"","descripcion":""}.""")
                append(" Reglas: ")
                append("\"nombre\" debe ser únicamente el nombre corto del producto (2 a 6 palabras, sin tabla nutricional ni frases promocionales); ")
                append("\"marca\" solo la marca comercial (o \"\"); ")
                append("\"contenido_neto\" peso/volumen/unidades (o \"\"); ")
                append("\"categoria\" exactamente una de: $categoriesList; ")
                append("\"descripcion\" un breve detalle útil como sabor o tipo sin repetir el nombre.")
                if (barcode.isNotBlank()) append(" Código de barras: $barcode.")
                if (frontOcrText.isNotBlank()) {
                    append(" Texto leído de la etiqueta: ")
                    append(frontOcrText.take(1200))
                }
            }

            val request = if (primaryBitmap != null) {
                cropped = MediaResolver.prepareCroppedBitmapForVlm(primaryBitmap, maxDimension = 512)
                generateContentRequest(ImagePart(cropped), TextPart(prompt)) {
                    temperature = 0.1f
                    topK = 8
                    maxOutputTokens = 256
                }
            } else {
                generateContentRequest(TextPart(prompt)) {
                    temperature = 0.1f
                    topK = 8
                    maxOutputTokens = 256
                }
            }

            val response = model.generateContent(request)
            val raw = response.candidates.firstOrNull()?.text.orEmpty()
            val parsed = ProductLabelParser.parseStructuredJson(raw)
            parsed to "Gemini Nano (VLM on-device)"
        } catch (_: Throwable) {
            null to null
        } finally {
            if (cropped != null && cropped !== primaryBitmap) {
                cropped.recycle()
            }
            runCatching { model.close() }
        }
    }

    /**
     * Pipeline Híbrido completo (ML Kit Barcode -> Lookup DB/OpenFoodFacts -> ML Kit OCR v2 -> VLM ligero).
     * Convención de `bitmaps`: índice 0 = foto principal/frontal, índices 1..N = foto código de barras / trasera / extras.
     */
    suspend fun runFullHybridPipeline(
        repo: HifaRepository,
        bitmaps: List<Bitmap>,
        existingBarcode: String = "",
        currentDescription: String = ""
    ): HybridScanResult {
        val steps = mutableListOf<String>()

        // 1. Código de barras: usar el ya leído o escanear en las fotos (empezando por extras/trasera si existe)
        var barcode = existingBarcode.trim()
        if (barcode.isBlank() && bitmaps.isNotEmpty()) {
            val scanOrder = if (bitmaps.size > 1) bitmaps.drop(1) + bitmaps.first() else bitmaps
            for (bmp in scanOrder) {
                val detected = detectBarcodeFromBitmap(bmp)
                if (!detected.isNullOrBlank()) {
                    barcode = detected
                    steps += "ML Kit Barcode: $barcode"
                    break
                }
            }
        }

        // 1B. Lookup rápido (Hifa DB -> Open Food Facts) si hay código
        var baseLookup: HybridScanResult? = null
        if (barcode.isNotBlank()) {
            val lookupRes = lookupByBarcode(repo, barcode)
            steps += lookupRes.stepsExecuted.filterNot { it in steps }
            if (lookupRes.structured.nombre.isNotBlank()) {
                baseLookup = lookupRes
            }
        }

        // 2. Extracción de texto + altura de fuente offline con ML Kit Text Recognition v2
        val (ocrRawText, ocrCandidates) = extractOcrDetailsOffline(bitmaps)
        if (ocrRawText.isNotBlank()) {
            steps += "ML Kit OCR v2 (${ocrRawText.length} car.)"
        }

        val heuristic = ProductLabelParser.parseFromOcrCandidates(
            candidates = ocrCandidates,
            rawTextOverride = ocrRawText
        )

        // Si ya vino completo de Hifa DB o Open Food Facts y no hay fotos nuevas, retornar rápido
        if (baseLookup != null && bitmaps.isEmpty()) {
            return baseLookup.copy(
                ocrRawText = ocrRawText.ifBlank { baseLookup.ocrRawText },
                stepsExecuted = steps
            )
        }

        // 3. Estructuración con VLM/LLM ligero (prioridad: Gemini Nano on-device -> Backend /products/ai-scan -> Parser offline)
        var structured: StructuredProductJson? = null
        var vlmSource: String? = null
        var backendDesc = ""
        var backendIsPack: Boolean? = null

        val frontOcrForPrompt = ocrCandidates
            .filter { it.isFrontImage }
            .joinToString("\n") { it.text }
            .ifBlank { ocrRawText }

        if (bitmaps.isNotEmpty() || ocrRawText.isNotBlank()) {
            val (nanoResult, nanoNote) = structureWithOnDeviceGeminiNano(
                primaryBitmap = bitmaps.firstOrNull(),
                frontOcrText = frontOcrForPrompt,
                barcode = barcode
            )
            if (nanoResult != null && nanoResult.nombre.isNotBlank()) {
                structured = nanoResult
                vlmSource = nanoNote ?: "Gemini Nano (VLM on-device)"
                steps += "VLM On-device: Gemini Nano"
            } else {
                if (!nanoNote.isNullOrBlank()) steps += nanoNote

                // Fallback 3B: Backend /api/v1/products/ai-scan (Gemini Vision / OCR server)
                val scanImages = withContext(Dispatchers.Default) {
                    bitmaps.take(4).mapIndexed { idx, bmp ->
                        val cropped = MediaResolver.prepareCroppedBitmapForVlm(bmp, maxDimension = 900)
                        val dataUrl = MediaResolver.bitmapToWebpDataUrl(
                            bitmap = cropped,
                            maxDimension = 900,
                            quality = 76,
                            targetMaxBytes = MediaResolver.AI_SCAN_TARGET_IMAGE_BYTES
                        )
                        if (cropped !== bmp) cropped.recycle()
                        ProductScanImageDto(
                            filename = "producto_${idx + 1}.webp",
                            mimeType = "image/webp",
                            dataUrl = dataUrl
                        )
                    }
                }
                val hintText = buildString {
                    if (frontOcrForPrompt.isNotBlank()) {
                        append("OCR frente: ")
                        append(frontOcrForPrompt.take(1200))
                    }
                }
                when (
                    val aiRes = repo.aiScanProduct(
                        ProductAiScanRequest(
                            images = scanImages,
                            barcode = barcode,
                            currentDescription = currentDescription,
                            hint = hintText
                        )
                    )
                ) {
                    is ApiResult.Success -> {
                        val ext = aiRes.data.extracted
                        if (aiRes.data.provider == "gemini-vision-ocr" && ext != null && ext.name.isNotBlank()) {
                            structured = StructuredProductJson(
                                nombre = ProductLabelParser.sanitizeTitle(ext.name),
                                marca = heuristic.structured.marca,
                                contenido_neto = ext.quantity.takeIf { it != "1" } ?: heuristic.structured.contenido_neto,
                                categoria = ProductLabelParser.mapToHifaCategory(ext.category),
                                descripcion = ext.description
                            )
                            backendDesc = ext.description
                            backendIsPack = ext.is_pack
                            vlmSource = "ML Kit OCR + Backend IA (${aiRes.data.model ?: "Gemini"})"
                            steps += "VLM Backend: ${aiRes.data.provider}"
                        } else if (aiRes.data.provider.isNotBlank()) {
                            steps += "Backend OCR: ${aiRes.data.provider}"
                        }
                    }
                    is ApiResult.Error -> {
                        steps += "IA servidor no disponible (modo offline)"
                    }
                }
            }
        }

        // Fusionar resultados: prioridad Lookup fiable > VLM > Parser heurístico OCR offline
        val resolvedName = ProductLabelParser.sanitizeTitle(
            baseLookup?.structured?.nombre?.ifBlank { null }
                ?: structured?.nombre?.ifBlank { null }
                ?: heuristic.structured.nombre
        )
        val resolvedBrand = baseLookup?.structured?.marca?.ifBlank { null }
            ?: structured?.marca?.ifBlank { null }
            ?: heuristic.structured.marca
        val resolvedContent = baseLookup?.structured?.contenido_neto?.ifBlank { null }
            ?: structured?.contenido_neto?.ifBlank { null }
            ?: heuristic.structured.contenido_neto
        val resolvedCategory = listOfNotNull(
            baseLookup?.structured?.categoria?.takeIf { it.isNotBlank() && it != "General" },
            structured?.categoria?.takeIf { it.isNotBlank() && it != "General" },
            heuristic.structured.categoria.takeIf { it.isNotBlank() && it != "General" }
        ).firstOrNull() ?: "General"

        val extraNotes = structured?.descripcion?.ifBlank { null }
            ?: heuristic.extraDescriptionNotes

        val mergedStructured = StructuredProductJson(
            nombre = resolvedName,
            marca = resolvedBrand,
            contenido_neto = resolvedContent,
            categoria = resolvedCategory,
            descripcion = extraNotes
        )

        val finalDesc = when {
            baseLookup?.description?.isNotBlank() == true -> baseLookup.description
            backendDesc.isNotBlank() && !backendDesc.equals(resolvedName, ignoreCase = true) -> backendDesc
            else -> ProductLabelParser.buildProductDescription(mergedStructured, extraNotes)
        }

        val finalSource = when {
            baseLookup != null && vlmSource != null -> "${baseLookup.sourceLabel} + $vlmSource"
            baseLookup != null -> baseLookup.sourceLabel
            vlmSource != null -> vlmSource
            ocrRawText.isNotBlank() -> "ML Kit OCR v2 (Estructuración offline)"
            barcode.isNotBlank() -> "ML Kit Barcode"
            else -> "Sin datos detectados"
        }

        val resolvedMeasure = if (baseLookup?.measureValue != null) {
            MeasureHelper.normalizeMeasure(baseLookup.measureValue, baseLookup.measureUnit)
        } else {
            MeasureHelper.parseMeasureString(resolvedContent)
        }

        return HybridScanResult(
            barcode = barcode,
            ocrRawText = ocrRawText.ifBlank { baseLookup?.ocrRawText.orEmpty() },
            structured = mergedStructured,
            measureValue = resolvedMeasure.value,
            measureUnit = resolvedMeasure.unit,
            description = finalDesc,
            price = baseLookup?.price ?: heuristic.detectedPrice,
            isPack = baseLookup?.isPack == true || backendIsPack == true || heuristic.isPack,
            storeLocation = baseLookup?.storeLocation.orEmpty(),
            suggestedImageUrl = baseLookup?.suggestedImageUrl.orEmpty(),
            matchedHifaProduct = baseLookup?.matchedHifaProduct,
            sourceLabel = finalSource,
            stepsExecuted = steps,
            rawStructuredJson = ProductLabelParser.formatStructuredJson(mergedStructured)
        )
    }
}
