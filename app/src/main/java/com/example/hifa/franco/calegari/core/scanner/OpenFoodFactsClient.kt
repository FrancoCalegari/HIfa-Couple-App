package com.example.hifa.franco.calegari.core.scanner

import com.example.hifa.franco.calegari.data.model.StructuredProductJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OpenFoodFactsMatch(
    val barcode: String,
    val structured: StructuredProductJson,
    val imageUrl: String = "",
    val genericDescription: String = ""
)

@Serializable
private data class OffApiResponse(
    val status: Int = 0,
    val product: OffProductPayload? = null
)

@Serializable
private data class OffProductPayload(
    val product_name_es: String = "",
    val product_name: String = "",
    val generic_name_es: String = "",
    val generic_name: String = "",
    val brands: String = "",
    val quantity: String = "",
    val categories: String = "",
    val categories_tags: List<String> = emptyList(),
    val image_front_url: String = "",
    val image_url: String = ""
)

object OpenFoodFactsClient {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun lookup(barcode: String): OpenFoodFactsMatch? = withContext(Dispatchers.IO) {
        val clean = barcode.trim()
        if (clean.length < 6) return@withContext null
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url =
            "https://world.openfoodfacts.org/api/v2/product/$encoded.json" +
                "?fields=product_name,product_name_es,generic_name_es,generic_name,brands,quantity,categories,categories_tags,image_front_url,image_url"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "HifaParejasAndroid/1.0 (https://hifa-proyecto.vercel.app)")
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body.string()
                parseResponse(body, clean)
            }
        }.getOrNull()
    }

    internal fun parseResponse(rawJson: String, barcode: String): OpenFoodFactsMatch? {
        if (rawJson.isBlank()) return null
        val parsed = runCatching { json.decodeFromString<OffApiResponse>(rawJson) }.getOrNull()
            ?: return null
        if (parsed.status != 1 || parsed.product == null) return null

        val p = parsed.product
        val nombre = p.product_name_es.ifBlank { p.product_name }.trim()
        val marca = p.brands.split(",").firstOrNull()?.trim().orEmpty()
        val contenido = p.quantity.trim()
        val catSource = buildString {
            append(p.categories)
            append(' ')
            append(p.categories_tags.joinToString(" "))
            append(' ')
            append(nombre)
        }
        val categoria = ProductLabelParser.mapToHifaCategory(catSource)
        if (nombre.isBlank() && marca.isBlank()) return null

        return OpenFoodFactsMatch(
            barcode = barcode,
            structured = StructuredProductJson(
                nombre = nombre.ifBlank { marca },
                marca = marca,
                contenido_neto = contenido,
                categoria = categoria
            ),
            imageUrl = p.image_front_url.ifBlank { p.image_url }.trim(),
            genericDescription = p.generic_name_es.ifBlank { p.generic_name }.trim()
        )
    }
}
