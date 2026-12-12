package com.example.hifa.franco.calegari.core.network

import com.example.hifa.franco.calegari.data.model.ErrorResponse
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(val message: String, val code: Int? = null) : ApiResult<Nothing>
}

private val errorJson = Json { ignoreUnknownKeys = true }

suspend fun <T> safeApiCall(block: suspend () -> T): ApiResult<T> {
    return try {
        ApiResult.Success(block())
    } catch (e: HttpException) {
        val rawBody = e.response()?.errorBody()?.string()
        val parsedMsg = if (!rawBody.isNullOrBlank()) {
            try {
                errorJson.decodeFromString<ErrorResponse>(rawBody).error
            } catch (_: Exception) {
                null
            }
        } else null
        ApiResult.Error(
            message = parsedMsg ?: "Error del servidor (HTTP ${e.code()})",
            code = e.code()
        )
    } catch (e: IOException) {
        ApiResult.Error(
            message = "Sin conexión a internet o servidor inaccesible. Revisa tu red.",
            code = null
        )
    } catch (e: Exception) {
        ApiResult.Error(
            message = e.message ?: "Error inesperado",
            code = null
        )
    }
}
