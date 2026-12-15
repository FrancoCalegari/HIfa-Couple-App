package com.example.hifa.franco.calegari.core.network

import com.example.hifa.franco.calegari.core.diagnostics.HifaDiagnosticLog
import com.example.hifa.franco.calegari.data.model.ErrorResponse
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

sealed interface ApiResult<out T> {
    data class Success<T>(
        val data: T,
        val fromCache: Boolean = false,
        val cachedAtEpochMs: Long? = null
    ) : ApiResult<T>

    data class Error(
        val message: String,
        val code: Int? = null,
        val isNetworkError: Boolean = false
    ) : ApiResult<Nothing>
}

private val errorJson = Json { ignoreUnknownKeys = true }

suspend fun <T> safeApiCall(
    tag: String? = null,
    block: suspend () -> T
): ApiResult<T> {
    return try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        val rawBody = e.response()?.errorBody()?.string()
        val parsedMsg = if (!rawBody.isNullOrBlank()) {
            try {
                errorJson.decodeFromString<ErrorResponse>(rawBody).error
            } catch (_: Exception) {
                null
            }
        } else null
        val msg = parsedMsg ?: "Error del servidor (HTTP ${e.code()})"
        HifaDiagnosticLog.recordError(
            source = tag?.let { "API:$it" } ?: "API",
            message = msg,
            code = e.code()
        )
        ApiResult.Error(
            message = msg,
            code = e.code(),
            isNetworkError = e.code() >= 500
        )
    } catch (e: IOException) {
        val detail = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
        HifaDiagnosticLog.recordError(
            source = tag?.let { "NET:$it" } ?: "NET",
            message = detail
        )
        ApiResult.Error(
            message = "Sin conexión a internet o servidor inaccesible. Revisa tu red.",
            code = null,
            isNetworkError = true
        )
    } catch (e: Exception) {
        val msg = e.message ?: "Error inesperado"
        HifaDiagnosticLog.recordError(
            source = tag?.let { "APP:$it" } ?: "APP",
            message = "${e::class.java.simpleName}: $msg"
        )
        ApiResult.Error(
            message = msg,
            code = null,
            isNetworkError = false
        )
    }
}
