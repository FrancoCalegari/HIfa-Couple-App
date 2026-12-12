package com.example.hifa.franco.calegari.core.scanner

import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.data.model.ProductDto
import com.example.hifa.franco.calegari.data.model.ReceiptMatchedProductDto
import com.example.hifa.franco.calegari.data.model.ReceiptScannedItemDto
import com.example.hifa.franco.calegari.data.model.ReceiptStoreDto
import com.example.hifa.franco.calegari.data.model.ScanReceiptResponse
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class OcrBoxLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float = 1.0f
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Int get() = (top + bottom) / 2
}

data class ParsedReceiptPage(
    val photoIndex: Int = 0,
    val store: ReceiptStoreDto = ReceiptStoreDto(),
    val items: List<ReceiptScannedItemDto> = emptyList(),
    val leadingOrphanMultiplier: OrphanMultiplier? = null,
    val leadingOrphanCencosudDetail: OrphanCencosudDetail? = null,
    val leadingOrphanDiscount: OrphanDiscount? = null,
    val trailingPendingTitle: String? = null,
    val warnings: List<String> = emptyList()
)

data class OrphanMultiplier(
    val brand: String,
    val receiptUnits: Double,
    val unitPrice: Double
)

data class OrphanCencosudDetail(
    val sku: String,
    val receiptUnits: Double,
    val unitPrice: Double,
    val lineTotal: Double
)

data class OrphanDiscount(
    val label: String,
    val amount: Double
)

object LocalReceiptParser {

    private data class StorePattern(val regex: Regex)

    private val KNOWN_STORE_PATTERNS = listOf(
        StorePattern(Regex("""\bTADICOR(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,4}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bVEA(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,5}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bCARREFOUR(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,3}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bCHANGOMAS(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,3}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bCOTO(?:\s+C\.?I\.?C\.?S\.?A\.?)?""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bJUMBO(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,3}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bDISCO(?:\s+[A-ZÁÉÍÓÚÑ0-9]+){0,3}""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bDIA\s*%""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bWALMART\b""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bMAKRO\b""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bYAGUAR\b""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bVITAL\b""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bMAXICONSUMO\b""", RegexOption.IGNORE_CASE)),
        StorePattern(Regex("""\bATOMO\b""", RegexOption.IGNORE_CASE))
    )

    private val FISCAL_SKIP_RE = Regex(
        """^(?:FACTURA\b|TICKET\b|CUIT\b|ING\.?\s*BRUTOS|IIBB\b|COD\.?\s*VALID|INICIO\s*ACT(?:IVIDAD)?|DOM\.?\s*(?:FISC|COM|LEGAL)|SUCURSAL\b|POS\s*:|CAJERO\b|LEGAJO\b|FECHA\b|HORA\b|[-=*_]{3,}|DETALLE\b|CONSUMIDOR\s+FINAL\b|NRO\.?\s*(?:COMP|TIENDA|CAJA|TICKET)\b|COND\.?\s*VENTA\b|IVA\s+RESPONSABLE\b|CENCOSUD\s+(?:S\.?A\.?|MASTERCARD|VISA)|(?:OPEN\s+)?MALL\s*$|MENDOZA(?:\s+MENDOZA)?\s*$|SUB\s*TOTAL\b|DESCUENTOS\s*$|TOTAL\b|IVA\b|NETO\b|EFECTIVO\b|TARJETA\b|DEBITO\b|CREDITO\b|VISA\b|MASTERCARD\b|FIRSTDATA\b|MERCADO\s+PAGO\b|CAMBIO\b|VUELTO\b|CAE\b|VTO\.?\s*CAE|ORIGINAL\b|DUPLICADO\b|GRACIAS\b|DINOSAURIO\s+S\.?A\.?)""",
        RegexOption.IGNORE_CASE
    )

    private val FOOTER_START_RE = Regex(
        """^(?:SUB\s*TOTAL(?:\s+SIN\s+DESCUENTOS)?\b|DESCUENTOS\s*$|TOTAL\s+DESCUENTOS\b|TOTAL(?:\s+A\s+PAGAR)?\s*:?\s*\$?\s*\d|REGIMEN\s+DE\s+TRANSPARENCIA\b|IVA\s+CONTENIDO\b|OTROS\s+IMPUESTOS\b|IMP\.?\s*INTERNOS\b|CENCOSUD\s+(?:MASTERCARD|VISA)\b|FIRSTDATA\b|COMPROBANTE\s+DIGITAL\b|REFERENCIA\s+ELECTRONICA\b)""",
        RegexOption.IGNORE_CASE
    )

    private val CENCOSUD_DETAIL_RE = Regex(
        """^\s*(\d+(?:[.,]\d+)?)\s*[xX*]\s*(\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\d+(?:[.,]\d{1,2})?)\s*/\s*(\d{4,14})\s+(\$?\s*\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\$?\s*\d+)\s*$"""
    )

