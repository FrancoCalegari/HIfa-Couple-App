package com.example.hifa.franco.calegari.core.scanner

import com.example.hifa.franco.calegari.data.model.StructuredProductJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import java.util.Locale

data class OcrLineCandidate(
    val text: String,
    val heightPx: Int = 0,
    val isFrontImage: Boolean = true,
    val topPx: Int = 0
)

data class ParsedOcrResult(
    val structured: StructuredProductJson,
    val isPack: Boolean = false,
    val detectedPrice: Double? = null,
    val extraDescriptionNotes: String = ""
)

object ProductLabelParser {

    val DEFAULT_CATEGORIES = listOf(
        "Frutas y verduras",
        "Almacén",
        "Bebidas",
        "Lácteos",
        "Limpieza",
        "Carnicería",
        "Panadería / Snacks",
        "Farmacia / Cuidado",
        "Hogar",
        "General"
    )

    val QUICK_PRODUCT_SECTIONS = listOf(
        "Frutas y verduras",
        "Almacén",
        "Lácteos",
        "Limpieza",
        "Carnicería",
        "Bebidas"
    )

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val packRegex = Regex(
        """(?i)(\bpack\b|\bcombo\b|\bmultipack\b|\b\d+\s*[x×]\s*\d+\s*(?:ml|l|lt|lts|g|gr|kg|cc|u|un|unidades)?\b|\bx\s*\d+\s*(?:u|un|unidades|latas|botellas|sobres|paquetes)\b)"""
    )

    private val netContentRegex = Regex(
        """(?i)(\b\d+\s*[x×]\s*\d+(?:[.,]\d+)?\s*(?:ml|l|lt|lts|cc|g|gr|kg|oz)\b|\b\d+(?:[.,]\d+)?\s*(?:kg|g|gr|grs|mg|ml|cc|l|lt|lts|litros?|oz|lb)\b|\b\d+\s*(?:unidades|unid\.?|u\.|sobres|saquitos|cápsulas|capsulas|rollos|pañales|hojas)\b)"""
    )

    private val netContentOnlyLineRegex = Regex(
        """(?i)^(?:cont\.?\s*neto|peso\s*neto|contenido\s*neto)?\s*[:.]?\s*(?:\d+\s*[x×]\s*)?\d+(?:[.,]\d+)?\s*(?:kg|g|gr|grs|mg|ml|cc|l|lt|lts|litros?|oz|lb|unidades|unid\.?|u\.|sobres|saquitos|rollos)\s*$"""
    )

