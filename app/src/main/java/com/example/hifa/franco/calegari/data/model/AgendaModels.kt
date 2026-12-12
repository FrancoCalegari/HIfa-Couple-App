package com.example.hifa.franco.calegari.data.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class NormalizedMeasure(
    val value: Double? = null,
    val unit: String = ""
)

object MeasureHelper {
    val ALLOWED_UNITS = listOf("", "g", "kg", "ml", "L", "cc", "un")

    val UNIT_OPTIONS: List<Pair<String, String>> = listOf(
        "" to "—",
        "g" to "g (gramos)",
        "kg" to "kg (kilos)",
        "ml" to "ml",
        "L" to "L (litros)",
        "cc" to "cc",
        "un" to "un (unidades)"
    )

    private val MEASURE_STRING_RE = Regex(
        """(\d+(?:[.,]\d+)?)\s*(kg|kgs|kilos?|grs?|gramos?|g|ml|mililitros?|lts?|litros?|l|cc|unid(?:ad(?:es)?)?|un|u)\b""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeMeasureUnit(raw: String?): String {
        val s = raw.orEmpty().trim().lowercase(Locale.ROOT).trimEnd('.')
        return when (s) {
            "" -> ""
            "g", "gr", "grs", "gramo", "gramos" -> "g"
            "k", "kg", "kgs", "kilo", "kilos", "kilogramo", "kilogramos" -> "kg"
            "ml", "mililitro", "mililitros" -> "ml"
            "l", "lt", "lts", "litro", "litros" -> "L"
            "cc" -> "cc"
            "u", "un", "unid", "unidad", "unidades" -> "un"
            else -> ""
        }
    }

    fun normalizeMeasure(rawValue: Any?, rawUnit: String?): NormalizedMeasure {
        var measureValue: Double? = null
        when (rawValue) {
            is Number -> {
                val d = rawValue.toDouble()
                if (d.isFinite() && d > 0.0) {
                    measureValue = (d * 1000.0).roundToLong() / 1000.0
                }
            }
            is String -> {
                val cleaned = rawValue.trim().replace(',', '.')
                if (cleaned.isNotEmpty()) {
                    val d = cleaned.toDoubleOrNull()
                    if (d != null && d.isFinite() && d > 0.0) {
                        measureValue = (d * 1000.0).roundToLong() / 1000.0
                    }
                }
            }
        }
        val normalizedUnit = normalizeMeasureUnit(rawUnit)
        val finalUnit = if (measureValue != null) normalizedUnit else ""
        return NormalizedMeasure(measureValue, finalUnit)
    }

    fun parseMeasureString(str: String?): NormalizedMeasure {
        val s = str.orEmpty().trim()
        if (s.isEmpty()) return NormalizedMeasure()
        val match = MEASURE_STRING_RE.find(s) ?: return NormalizedMeasure()
        return normalizeMeasure(match.groupValues[1], match.groupValues[2])
    }

    fun formatMeasureNumber(value: Double?): String {
        if (value == null || !value.isFinite() || value <= 0.0) return ""
        val rounded = (value * 1000.0).roundToLong() / 1000.0
        val asLong = rounded.toLong()
        return if (abs(rounded - asLong) < 0.0005) {
            asLong.toString()
        } else {
            rounded.toString().trimEnd('0').trimEnd('.')
        }
    }

    fun formatMeasureLabel(value: Double?, unit: String?): String {
        val cleanUnit = normalizeMeasureUnit(unit).ifBlank { unit.orEmpty().trim() }
        if (value == null || !value.isFinite() || value <= 0.0 || cleanUnit.isBlank()) return ""
        return "${formatMeasureNumber(value)} $cleanUnit"
    }
}

@Serializable
data class TaskDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val board_name: String = "General",
    val title: String = "",
    val priority: String = "media",
    val assigned_to: String = "both",
    val due_datetime: String = "",
    val completed: Int = 0,
    val created_by: Int = 0
)

@Serializable
data class TasksResponse(
    val tasks: List<TaskDto> = emptyList()
)

@Serializable
data class TaskRequest(
    val title: String,
    val board_name: String = "General",
    val priority: String = "media",
    val assigned_to: String = "both",
    val due_datetime: String = ""
)

@Serializable
data class TaskPatchRequest(
    val completed: Boolean
)

@Serializable
data class ListItemDto(
    val id: Int = 0,
    val list_id: Int = 0,
    val couple_id: Int = 0,
    val name: String = "",
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val checked: Int = 0,
    val product_id: Int? = null,
    val category: String = "",
    val product_name: String = "",
    val product_image_url: String = "",
    val product_category: String = "",
    val product_barcode: String = "",
    val product_measure_value: Double? = null,
    val product_measure_unit: String = ""
) {
    fun effectiveMeasureValue(): Double? = measure_value ?: product_measure_value
    fun effectiveMeasureUnit(): String = measure_unit.ifBlank { product_measure_unit }.trim()
    fun effectiveMeasureLabel(): String =
        MeasureHelper.formatMeasureLabel(effectiveMeasureValue(), effectiveMeasureUnit())
}

@Serializable
data class ShoppingListDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val name: String = "",
    val items: List<ListItemDto> = emptyList(),
    val totalPrice: Double = 0.0,
    val checkedPrice: Double = 0.0
)

@Serializable
data class ListsResponse(
    val lists: List<ShoppingListDto> = emptyList()
)

@Serializable
data class CreateListRequest(
    val name: String
)

@Serializable
data class CreateListItemRequest(
    val name: String,
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val product_id: Int? = null,
    val category: String = ""
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class EditListItemRequest(
    val name: String,
    val price: Double,
    val quantity: String,
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val category: String = "",
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val product_id: Int? = null
)

@Serializable
data class ToggleListItemRequest(
    val checked: Boolean
)

@Serializable
data class ListTotalsDto(
    val totalPrice: Double = 0.0,
    val checkedPrice: Double = 0.0
)

@Serializable
data class ConvertListItemToProductResponse(
    val ok: Boolean = true,
    val product: ProductDto? = null,
    val item: ListItemDto? = null,
    val listTotals: ListTotalsDto? = null
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ExportListProductItemRequest(
    val included: Boolean = true,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val itemId: Int? = null,
    val name: String,
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val is_pack: Boolean = false,
    val category: String = "General",
    val barcode: String = "",
    val description: String = "",
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val visibility: String? = null,
    val storeLocation: String = ""
)

@Serializable
data class ExportListToProductsRequest(
    val storeLocation: String = "",
    val defaultVisibility: String = "private",
    val defaultCategory: String = "",
    val linkItems: Boolean = true,
    val items: List<ExportListProductItemRequest>
)

@Serializable
data class ExportListToProductsResponse(
    val ok: Boolean = true,
    val exportedCount: Int = 0,
    val linkedCount: Int = 0,
    val products: List<ProductDto> = emptyList(),
    val listItems: List<ListItemDto> = emptyList(),
    val listTotals: ListTotalsDto? = null
)

@Serializable
data class CalendarEventDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val title: String = "",
    val description: String = "",
    val start_datetime: String = "",
    val end_datetime: String = "",
    val remind_offset_value: Int = 30,
    val remind_offset_unit: String = "minutes",
    val created_by: Int = 0
)

@Serializable
data class CalendarResponse(
    val events: List<CalendarEventDto> = emptyList()
)

@Serializable
data class CreateCalendarEventRequest(
    val title: String,
    val start_datetime: String,
    val end_datetime: String = "",
    val remind_offset_value: Int = 30,
    val remind_offset_unit: String = "minutes",
    val description: String = ""
)

// ==================== Productos (Listas y Compras) ====================

@Serializable
data class ProductDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val created_by: Int = 0,
    val name: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val is_pack: Boolean = false,
    val category: String = "General",
    val barcode: String = "",
    val image_url: String = "",
    val extra_images: List<String> = emptyList(),
    val visibility: String = "private",
    val ocr_raw_text: String = "",
    val store_location: String = "",
    val can_edit: Boolean = false,
    val created_at: String = "",
    val updated_at: String = ""
) {
    fun measureLabel(): String = MeasureHelper.formatMeasureLabel(measure_value, measure_unit)
}

@Serializable
data class ProductsResponse(
    val products: List<ProductDto> = emptyList()
)

@Serializable
data class ProductLookupResponse(
    val found: Boolean = false,
    val product: ProductDto? = null
)

@Serializable
data class ProductUpsertRequest(
    val name: String,
    val description: String = "",
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val is_pack: Boolean = false,
    val category: String = "General",
    val barcode: String = "",
    val store_location: String = "",
    val image_url: String = "",
    val extra_images: List<String> = emptyList(),
    val visibility: String = "private",
    val ocr_raw_text: String = ""
)

@Serializable
data class ProductMutationResponse(
    val ok: Boolean = true,
    val id: Int? = null,
    val product: ProductDto? = null
)

@Serializable
data class ProductScanImageDto(
    val filename: String = "scan.jpg",
    val mimeType: String = "image/jpeg",
    val dataUrl: String
)

@Serializable
data class ProductAiScanRequest(
    val images: List<ProductScanImageDto> = emptyList(),
    val barcode: String = "",
    val currentDescription: String = "",
    val hint: String = ""
)

@Serializable
data class ProductAiExtractedDto(
    val name: String = "",
    val description: String = "",
    val category: String = "General",
    val quantity: String = "1",
    val is_pack: Boolean = false,
    val barcode: String = "",
    val ocr_text: String = ""
)

@Serializable
data class ProductAiScanResponse(
    val ok: Boolean = true,
    val ready: Boolean = true,
    val provider: String = "",
    val model: String? = null,
    val imagesReceived: Int = 0,
    val lookupMatch: ProductDto? = null,
    val extracted: ProductAiExtractedDto? = null,
    val message: String? = null
)

@Serializable
data class StructuredProductJson(
    val nombre: String = "",
    val marca: String = "",
    val contenido_neto: String = "",
    val categoria: String = "General",
    val descripcion: String = ""
)

// ==================== Economía Global de Productos ====================

@Serializable
data class GlobalEconomySummaryDto(
    val totalProducts: Int = 0,
    val publicCount: Int = 0,
    val privateCount: Int = 0,
    val avgPrice: Double = 0.0,
    val minPrice: Double = 0.0,
    val maxPrice: Double = 0.0,
    val storesCount: Int = 0,
    val categoriesCount: Int = 0
)

@Serializable
data class GlobalEconomyStoreSummaryDto(
    val store_location: String = "",
    val count: Int = 0,
    val avgPrice: Double = 0.0,
    val minPrice: Double = 0.0
)

@Serializable
data class GlobalEconomyOfferDto(
    val id: Int = 0,
    val store_location: String = "",
    val price: Double = 0.0,
    val quantity: String = "1"
)

@Serializable
data class GlobalEconomyComparisonDto(
    val key: String = "",
    val name: String = "",
    val barcode: String = "",
    val category: String = "General",
    val cheapestStore: String = "",
    val cheapestPrice: Double = 0.0,
    val highestStore: String = "",
    val highestPrice: Double = 0.0,
    val savingsAmount: Double = 0.0,
    val offersCount: Int = 0,
    val offers: List<GlobalEconomyOfferDto> = emptyList()
)

@Serializable
data class GlobalEconomyProductDto(
    val id: Int = 0,
    val couple_id: Int = 0,
    val name: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val quantity: String = "1",
    val measure_value: Double? = null,
    val measure_unit: String = "",
    val is_pack: Boolean = false,
    val category: String = "General",
    val barcode: String = "",
    val image_url: String = "",
    val visibility: String = "private",
    val store_location: String = "",
    val can_edit: Boolean = false,
    val cheapest_store: String = "",
    val cheapest_price: Double = 0.0
) {
    fun measureLabel(): String = MeasureHelper.formatMeasureLabel(measure_value, measure_unit)
}

@Serializable
data class GlobalEconomyResponse(
    val ok: Boolean = true,
    val summary: GlobalEconomySummaryDto = GlobalEconomySummaryDto(),
    val categories: List<String> = emptyList(),
    val stores: List<String> = emptyList(),
    val storesSummary: List<GlobalEconomyStoreSummaryDto> = emptyList(),
    val cheapestComparisons: List<GlobalEconomyComparisonDto> = emptyList(),
    val totalFiltered: Int = 0,
    val limit: Int = 60,
    val offset: Int = 0,
    val items: List<GlobalEconomyProductDto> = emptyList()
)

// ==================== Escaneo Multi-Foto de Tickets ====================

@Serializable
data class OcrLineBoxDto(
    val text: String,
    val bbox: List<Double>,
    val confidence: Double? = null
)

@Serializable
data class OcrPagePayloadDto(
    val photoIndex: Int = 0,
    val lines: List<OcrLineBoxDto> = emptyList(),
    val rawText: String = ""
)

@Serializable
data class ScanReceiptRequest(
    val images: List<ProductScanImageDto> = emptyList(),
    val ocrPages: List<OcrPagePayloadDto> = emptyList(),
    val ocrEngine: String = "",
    val storeHint: String = "",
    val rawText: String = "",
    val useAiRefinement: Boolean = false
)

@Serializable
data class ReceiptStoreDto(
    val name: String = "",
    val address: String = "",
    val cuit: String = "",
    val date: String = "",
    val time: String = "",
    val subtotal: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val total: Double = 0.0
)

@Serializable
data class ReceiptMatchedProductDto(
    val id: Int = 0,
    val name: String = "",
    val price: Double = 0.0,
    val category: String = "General",
    val store_location: String = "",
    val visibility: String = "private",
    val can_edit: Boolean = false
)

@Serializable
data class ReceiptScannedItemDto(
    val index: Int = 0,
    val sku: String = "",
    val rawName: String = "",
    val name: String = "",
    val brand: String = "",
    val quantity: String = "1",
    val measureValue: Double? = null,
    val measureUnit: String = "",
    val isPack: Boolean = false,
    val unitMeasure: String = "un", // "un" | "kg"
    val receiptUnits: Double = 1.0,
    val unitPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val discountLabel: String = "",
    val netLineTotal: Double = 0.0,
    val discountedUnitPrice: Double = 0.0,
    val category: String = "General",
    val photoIndex: Int = 0,
    val duplicateInReceipt: Boolean = false,
    val matchStatus: String = "new", // "new" | "existing_price_diff" | "existing_same"
    val matchedProduct: ReceiptMatchedProductDto? = null,
    val commitAction: String = "create", // "create" | "update_price" | "skip"
    val included: Boolean = true
)

@Serializable
data class ReceiptScanSummaryDto(
    val totalItems: Int = 0,
    val newCount: Int = 0,
    val priceDiffCount: Int = 0,
    val samePriceCount: Int = 0,
    val estimatedTicketTotal: Double = 0.0
)

@Serializable
data class ScanReceiptResponse(
    val ok: Boolean = true,
    val ready: Boolean = true,
    val provider: String = "",
    val ocrEngine: String = "",
    val aiRefined: Boolean = false,
    val model: String? = null,
    val imagesReceived: Int = 0,
    val store: ReceiptStoreDto = ReceiptStoreDto(),
    val items: List<ReceiptScannedItemDto> = emptyList(),
    val summary: ReceiptScanSummaryDto = ReceiptScanSummaryDto(),
    val rawText: String = "",
    val warnings: List<String> = emptyList(),
    val message: String? = null
)

@Serializable
data class CommitReceiptItemRequest(
    val included: Boolean = true,
    val commitAction: String = "create",
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val matchedProductId: Int? = null,
    val name: String,
    val brand: String = "",
    val unitPrice: Double = 0.0,
    val quantity: String = "1",
    val measureValue: Double? = null,
    val measureUnit: String = "",
    val isPack: Boolean = false,
    val category: String = "General",
    val sku: String = "",
    val rawName: String = "",
    val storeLocation: String = ""
)

@Serializable
data class CommitReceiptRequest(
    val storeLocation: String = "",
    val defaultVisibility: String = "private",
    val items: List<CommitReceiptItemRequest>
)

@Serializable
data class CommitReceiptResponse(
    val ok: Boolean = true,
    val createdCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val products: List<ProductDto> = emptyList()
)