    private val DISCOUNT_LINE_RE = Regex(
        """^\s*([A-ZÁÉÍÓÚÑ0-9.%/-][A-ZÁÉÍÓÚÑ0-9.%\s/-]{1,39}?)\s+(-\s*\$?\s*\d+(?:[.,]\d{3})*(?:[.,]\d{2})|-\s*\d+)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val MULTIPLIER_LINE_RE = Regex(
        """^\s*(?:([A-ZÁÉÍÓÚÑ0-9.\-&\s]{2,32}?)\s+)?(\d+(?:[.,]\d+)?)\s*[xX*]\s*(\d+(?:[.,]\d{1,2})?)\s*[xX]?\s*(UN|U|UNI|UNID|KG|GR|G|LT|L)?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val ITEM_LINE_RE = Regex(
        """^\s*(?:(\d{4,13})\s+)?(.+?)\s+(\$?\s*\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\$?\s*\d+)\s*$"""
    )

    private val CATEGORY_RULES: List<Pair<String, List<String>>> = listOf(
        "Frutas y verduras" to listOf(
            "fruta", "verdura", "verduleria", "papa", "patata", "tomate", "manzana", "banana",
            "lechuga", "repollada", "radicheta", "acelga", "brocoli", "choclo", "batata",
            "cebolla", "zanahoria", "naranja", "limon", "mandarina", "palta", "zapallo",
            "morron", "ajo", "perejil", "rucula", "espinaca", "frutilla", "uva", "pera", "durazno", "feria"
        ),
        "Lácteos" to listOf("leche", "queso", "yogur", "yogurt", "manteca", "crema", "ricota", "dulce de leche"),
        "Panadería / Snacks" to listOf(
            "budin", "bud.", "bud ", "galleta", "galletita", "pan ", "pan.", "lactal", "factura",
            "alfajor", "snack", "tostada", "bizcocho", "papas fritas", "chizito", "panettone", "pan dulce"
        ),
        "Bebidas" to listOf(
            "coca", "cocacola", "pepsi", "sprite", "fanta", "gaseosa", "agua", "jugo", "cerveza",
            "vino", "soda", "pomelo", "fernet", "aperitivo", "gatorade", "energet"
        ),
        "Carnicería" to listOf(
            "carne", "molida", "novillo", "vacio", "bife", "cuadril", "nalga", "pechuga",
            "pollo", "asado", "milanesa", "jamon", "salame", "bondiola", "cerdo", "picada", "hamburguesa", "salchicha"
        ),
        "Limpieza" to listOf(
            "jabon", "lavandina", "detergente", "papel hig", "papel de coc", "servilleta",
            "limpia", "suavizante", "desodorante amb", "esponja", "trapo", "lustramuebles", "cloro"
        ),
        "Farmacia / Cuidado" to listOf(
            "shampoo", "acondicionador", "crema dental", "pasta dental", "cepillo", "desodorante", "toallita", "panal", "alcohol", "curita"
        ),
        "Almacén" to listOf(
            "fideo", "fid.", "tallarin", "tirab", "mostachol", "arroz", "aceite", "vinag", "edul",
            "sal ", "sal.", "harina", "azucar", "yerba", "cafe", "te ", "mate", "conserva", "salsa",
            "lata", "pure", "polenta", "lenteja", "garbanzo", "mayonesa", "ketchup", "mostaza", "atun", "sardina"
        )
    )

    private val ABBREVIATION_EXPANSIONS = mapOf(
        "bud" to "Budín",
        "fid" to "Fideos",
        "lactal" to "Pan Lactal",
        "edul" to "Edulcorante",
        "gallet" to "Galletitas",
        "galleta" to "Galletitas",
        "yog" to "Yogur",
        "lech" to "Leche",
        "aceit" to "Aceite",
        "azuc" to "Azúcar",
        "vinag" to "Vinagre",
        "pom" to "Pomelo",
        "cocacolapet" to "Coca Cola Pet",
        "cocacolapetx" to "Coca Cola Pet",
        "pa" to "Pan",
        "ch" to "Chispas",
        "cch" to "Chocolate",
        "paq" to "Paquete",
        "mo#" to "Mostachol",
        "mo" to "Mostachol",
        "lucc" to "Lucchetti",
        "venez" to "Veneziana",
        "bon" to "Bonanza"
    )

    private data class CompiledCategoryRule(
        val category: String,
        val matchers: List<Regex>
    )

    private val COMPILED_CATEGORY_RULES: List<CompiledCategoryRule> = CATEGORY_RULES.map { (cat, keywords) ->
        CompiledCategoryRule(
            category = cat,
            matchers = keywords.map { rawKw ->
                val kw = rawKw.trim()
                val escaped = Regex.escape(kw)
                val exactWord = kw.all { it in 'a'..'z' || it in 'A'..'Z' } && kw.length <= 4
                if (exactWord) {
                    Regex("""(?:^|[^a-z0-9])$escaped(?:s|es)?(?:$|[^a-z0-9])""")
                } else {
                    Regex("""(?:^|[^a-z0-9])$escaped""")
                }
            }
        )
    }

    private data class OcrRowCluster(
        var avgCy: Float,
        var avgH: Float,
        val boxes: MutableList<OcrBoxLine>
    )

    /**
     * Reconstruye líneas horizontales reales a partir de las cajas OCR de ML Kit.
     * En tickets de supermercado, ML Kit suele separar la columna izquierda (nombre)
     * y la columna derecha (precio / descuento) en TextBlocks distintos.
     * Filtra detecciones de muy baja confianza (< 0.15) y preserva separación entre columnas.
     */
    fun reconstructLinesFromOcr(boxes: List<OcrBoxLine>): List<String> {
        val validBoxes = boxes
            .filter {
                it.text.isNotBlank() &&
                    (!it.confidence.isFinite() || it.confidence < 0f || it.confidence >= 0.15f)
            }
            .sortedWith(compareBy<OcrBoxLine>({ it.centerY }, { it.left }))
        if (validBoxes.isEmpty()) return emptyList()

        val rows = mutableListOf<OcrRowCluster>()
        for (box in validBoxes) {
            val lastRow = rows.lastOrNull()
            val boxH = box.height.toFloat()
            val boxCy = box.centerY.toFloat()
            val targetRow = if (lastRow != null) {
                val tol = max(8f, 0.55f * max(lastRow.avgH, boxH))
                if (abs(boxCy - lastRow.avgCy) <= tol) lastRow else null
            } else {
                null
            }

            if (targetRow != null) {
                val n = targetRow.boxes.size
                targetRow.avgCy = (targetRow.avgCy * n + boxCy) / (n + 1)
                targetRow.avgH = (targetRow.avgH * n + boxH) / (n + 1)
                targetRow.boxes += box
            } else {
                rows += OcrRowCluster(
                    avgCy = boxCy,
                    avgH = boxH,
                    boxes = mutableListOf(box)
                )
            }
        }

        return rows.mapNotNull { row ->
            val sortedRow = row.boxes.sortedBy { it.left }
            val sb = StringBuilder()
            for (i in sortedRow.indices) {
                val curr = sortedRow[i]
                val currText = curr.text.trim()
                if (i == 0) {
                    sb.append(currText)
                } else {
                    val prev = sortedRow[i - 1]
                    val gap = (curr.left - prev.right).toFloat()
                    val sep = if (gap > max(16f, row.avgH * 1.1f)) "   " else " "
                    sb.append(sep).append(currText)
                }
            }
            sb.toString().trim().takeIf { it.isNotBlank() }
        }
    }

    fun parseNumberLocale(raw: String): Double {
        val str = raw.replace(Regex("[$€£\\s]"), "").trim()
        if (str.isBlank()) return 0.0

        val normalized = when {
            Regex("""^\d{1,3}(\.\d{3})+,\d{1,2}$""").matches(str) ->
                str.replace(".", "").replace(",", ".")
            Regex("""^\d{1,3}(,\d{3})+\.\d{1,2}$""").matches(str) ->
                str.replace(",", "")
            ',' in str && '.' !in str ->
                str.replace(",", ".")
            str.count { it == '.' } > 1 -> {
                val parts = str.split('.')
                val last = parts.last()
                parts.dropLast(1).joinToString("") + "." + last
            }
            else -> str
        }

        val num = normalized.toDoubleOrNull() ?: return 0.0
        return if (num.isFinite() && num >= 0.0) roundMoney(num) else 0.0
    }

    fun parseQuantityNumber(raw: String): Double {
        val str = raw.replace(Regex("\\s+"), "").trim()
        if (str.isBlank()) return 0.0

        val normalized = when {
            ',' in str && '.' !in str -> str.replace(",", ".")
            Regex("""^\d{1,3}(,\d{3})+\.\d+$""").matches(str) -> str.replace(",", "")
            Regex("""^\d{1,3}(\.\d{3})+,\d+$""").matches(str) -> str.replace(".", "").replace(",", ".")
            else -> str
        }
        val num = normalized.toDoubleOrNull() ?: return 0.0
        return if (num.isFinite() && num >= 0.0) roundQty(num) else 0.0
    }

    fun inferCategoryFromName(name: String): String {
        val norm = ProductLabelParser.normalizeSearch(name)
        if (norm.isBlank()) return "General"
        for (rule in COMPILED_CATEGORY_RULES) {
            for (re in rule.matchers) {
                if (re.containsMatchIn(norm)) return rule.category
            }
        }
        return "General"
    }

    data class QuantityInfo(
        val quantity: String,
        val isPack: Boolean,
        val measureValue: Double? = null,
        val measureUnit: String = ""
    )

    fun extractQuantityInfoFromReceiptName(rawName: String): QuantityInfo {
        val src = rawName.trim()
        if (src.isBlank()) return QuantityInfo("1", false, null, "")

        val packMatch = Regex("""(?:^|[\s.xX*])(\d{1,3})\s*(?:UN|UNID|U)\b""", RegexOption.IGNORE_CASE).find(src)
        if (packMatch != null) {
            val count = packMatch.groupValues[1].toIntOrNull() ?: 0
            if (count > 1) return QuantityInfo("$count un", true, count.toDouble(), "un")
            if (count == 1) return QuantityInfo("1 un", false, 1.0, "un")
        }

        val unitMatch = Regex("""(?:^|[\s.xX*])(\d+(?:[.,]\d+)?)\s*(KG|GR|G|ML|CC|L|LT)\b""", RegexOption.IGNORE_CASE).find(src)
        if (unitMatch != null) {
            val rawNum = parseNumberLocale(unitMatch.groupValues[1])
            val unitRaw = unitMatch.groupValues[2].uppercase(Locale.ROOT)
            if (rawNum > 0.0) {
                if (unitRaw == "LT" || unitRaw == "L") {
                    if (rawNum >= 500.0) {
                        val liters = roundMoney(rawNum / 1000.0)
                        return QuantityInfo("${formatCompactNumber(liters)}L", false, liters, "L")
                    }
                    return QuantityInfo("${formatCompactNumber(rawNum)}L", false, rawNum, "L")
                }
                val unit = when (unitRaw) {
                    "GR", "G" -> "g"
                    "KG" -> "kg"
                    "ML" -> "ml"
                    "CC" -> "cc"
                    else -> unitRaw.lowercase(Locale.ROOT)
                }
                return QuantityInfo("${formatCompactNumber(rawNum)}$unit", false, rawNum, unit)
            }
        }

        val trailingMatch = Regex("""[\s.xX*](\d{3,4})\s*C?$""", RegexOption.IGNORE_CASE).find(src)
        if (trailingMatch != null) {
            val value = trailingMatch.groupValues[1].toIntOrNull() ?: 0
            if (value in 1500..5000 && value % 50 == 0) {
                val liters = roundMoney(value / 1000.0)
                return QuantityInfo("${formatCompactNumber(liters)}L", false, liters, "L")
            }
            if (value in 100..1000) {
                val upper = src.uppercase(Locale.ROOT)
                val likelyLiquid = Regex("""(COCA|AGUA|JUGO|VINAG|ACEITE|GASEOSA|GA\.|CERVEZA|POM|POMELO)""").containsMatchIn(upper)
                val unit = if (likelyLiquid) "ml" else "g"
                return QuantityInfo("$value$unit", false, value.toDouble(), unit)
            }
        }

        return QuantityInfo("1", false, null, "")
    }

    fun cleanReceiptDisplayName(rawName: String, brand: String = ""): String {
        val clean = rawName
            .replace(Regex("[#*_]+"), " ")
            .replace(Regex("""\.(?=[A-ZÁÉÍÓÚÑ0-9])""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""([A-Za-zÁÉÍÓÚÑ]+)(X?\d{2,4}(?:G|GR|KG|ML|CC|L)?)$""", RegexOption.IGNORE_CASE)) { m ->
                "${m.groupValues[1]} ${m.groupValues[2]}"
            }
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return ""

        val expandedTokens = clean.split(' ').mapNotNull { tok ->
            if (tok.isBlank()) return@mapNotNull null
            val normTok = tok.lowercase(Locale.ROOT).trimEnd('.')
            val mapped = ABBREVIATION_EXPANSIONS[normTok]
            when {
                mapped != null -> mapped
                Regex("""^\d+(?:g|kg|ml|cc|l|un)?$""", RegexOption.IGNORE_CASE).matches(tok) ->
                    tok.lowercase(Locale.ROOT)
                else -> tok.lowercase(Locale.ROOT).replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                }
            }
        }
        val formatted = expandedTokens.joinToString(" ")

        val cleanBrand = brand.trim()
        if (cleanBrand.isNotBlank()) {
            val normName = ProductLabelParser.normalizeSearch(formatted)
            val normBrand = ProductLabelParser.normalizeSearch(cleanBrand)
            if (normBrand.isNotBlank() && normBrand !in normName) {
                val titleBrand = cleanBrand.split(Regex("\\s+")).joinToString(" ") { w ->
                    w.lowercase(Locale.ROOT).replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                    }
                }
                return "$formatted $titleBrand".trim()
            }
        }
        return formatted
    }

    fun cleanCencosudTitle(rawTitle: String): String {
        val clean = rawTitle
            .replace(Regex("""\(\s*\d+(?:[.,]\d+)?\s*\)\s*$"""), "")
            .replace(Regex("""\bS\s*/\s*E(?:\s+1(?:\s*KG)?)?\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return ""

        return clean.split(' ').mapNotNull { tok ->
            if (tok.isBlank()) return@mapNotNull null
            if (Regex("""^(?:x?\d+(?:[.,]\d+)?(?:g|gr|kg|ml|cc|l|un)?|gr\.?)$""", RegexOption.IGNORE_CASE).matches(tok)) {
                tok.lowercase(Locale.ROOT)
            } else {
                tok.lowercase(Locale.ROOT).replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                }
            }
        }.joinToString(" ")
    }

    private fun normalizeDateString(raw: String): String {
        val m = Regex("""\b(\d{2})[/-](\d{2})[/-](\d{2,4})\b""").find(raw) ?: return ""
        val dd = m.groupValues[1]
        val mm = m.groupValues[2]
        val yy = if (m.groupValues[3].length == 2) "20${m.groupValues[3]}" else m.groupValues[3]
        return "$yy-$mm-$dd"
    }

    fun extractStoreMetadata(lines: List<String>, storeHint: String = ""): ReceiptStoreDto {
        var name = storeHint.trim()
        var address = ""
        var cuit = ""
        var date = ""
        var time = ""
        var subtotal = 0.0
        var totalDiscounts = 0.0
        var total = 0.0

        for (i in lines.indices) {
            val line = lines[i]
            if (name.isBlank()) {
                for (entry in KNOWN_STORE_PATTERNS) {
                    val m = entry.regex.find(line)
                    if (m != null) {
                        var rawStore = m.value.trim()
                        val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()
                        if (nextLine.isNotBlank() &&
                            Regex("""^(?:MALL|PLAZA|SHOPPING|CENTRO|OPEN\s+MALL)$""", RegexOption.IGNORE_CASE).matches(nextLine)
                        ) {
                            rawStore = "$rawStore $nextLine"
                        }
                        name = rawStore.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { w ->
                            w.lowercase(Locale.ROOT).replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                            }
                        }
                        break
                    }
                }
                if (name.isBlank() && Regex("""\bCENCOSUD\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                    name = "Cencosud"
                }
            }
            if (cuit.isBlank()) {
                Regex("""CUIT\s*:?\s*([\d-]{10,15})""", RegexOption.IGNORE_CASE).find(line)?.let {
                    cuit = it.groupValues[1].trim()
                }
            }
            if (address.isBlank()) {
                Regex("""DOM\.?\s*COM\.?\s*:?\s*(.+)$""", RegexOption.IGNORE_CASE).find(line)?.let {
                    address = it.groupValues[1].trim()
                }
            }
            if (date.isBlank()) {
                val dateM = Regex("""FECHA\s*:?\s*(\d{2}[/-]\d{2}[/-]\d{2,4})""", RegexOption.IGNORE_CASE).find(line)
                    ?: Regex("""\b(\d{2}[/-]\d{2}[/-]\d{2,4})\b""").find(line)
                if (dateM != null) date = normalizeDateString(dateM.groupValues[1])
            }
            if (time.isBlank()) {
                val timeM = Regex("""HORA\s*:?\s*(\d{1,2}:\d{2})""", RegexOption.IGNORE_CASE).find(line)
                    ?: Regex("""\b\d{2}[/-]\d{2}[/-]\d{2,4}\s+(\d{1,2}:\d{2})(?::\d{2})?\b""").find(line)
                if (timeM != null) time = timeM.groupValues[1].trim()
            }
            Regex("""^SUB\s*TOTAL(?:\s+SIN\s+DESCUENTOS)?\s*:?\s*\$?\s*(\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\d+)\s*$""", RegexOption.IGNORE_CASE)
                .find(line)?.let { subtotal = parseNumberLocale(it.groupValues[1]) }
            Regex("""^TOTAL\s+DESCUENTOS\s*:?\s*-?\s*\$?\s*(\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\d+)\s*$""", RegexOption.IGNORE_CASE)
                .find(line)?.let { totalDiscounts = parseNumberLocale(it.groupValues[1]) }
            Regex("""^(?:TOTAL(?:\s+A\s+PAGAR)?|IMPORTE\s+TOTAL)\s*:?\s*\$?\s*(\d+(?:[.,]\d{3})*(?:[.,]\d{2})|\d+)\s*$""", RegexOption.IGNORE_CASE)
                .find(line)?.let { total = parseNumberLocale(it.groupValues[1]) }
        }

        return ReceiptStoreDto(
            name = name,
            address = address,
            cuit = cuit,
            date = date,
            time = time,
            subtotal = subtotal,
            totalDiscounts = totalDiscounts,
            total = total
        )
    }

    fun parseReceiptTextLocal(
        rawText: String,
        storeHint: String = "",
        photoIndex: Int = 0
    ): ParsedReceiptPage {
        val lines = rawText
            .split(Regex("\\r?\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val store = extractStoreMetadata(lines, storeHint)
        val items = mutableListOf<ReceiptScannedItemDto>()
        val warnings = mutableListOf<String>()

        var leadingOrphanMultiplier: OrphanMultiplier? = null
        var leadingOrphanCencosudDetail: OrphanCencosudDetail? = null
        var leadingOrphanDiscount: OrphanDiscount? = null
        var pendingTitleLine: String? = null
        var sawBodyStart = false
        var inFooter = false

        for (line in lines) {
            if (Regex("""^(?:FACTURA\b|CONSUMIDOR\s+FINAL\b|DETALLE\b)""", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                sawBodyStart = true
                continue
            }

            if ((items.isNotEmpty() || sawBodyStart || leadingOrphanCencosudDetail != null || leadingOrphanMultiplier != null) &&
                FOOTER_START_RE.containsMatchIn(line)
            ) {
                inFooter = true
                pendingTitleLine = null
                continue
            }
            if (inFooter) continue

            // 1. Línea de descuento negativo (ej: "ANSES -121.28", "2do al 80% BONOBON -1,192.00")
            val discMatch = DISCOUNT_LINE_RE.find(line)
            if (discMatch != null) {
                val label = discMatch.groupValues[1].trim()
                val amount = parseNumberLocale(discMatch.groupValues[2].replace("-", ""))
                if (label.isNotBlank() && amount > 0.0) {
                    if (items.isNotEmpty()) {
                        val prev = items.last()
                        val newDisc = roundMoney(prev.discountAmount + amount)
                        val newNet = max(0.0, roundMoney(prev.lineTotal - newDisc))
                        val newDiscUnit = max(0.0, roundMoney(newNet / max(0.001, prev.receiptUnits)))
                        items[items.lastIndex] = prev.copy(
                            discountAmount = newDisc,
                            discountLabel = if (prev.discountLabel.isNotBlank()) "${prev.discountLabel} + $label" else label,
                            netLineTotal = newNet,
                            discountedUnitPrice = newDiscUnit
                        )
                    } else if (pendingTitleLine == null && leadingOrphanDiscount == null) {
                        leadingOrphanDiscount = OrphanDiscount(label, amount)
                    }
                }
                pendingTitleLine = null
                continue
            }

            // 2. Línea de detalle Cencosud: "0,814x1,490.00 / 91201  1,212.86"
            val cencosudMatch = CENCOSUD_DETAIL_RE.find(line)
            if (cencosudMatch != null) {
                val receiptUnits = parseQuantityNumber(cencosudMatch.groupValues[1])
                val unitPrice = parseNumberLocale(cencosudMatch.groupValues[2])
                val sku = cencosudMatch.groupValues[3].trim()
                val parsedTotal = parseNumberLocale(cencosudMatch.groupValues[4])
                val lineTotal = if (parsedTotal > 0.0) parsedTotal else roundMoney(receiptUnits * unitPrice)

                if (receiptUnits > 0.0 && unitPrice > 0.0) {
                    if (pendingTitleLine != null) {
                        val isWeighted = abs(receiptUnits - kotlin.math.round(receiptUnits)) > 0.0001 ||
                            Regex("""\b(?:S\s*/\s*E\s*1(?:\s*KG)?|1\s*KG)\b""", RegexOption.IGNORE_CASE).containsMatchIn(pendingTitleLine)
                        val cleanName = cleanCencosudTitle(pendingTitleLine)
                        val qtyInfo = if (isWeighted) {
                            QuantityInfo("1 kg", false, 1.0, "kg")
                        } else {
                            extractQuantityInfoFromReceiptName(pendingTitleLine)
                        }
                        val category = inferCategoryFromName("$cleanName $pendingTitleLine")

                        items += ReceiptScannedItemDto(
                            sku = sku,
                            rawName = pendingTitleLine,
                            name = cleanName.ifBlank { pendingTitleLine },
                            brand = "",
                            quantity = qtyInfo.quantity,
                            measureValue = qtyInfo.measureValue,
                            measureUnit = qtyInfo.measureUnit,
                            isPack = qtyInfo.isPack,
                            unitMeasure = if (isWeighted) "kg" else "un",
                            receiptUnits = receiptUnits,
                            unitPrice = unitPrice,
                            lineTotal = lineTotal,
                            discountAmount = 0.0,
                            discountLabel = "",
                            netLineTotal = lineTotal,
                            discountedUnitPrice = unitPrice,
                            category = category,
                            photoIndex = photoIndex
                        )
                        pendingTitleLine = null
                        continue
                    } else if (items.isEmpty() && leadingOrphanCencosudDetail == null) {
                        leadingOrphanCencosudDetail = OrphanCencosudDetail(
                            sku = sku,
                            receiptUnits = receiptUnits,
                            unitPrice = unitPrice,
                            lineTotal = lineTotal
                        )
                        continue
                    }
                }
            }

            // 3. Línea multiplicador estilo Tadicor: "PAMELA 2x1299.00x UN"
            val multMatch = MULTIPLIER_LINE_RE.find(line)
            if (multMatch != null) {
                val brand = multMatch.groupValues[1].trim()
                val units = parseQuantityNumber(multMatch.groupValues[2])
                val unitPrice = parseNumberLocale(multMatch.groupValues[3])
                if (units > 0.0 && unitPrice > 0.0) {
                    if (items.isNotEmpty() && pendingTitleLine == null) {
                        val prev = items.last()
                        val expectedTotal = units * unitPrice
                        if (prev.lineTotal <= 0.0 || abs(prev.lineTotal - expectedTotal) <= max(1.5, expectedTotal * 0.02)) {
                            val newTotal = if (prev.lineTotal <= 0.0) roundMoney(expectedTotal) else prev.lineTotal
                            val newNet = max(0.0, roundMoney(newTotal - prev.discountAmount))
                            val newDiscUnit = if (prev.discountAmount > 0.0) {
                                max(0.0, roundMoney(newNet / units))
                            } else {
                                unitPrice
                            }
                            val updatedName = if (brand.isNotBlank()) {
                                cleanReceiptDisplayName(prev.rawName, brand)
                            } else {
                                prev.name
                            }
                            items[items.lastIndex] = prev.copy(
                                receiptUnits = units,
                                unitPrice = unitPrice,
                                lineTotal = newTotal,
                                netLineTotal = newNet,
                                discountedUnitPrice = newDiscUnit,
                                brand = brand.ifBlank { prev.brand },
                                name = updatedName
                            )
                            continue
                        }
                    } else if (items.isEmpty() && pendingTitleLine == null && leadingOrphanMultiplier == null) {
                        leadingOrphanMultiplier = OrphanMultiplier(brand, units, unitPrice)
                        continue
                    }
                }
            }

            if (FISCAL_SKIP_RE.containsMatchIn(line)) {
                pendingTitleLine = null
                continue
            }

            // 4. Línea estándar de 1 línea: [SKU] DESCRIPCIÓN PRECIO
            val itemMatch = ITEM_LINE_RE.find(line)
            if (itemMatch != null) {
                val sku = itemMatch.groupValues[1].trim()
                val rawName = itemMatch.groupValues[2].trim()
                val lineTotal = parseNumberLocale(itemMatch.groupValues[3])
                val looksLikeTaxMetaTitle = Regex("""\(\s*\d+(?:[.,]\d+)?\s*\)\s*$""").containsMatchIn(line)

                if (!looksLikeTaxMetaTitle &&
                    rawName.isNotBlank() &&
                    lineTotal > 0.0 &&
                    !FISCAL_SKIP_RE.containsMatchIn(rawName) &&
                    !Regex("""^(?:LEGAJO|CP|SUCURSAL|POS|TEL|INICIO|HORA|FECHA|FACTURA|CAJERO|NRO)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawName)
                ) {
                    pendingTitleLine = null
                    val qtyInfo = extractQuantityInfoFromReceiptName(rawName)
                    val cleanName = cleanReceiptDisplayName(rawName)
                    val category = inferCategoryFromName("$cleanName $rawName")

                    items += ReceiptScannedItemDto(
                        sku = sku,
                        rawName = rawName,
                        name = cleanName.ifBlank { rawName },
                        brand = "",
                        quantity = qtyInfo.quantity,
                        measureValue = qtyInfo.measureValue,
                        measureUnit = qtyInfo.measureUnit,
                        isPack = qtyInfo.isPack,
                        unitMeasure = "un",
                        receiptUnits = 1.0,
                        unitPrice = lineTotal,
                        lineTotal = lineTotal,
                        discountAmount = 0.0,
                        discountLabel = "",
                        netLineTotal = lineTotal,
                        discountedUnitPrice = lineTotal,
                        category = category,
                        photoIndex = photoIndex
                    )
                    continue
                }
            }

            // 5. Posible título descriptivo (Cencosud) sin precio al final
            if (Regex("""[a-zA-ZÁÉÍÓÚÑáéíóúñ]{3,}""").containsMatchIn(line) &&
                line.length >= 4 &&
                !Regex("""[:=]{2,}""").containsMatchIn(line)
            ) {
                pendingTitleLine = line
            } else {
                pendingTitleLine = null
            }
        }

        if (items.isEmpty() && leadingOrphanCencosudDetail == null && pendingTitleLine == null && lines.isNotEmpty()) {
            warnings += "No se detectaron líneas con formato de producto y precio en el texto del ticket."
        }

        return ParsedReceiptPage(
            photoIndex = photoIndex,
            store = store,
            items = items,
            leadingOrphanMultiplier = leadingOrphanMultiplier,
            leadingOrphanCencosudDetail = leadingOrphanCencosudDetail,
            leadingOrphanDiscount = leadingOrphanDiscount,
            trailingPendingTitle = pendingTitleLine,
            warnings = warnings
        )
    }

    private fun consolidateSamePhotoDuplicates(items: List<ReceiptScannedItemDto>): List<ReceiptScannedItemDto> {
        val out = mutableListOf<ReceiptScannedItemDto>()
        for (item in items) {
            val matchIdx = out.indexOfFirst { ReceiptScanHelper.areReceiptItemsEquivalent(it, item) }
            if (matchIdx >= 0) {
                val target = out[matchIdx]
                val combinedUnits = roundQty(target.receiptUnits + item.receiptUnits)
                val combinedLineTotal = roundMoney(target.lineTotal + item.lineTotal)
                val combinedDiscount = roundMoney(target.discountAmount + item.discountAmount)
                val combinedNet = max(0.0, roundMoney(combinedLineTotal - combinedDiscount))
                val combinedDiscUnit = max(0.0, roundMoney(combinedNet / max(0.001, combinedUnits)))
                out[matchIdx] = target.copy(
                    receiptUnits = combinedUnits,
                    lineTotal = combinedLineTotal,
                    discountAmount = combinedDiscount,
                    netLineTotal = combinedNet,
                    discountedUnitPrice = combinedDiscUnit,
                    sku = target.sku.ifBlank { item.sku },
                    brand = target.brand.ifBlank { item.brand },
                    duplicateInReceipt = true
                )
            } else {
                out += item
            }
        }
        return out
    }

    fun mergePages(pages: List<ParsedReceiptPage>): ScanReceiptResponse {
        var storeName = ""
        var address = ""
        var cuit = ""
        var date = ""
        var time = ""
        var subtotal = 0.0
        var totalDiscounts = 0.0
        var total = 0.0

        val warnings = mutableListOf<String>()
        val merged = mutableListOf<ReceiptScannedItemDto>()
        var prevPendingTitle: String? = null

        for ((pIdx, page) in pages.withIndex()) {
            val pStore = page.store
            if (storeName.isBlank() && pStore.name.isNotBlank()) storeName = pStore.name.trim()
            if (address.isBlank() && pStore.address.isNotBlank()) address = pStore.address.trim()
            if (cuit.isBlank() && pStore.cuit.isNotBlank()) cuit = pStore.cuit.trim()
            if (date.isBlank() && pStore.date.isNotBlank()) date = pStore.date.trim()
            if (time.isBlank() && pStore.time.isNotBlank()) time = pStore.time.trim()
            if (pStore.subtotal > 0.0) subtotal = pStore.subtotal
            if (pStore.totalDiscounts > 0.0) totalDiscounts = pStore.totalDiscounts
            if (pStore.total > 0.0) total = pStore.total

            for (w in page.warnings) {
                if (w.isNotBlank() && w !in warnings) warnings += w
            }

            // Costura Cencosud entre fotos: título al final de foto previa + detalle al inicio de ésta
            if (!prevPendingTitle.isNullOrBlank() && page.leadingOrphanCencosudDetail != null) {
                val d = page.leadingOrphanCencosudDetail
                val isWeighted = abs(d.receiptUnits - kotlin.math.round(d.receiptUnits)) > 0.0001 ||
                    Regex("""\b(?:S\s*/\s*E\s*1(?:\s*KG)?|1\s*KG)\b""", RegexOption.IGNORE_CASE).containsMatchIn(prevPendingTitle)
                val cleanName = cleanCencosudTitle(prevPendingTitle)
                val qtyInfo = if (isWeighted) {
                    QuantityInfo("1 kg", false, 1.0, "kg")
                } else {
                    extractQuantityInfoFromReceiptName(prevPendingTitle)
                }
                merged += ReceiptScannedItemDto(
                    sku = d.sku,
                    rawName = prevPendingTitle,
                    name = cleanName.ifBlank { prevPendingTitle },
                    brand = "",
                    quantity = qtyInfo.quantity,
                    measureValue = qtyInfo.measureValue,
                    measureUnit = qtyInfo.measureUnit,
                    isPack = qtyInfo.isPack,
                    unitMeasure = if (isWeighted) "kg" else "un",
                    receiptUnits = d.receiptUnits,
                    unitPrice = d.unitPrice,
                    lineTotal = d.lineTotal,
                    discountAmount = 0.0,
                    discountLabel = "",
                    netLineTotal = d.lineTotal,
                    discountedUnitPrice = d.unitPrice,
                    category = inferCategoryFromName("$cleanName $prevPendingTitle"),
                    photoIndex = max(0, pIdx - 1)
                )
                prevPendingTitle = null
            }

            // Descuento huérfano al inicio de foto siguiente
            if (page.leadingOrphanDiscount != null && merged.isNotEmpty()) {
                val disc = page.leadingOrphanDiscount
                val tail = merged.last()
                val newDisc = roundMoney(tail.discountAmount + disc.amount)
                val newNet = max(0.0, roundMoney(tail.lineTotal - newDisc))
                val newDiscUnit = max(0.0, roundMoney(newNet / max(0.001, tail.receiptUnits)))
                merged[merged.lastIndex] = tail.copy(
                    discountAmount = newDisc,
                    discountLabel = if (tail.discountLabel.isNotBlank()) "${tail.discountLabel} + ${disc.label}" else disc.label,
                    netLineTotal = newNet,
                    discountedUnitPrice = newDiscUnit
                )
            }

            // Multiplicador huérfano estilo Tadicor al inicio de foto siguiente
            if (page.leadingOrphanMultiplier != null && merged.isNotEmpty()) {
                val orphan = page.leadingOrphanMultiplier
                val tail = merged.last()
                val expectedTotal = orphan.receiptUnits * orphan.unitPrice
                if (expectedTotal > 0.0 && abs(tail.lineTotal - expectedTotal) <= max(1.5, expectedTotal * 0.02)) {
                    val newDiscUnit = if (tail.discountAmount > 0.0) {
                        max(0.0, roundMoney((tail.lineTotal - tail.discountAmount) / orphan.receiptUnits))
                    } else {
                        orphan.unitPrice
                    }
                    val updatedName = if (orphan.brand.isNotBlank()) {
                        cleanReceiptDisplayName(tail.rawName.ifBlank { tail.name }, orphan.brand)
                    } else {
                        tail.name
                    }
                    merged[merged.lastIndex] = tail.copy(
                        receiptUnits = orphan.receiptUnits,
                        unitPrice = orphan.unitPrice,
                        discountedUnitPrice = newDiscUnit,
                        brand = orphan.brand.ifBlank { tail.brand },
                        name = updatedName
                    )
                }
            }

            prevPendingTitle = page.trailingPendingTitle

            val rawPageItems = page.items.map { it.copy(photoIndex = it.photoIndex.coerceAtLeast(0)) }
            if (rawPageItems.isEmpty()) continue

            // Deduplicar solapamiento de borde entre el final de la página previa y el inicio de ésta
            var startOffset = 0
            if (merged.isNotEmpty()) {
                val prevTail = merged.takeLast(3)
                val maxOverlap = min(prevTail.size, rawPageItems.size)
                for (k in maxOverlap downTo 1) {
                    val tailSlice = prevTail.takeLast(k)
                    val headSlice = rawPageItems.take(k)
                    val allMatch = tailSlice.indices.all { i ->
                        ReceiptScanHelper.areReceiptItemsEquivalent(tailSlice[i], headSlice[i])
                    }
                    if (allMatch) {
                        startOffset = k
                        warnings += "Se omitieron $k línea(s) solapadas entre la foto $pIdx y la foto ${pIdx + 1}."
                        break
                    }
                }
            }

            val nonOverlap = rawPageItems.drop(startOffset)
            val consolidatedPage = consolidateSamePhotoDuplicates(nonOverlap)

            for (item in consolidatedPage) {
                val existingIdx = merged.indexOfFirst { ReceiptScanHelper.areReceiptItemsEquivalent(it, item) }
                if (existingIdx >= 0) {
                    val target = merged[existingIdx]
                    val combinedUnits = roundQty(target.receiptUnits + item.receiptUnits)
                    val combinedTotal = roundMoney(target.lineTotal + item.lineTotal)
                    val combinedDisc = roundMoney(target.discountAmount + item.discountAmount)
                    val combinedNet = max(0.0, roundMoney(combinedTotal - combinedDisc))
                    val combinedDiscUnit = max(0.0, roundMoney(combinedNet / max(0.001, combinedUnits)))
                    merged[existingIdx] = target.copy(
                        receiptUnits = combinedUnits,
                        lineTotal = combinedTotal,
                        discountAmount = combinedDisc,
                        netLineTotal = combinedNet,
                        discountedUnitPrice = combinedDiscUnit,
                        sku = target.sku.ifBlank { item.sku },
                        brand = target.brand.ifBlank { item.brand },
                        duplicateInReceipt = true
                    )
                } else {
                    merged += item
                }
            }
        }

        val indexed = merged.mapIndexed { idx, it -> it.copy(index = idx) }
        return ScanReceiptResponse(
            ok = true,
            ready = true,
            provider = "local-android-receipt",
            imagesReceived = pages.size,
            store = ReceiptStoreDto(
                name = storeName,
                address = address,
                cuit = cuit,
                date = date,
                time = time,
                subtotal = subtotal,
                totalDiscounts = totalDiscounts,
                total = total
            ),
            items = indexed,
            summary = ReceiptScanHelper.computeSummary(indexed),
            warnings = warnings
        )
    }

    fun matchWithCatalog(
        items: List<ReceiptScannedItemDto>,
        catalogProducts: List<ProductDto>
    ): List<ReceiptScannedItemDto> {
        val ordered = catalogProducts.sortedWith(
            compareBy<ProductDto>({ if (it.can_edit) 0 else 1 }, { -it.id })
        )

        val bySku = LinkedHashMap<String, ProductDto>()
        val byName = LinkedHashMap<String, ProductDto>()
        val list = mutableListOf<Pair<String, ProductDto>>()

        for (p in ordered) {
            val sku = ProductLabelParser.normalizeSearch(p.barcode)
            val normName = ProductLabelParser.normalizeSearch(p.name)
            if (sku.length >= 4 && !bySku.containsKey(sku)) bySku[sku] = p
            if (normName.isNotBlank() && !byName.containsKey(normName)) byName[normName] = p
            if (normName.isNotBlank()) list += normName to p
        }

        return items.mapIndexed { idx, item ->
            val inferred = extractQuantityInfoFromReceiptName(
                item.rawName.ifBlank { item.name }.ifBlank { item.quantity }
            )
            val resolvedMeasure = if (item.measureValue != null) {
                MeasureHelper.normalizeMeasure(item.measureValue, item.measureUnit)
            } else if (inferred.measureValue != null) {
                MeasureHelper.normalizeMeasure(inferred.measureValue, inferred.measureUnit)
            } else {
                MeasureHelper.parseMeasureString(item.quantity)
            }
            val baseItem = item.copy(
                measureValue = resolvedMeasure.value,
                measureUnit = resolvedMeasure.unit
            )

            val skuNorm = ProductLabelParser.normalizeSearch(baseItem.sku)
            val nameNorm = ProductLabelParser.normalizeSearch(baseItem.name)
            val rawNorm = ProductLabelParser.normalizeSearch(baseItem.rawName)

            val matched = when {
                skuNorm.length >= 4 && bySku.containsKey(skuNorm) -> bySku[skuNorm]
                nameNorm.isNotBlank() && byName.containsKey(nameNorm) -> byName[nameNorm]
                rawNorm.isNotBlank() && byName.containsKey(rawNorm) -> byName[rawNorm]
                else -> {
                    val probe = if (nameNorm.length >= 5) nameNorm else rawNorm
                    if (probe.length >= 5) {
                        val partial = list.filter { (n, _) ->
                            n.length >= 5 && (probe in n || n in probe)
                        }
                        if (partial.size == 1) partial.first().second else null
                    } else null
                }
            }

            if (matched != null) {
                val priceDiff = abs(matched.price - baseItem.unitPrice)
                val matchedDto = ReceiptMatchedProductDto(
                    id = matched.id,
                    name = matched.name,
                    price = matched.price,
                    category = matched.category.ifBlank { "General" },
                    store_location = matched.store_location,
                    visibility = if (matched.visibility == "public") "public" else "private",
                    can_edit = matched.can_edit
                )
                val (status, action) = if (priceDiff < 0.01) {
                    "existing_same" to "skip"
                } else {
                    "existing_price_diff" to if (matched.can_edit) "update_price" else "create"
                }
                val finalMeasure = if (baseItem.measureValue != null) {
                    MeasureHelper.normalizeMeasure(baseItem.measureValue, baseItem.measureUnit)
                } else {
                    MeasureHelper.normalizeMeasure(matched.measure_value, matched.measure_unit)
                }
                baseItem.copy(
                    index = idx,
                    measureValue = finalMeasure.value,
                    measureUnit = finalMeasure.unit,
                    matchStatus = status,
                    matchedProduct = matchedDto,
                    commitAction = action,
                    included = action != "skip"
                )
            } else {
                baseItem.copy(
                    index = idx,
                    matchStatus = "new",
                    matchedProduct = null,
                    commitAction = "create",
                    included = true
                )
            }
        }
    }

    private fun formatCompactNumber(v: Double): String {
        val roundedLong = v.toLong()
        return if (abs(v - roundedLong) < 0.005) roundedLong.toString() else v.toString()
    }

    private fun roundMoney(v: Double): Double = (v * 100.0).roundToLong() / 100.0
    private fun roundQty(v: Double): Double = (v * 1000.0).roundToLong() / 1000.0
}