    private val priceRegex = Regex(
        """(?i)(?:ARS|\$|US\$)\s*(\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
    )

    private val boilerplateLineRegex = Regex(
        """(?i)^(?:industria|elaborado|fabricado|importado|distribuido|fraccionado|envasado|origen|ingredientes|informaci[oó]n\s+nutricional|tabla\s+nutricional|valor\s+energ[eé]tico|porci[oó]n|porciones|carbohidratos|az[uú]cares|prote[ií]nas|grasas|fibra\s+alimentaria|sodio|colesterol|calcio|hierro|conservar|mantener|almacenar|una\s+vez\s+abierto|consumir|modo\s+de\s+uso|instrucciones|preparaci[oó]n|agitar\s+antes|lote|vto|vencimiento|rnpa|rne|cuit|senasa|anmat|tel\.?|atenci[oó]n\s+al|servicio\s+al|www\.|http|@|cont\.?\s*neto|peso\s*neto|contenido\s*neto|sin\s*tacc|libre\s*de\s*gluten|apto\s+cel[ií]acos?|exceso\s+en|alto\s+en|ministerio\s+de\s+salud|envase\s+reciclable|no\s+arrojar|contiene\s+derivados|puede\s+contener|\d{5,}).*"""
    )

    private val nutritionFragmentRegex = Regex(
        """(?i)(\b\d+(?:[.,]\d+)?\s*(?:kcal|kj|%vd|% vd)\b|\b(?:valor\s+energ[eé]tico|grasas\s+totales|grasas\s+saturadas|grasas\s+trans|az[uú]cares\s+a[ñn]adidos|fibra\s+alimentaria|informaci[oó]n\s+nutricional)\b|\bexceso\s+en\b)"""
    )

    private val marketingDescriptorRegex = Regex(
        """(?i)^(?:ideal\s+para|fuente\s+de|rico\s+en|con\s+vitaminas?|ahora\s+con|libre\s+de|sin\s+az[uú]cares?|bajo\s+en|reducido\s+en|0%\s+|100%\s+|nuevo|nueva|edici[oó]n|presentaci[oó]n|f[oó]rmula|rinde\s+\d+|producto\s+a\s+base|alimento\s+enriquecido|sabor\s+artificial|m[aá]s\s+contenido|pack\s+ahorro|oferta|larga\s+vida\s+(?:fortificada|enriquecida)).*"""
    )

    private val productNounKeywords = setOf(
        "leche", "yogur", "queso", "manteca", "crema", "ricota", "dulce",
        "arroz", "fideo", "fideos", "pasta", "harina", "aceite", "azucar", "sal",
        "cafe", "te", "yerba", "mate", "jugo", "agua", "gaseosa", "cerveza", "vino", "soda",
        "galletita", "galletitas", "alfajor", "pan", "tostada", "tostadas", "budin",
        "chocolate", "caramelo", "snack", "papas",
        "carne", "pollo", "cerdo", "pescado", "milanesa", "hamburguesa", "salchicha", "asado",
        "manzana", "banana", "tomate", "papa", "cebolla", "lechuga", "zanahoria", "naranja",
        "limon", "palta", "pera", "uva", "frutilla", "zapallo", "morron",
        "detergente", "lavandina", "jabon", "suavizante", "limpiador", "desinfectante",
        "esponja", "papel", "rollo", "shampoo", "acondicionador", "desodorante", "cepillo",
        "atun", "salsa", "pure", "mermelada", "cereal", "avena", "polenta", "huevo", "huevos",
        "alimento", "bebida", "sopa", "caldo", "mayonesa", "ketchup", "mostaza"
    )

    fun normalizeSearch(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun matchesCategoryFilter(productCategory: String, selectedCategory: String): Boolean {
        val sel = normalizeSearch(selectedCategory)
        if (sel.isBlank()) return true
        val prod = normalizeSearch(productCategory)
        if (sel == "frutas y verduras") {
            return prod == "frutas y verduras" ||
                prod == "feria" ||
                prod == "verduleria" ||
                prod == "carniceria / verduleria" ||
                prod.contains("fruta") ||
                prod.contains("verdur")
        }
        return prod == sel
    }

    fun parseStructuredJson(rawOutput: String): StructuredProductJson? {
        if (rawOutput.isBlank()) return null
        val cleaned = rawOutput
            .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()
        val match = Regex("\\{[\\s\\S]*\\}").find(cleaned) ?: return null
        return runCatching {
            val obj = lenientJson.parseToJsonElement(match.value) as? JsonObject ?: return null
            val nombreRaw = (obj["nombre"] ?: obj["name"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val marca = (obj["marca"] ?: obj["brand"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val contenido = (obj["contenido_neto"] ?: obj["net_content"] ?: obj["quantity"])
                ?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val categoriaRaw = (obj["categoria"] ?: obj["category"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val descripcion = (obj["descripcion"] ?: obj["description"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val nombre = sanitizeTitle(nombreRaw)
            val categoria = mapToHifaCategory(categoriaRaw.ifBlank { "$nombre $marca" })
            if (nombre.isBlank() && marca.isBlank() && contenido.isBlank()) {
                null
            } else {
                StructuredProductJson(
                    nombre = nombre,
                    marca = marca,
                    contenido_neto = contenido,
                    categoria = categoria,
                    descripcion = descripcion
                )
            }
        }.getOrNull()
    }

    fun formatStructuredJson(structured: StructuredProductJson): String {
        return lenientJson.encodeToString(StructuredProductJson.serializer(), structured)
    }

    fun parseFromRawOcr(rawText: String): ParsedOcrResult {
        val cleanText = rawText.trim()
        if (cleanText.isBlank()) {
            return ParsedOcrResult(StructuredProductJson())
        }
        val candidates = cleanText
            .lines()
            .mapNotNull { line ->
                val normalized = line.replace(Regex("\\s+"), " ").trim()
                if (normalized.length >= 2 && normalized != "---") {
                    OcrLineCandidate(text = normalized, heightPx = 0, isFrontImage = true)
                } else {
                    null
                }
            }
        return parseFromOcrCandidates(candidates, rawTextOverride = cleanText)
    }

    fun parseFromOcrCandidates(
        candidates: List<OcrLineCandidate>,
        rawTextOverride: String = ""
    ): ParsedOcrResult {
        val cleanedCandidates = candidates
            .map { it.copy(text = it.text.replace(Regex("\\s+"), " ").trim()) }
            .filter { it.text.length >= 2 }

        val combinedRaw = rawTextOverride.ifBlank {
            cleanedCandidates.joinToString("\n") { it.text }
        }
        if (combinedRaw.isBlank()) {
            return ParsedOcrResult(StructuredProductJson())
        }

        val netContent = netContentRegex.find(combinedRaw)?.value?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val isPack = packRegex.containsMatchIn(combinedRaw)
        val detectedPrice = extractPrice(combinedRaw)

        val validLines = cleanedCandidates.filter { cand ->
            val line = cand.text
            !boilerplateLineRegex.matches(line) &&
                !nutritionFragmentRegex.containsMatchIn(line) &&
                !netContentOnlyLineRegex.matches(line) &&
                !priceRegex.matches(line) &&
                line.any { it.isLetter() } &&
                line.length in 2..70
        }

        // Priorizar imagen frontal para detectar marca y nombre; usar trasera solo si la frontal no tuvo texto útil
        val frontPool = validLines.filter { it.isFrontImage }
        val titlePool = if (frontPool.any { !marketingDescriptorRegex.matches(it.text) }) {
            frontPool
        } else {
            validLines
        }

        // Detectar marca evitando capturar nombres genéricos de producto (ej. "Leche Entera")
        val nonDescriptorTitlePool = titlePool.filter { !marketingDescriptorRegex.matches(it.text) }
        val brandCandidate = nonDescriptorTitlePool
            .take(4)
            .firstOrNull { cand -> isLikelyBrandLine(cand.text, hasMoreLinesAfter = nonDescriptorTitlePool.size > 1) }

        val brand = brandCandidate?.text.orEmpty()

        val namePool = nonDescriptorTitlePool.filter { it.text != brand }
            .ifEmpty { titlePool.filter { it.text != brand } }

        val maxHeight = namePool.maxOfOrNull { it.heightPx }.takeIf { (it ?: 0) > 0 } ?: 1

        val scoredNames = namePool.mapIndexed { idx, cand ->
            cand to scoreNameCandidate(cand, idx, maxHeight)
        }.sortedByDescending { it.second }

        val primaryNameCand = scoredNames.firstOrNull()?.first
        var rawName = primaryNameCand?.text.orEmpty()

        // Solo anexar una línea siguiente si el nombre base es muy corto y la línea siguiente es una variante corta (ej. sabor)
        if (primaryNameCand != null) {
            val primaryWords = rawName.split(" ").filter { it.isNotBlank() }
            if (primaryWords.size <= 2 && rawName.length <= 22) {
                val primaryIdx = namePool.indexOf(primaryNameCand)
                val nextCand = namePool.getOrNull(primaryIdx + 1)
                if (nextCand != null &&
                    !marketingDescriptorRegex.matches(nextCand.text) &&
                    !containsProductNoun(nextCand.text)
                ) {
                    val nextWords = nextCand.text.split(" ").filter { it.isNotBlank() }
                    val combined = "$rawName ${nextCand.text}"
                    if (nextWords.size in 1..3 && nextCand.text.length <= 22 && combined.length <= 42) {
                        rawName = combined
                    }
                }
            }
        }

        if (rawName.isBlank()) {
            rawName = brand.ifBlank {
                cleanedCandidates.firstOrNull { it.isFrontImage }?.text
                    ?: cleanedCandidates.firstOrNull()?.text.orEmpty()
            }
        }
        val cleanName = sanitizeTitle(rawName)
        val cleanBrand = if (brand.equals(cleanName, ignoreCase = true)) "" else brand

        // Líneas descriptivas secundarias (sabores, atributos) que NO son el nombre ni la marca ni ruido legal/nutricional
        val descriptorNotes = frontPool
            .ifEmpty { validLines }
            .map { it.text }
            .filter { text ->
                text != cleanBrand &&
                    !text.equals(cleanName, ignoreCase = true) &&
                    !cleanName.contains(text, ignoreCase = true) &&
                    !netContentOnlyLineRegex.matches(text) &&
                    text.length in 4..55
            }
            .distinctBy { normalizeSearch(it) }
            .take(2)
            .joinToString(" · ")

        val category = mapToHifaCategory("$cleanName $cleanBrand $descriptorNotes")

        val structured = StructuredProductJson(
            nombre = cleanName,
            marca = cleanBrand,
            contenido_neto = netContent,
            categoria = category,
            descripcion = descriptorNotes
        )

        return ParsedOcrResult(
            structured = structured,
            isPack = isPack,
            detectedPrice = detectedPrice,
            extraDescriptionNotes = descriptorNotes
        )
    }

    private fun isLikelyBrandLine(line: String, hasMoreLinesAfter: Boolean): Boolean {
        if (!hasMoreLinesAfter) return false
        if (containsProductNoun(line)) return false
        if (netContentRegex.containsMatchIn(line)) return false
        val words = line.split(" ").filter { it.isNotBlank() }
        if (words.size !in 1..3 || line.length !in 2..24) return false
        val isAllCaps = line == line.uppercase(Locale.getDefault()) && line.any { it.isLetter() }
        val isSingleCapitalized = words.size == 1 && words.first().firstOrNull()?.isUpperCase() == true
        return isAllCaps || isSingleCapitalized
    }

    private fun containsProductNoun(line: String): Boolean {
        val tokens = normalizeSearch(line).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        return tokens.any { it in productNounKeywords }
    }

    private fun scoreNameCandidate(cand: OcrLineCandidate, index: Int, maxHeight: Int): Int {
        val text = cand.text
        val words = text.split(" ").filter { it.isNotBlank() }
        var score = 0
        if (cand.isFrontImage) score += 35
        if (cand.heightPx > 0) {
            score += ((cand.heightPx.toFloat() / maxHeight.toFloat()) * 55f).toInt()
        }
        if (containsProductNoun(text)) score += 30
        if (marketingDescriptorRegex.matches(text)) score -= 35
        when {
            words.size in 1..5 && text.length <= 38 -> score += 18
            words.size >= 7 || text.length > 48 -> score -= 24
        }
        score += (10 - index.coerceAtMost(10))
        return score
    }

    internal fun sanitizeTitle(raw: String): String {
        val collapsed = raw.replace(Regex("\\s+"), " ").trim().trim('-', '·', ':', ';', ',')
        if (collapsed.length <= 56) return collapsed
        val cut = collapsed.take(56)
        val lastSpace = cut.lastIndexOf(' ')
        return if (lastSpace >= 20) cut.substring(0, lastSpace).trim() else cut.trim()
    }

    fun mapToHifaCategory(raw: String): String {
        val norm = normalizeSearch(raw)
        if (norm.isBlank()) return "General"

        DEFAULT_CATEGORIES.firstOrNull { normalizeSearch(it) == norm }?.let { return it }

        return when {
            listOf(
                "fruta", "verdura", "verduleria", "feria",
                "tomate", "papa", "cebolla", "manzana", "banana", "lechuga",
                "zanahoria", "limon", "naranja", "pera", "uva", "palta",
                "zapallo", "calabaza", "morron", "ajo", "espinaca", "rucula",
                "brocoli", "repollo", "batata", "mandarina", "frutilla", "durazno",
                "kiwi", "produce", "fruit", "vegetable"
            ).any { it in norm } -> "Frutas y verduras"

            listOf("leche", "yogur", "queso", "manteca", "crema", "lacteo", "dairy", "milk", "cheese", "ricota", "dulce de leche")
                .any { it in norm } -> "Lácteos"

            listOf("gaseosa", "agua", "jugo", "cerveza", "vino", "bebida", "soda", "cola", "te ", "cafe", "yerba", "energizante", "beverage", "drink")
                .any { it in norm } -> "Bebidas"

            listOf("lavandina", "detergente", "jabon liquido", "suavizante", "limpiador", "limpieza", "desinfectante", "esponja", "papel higienico", "rollo de cocina", "cleaning")
                .any { it in norm } -> "Limpieza"

            listOf("shampoo", "acondicionador", "pasta dental", "cepillo", "desodorante", "crema corporal", "farmacia", "ibuprofeno", "paracetamol", "panal", "alcohol", "jabon de tocador", "cuidado")
                .any { it in norm } -> "Farmacia / Cuidado"

            listOf("galletita", "alfajor", "snack", "papas fritas", "pan ", "panader", "facturas", "tostadas", "budin", "chocolate", "caramelo", "biscuit", "cookie", "bakery")
                .any { it in norm } -> "Panadería / Snacks"

            listOf("carne", "carniceria", "pollo", "cerdo", "pescado", "asado", "bife", "milanesa", "picada", "chorizo", "salchicha", "meat")
                .any { it in norm } -> "Carnicería"

            listOf("foco", "lampara", "pila", "bateria", "hogar", "cocina", "utensilio", "bolsa de residuos", "vela")
                .any { it in norm } -> "Hogar"

            listOf("arroz", "fideo", "pasta", "harina", "aceite", "azucar", "sal ", "conserva", "atun", "salsa", "pure", "mermelada", "almacen", "cereal", "avena", "polenta", "legumbre", "grocery", "pantry")
                .any { it in norm } -> "Almacén"

            else -> "General"
        }
    }

    fun buildProductDescription(
        structured: StructuredProductJson,
        extraNotes: String = ""
    ): String {
        val parts = mutableListOf<String>()
        if (structured.marca.isNotBlank() &&
            !structured.nombre.contains(structured.marca, ignoreCase = true)
        ) {
            parts += "Marca: ${structured.marca}"
        }
        val notesSource = extraNotes.ifBlank { structured.descripcion }.trim()
        if (notesSource.isNotBlank() &&
            !notesSource.equals(structured.nombre, ignoreCase = true) &&
            !notesSource.equals(structured.marca, ignoreCase = true)
        ) {
            parts += notesSource
        }
        if (structured.contenido_neto.isNotBlank()) {
            parts += "Contenido neto: ${structured.contenido_neto}"
        }
        return parts
            .flatMap { it.split(" · ") }
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(structured.nombre, ignoreCase = true) }
            .distinctBy { normalizeSearch(it) }
            .joinToString(" · ")
    }

    internal fun extractPrice(text: String): Double? {
        val match = priceRegex.find(text) ?: return null
        val rawNum = match.groupValues.getOrNull(1)?.trim() ?: return null
        return parseLocalizedAmount(rawNum)
    }

    private fun parseLocalizedAmount(raw: String): Double? {
        val clean = raw.replace(" ", "")
        return when {
            clean.contains(".") && clean.contains(",") -> {
                val lastDot = clean.lastIndexOf('.')
                val lastComma = clean.lastIndexOf(',')
                if (lastComma > lastDot) {
                    clean.replace(".", "").replace(",", ".").toDoubleOrNull()
                } else {
                    clean.replace(",", "").toDoubleOrNull()
                }
            }
            clean.contains(",") -> {
                val afterComma = clean.substringAfterLast(',')
                if (afterComma.length == 3) {
                    clean.replace(",", "").toDoubleOrNull()
                } else {
                    clean.replace(",", ".").toDoubleOrNull()
                }
            }
            clean.contains(".") -> {
                val afterDot = clean.substringAfterLast('.')
                if (afterDot.length == 3 && clean.count { it == '.' } >= 1) {
                    clean.replace(".", "").toDoubleOrNull()
                } else {
                    clean.toDoubleOrNull()
                }
            }
            else -> clean.toDoubleOrNull()
        }?.takeIf { it > 0.0 }
    }
}
