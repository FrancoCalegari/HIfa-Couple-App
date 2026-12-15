package com.example.hifa.franco.calegari.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.hifa.franco.calegari.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val update: AvailableAppUpdate) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateManager {

    const val GITHUB_OWNER = "FrancoCalegari"
    const val GITHUB_REPO = "HIfa-Couple-App"
    const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val RELEASES_LIST_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=5"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var backendOutcome: BackendVersionParseOutcome? = null
        var backendSucceeded = false

        // 1. Consultar primero /api/v1/mobile/version en el backend (incluye forceUpdate, minSupportedVersionCode y SHA-256)
        try {
            val backendUrl = "${BuildConfig.API_BASE_URL}mobile/version".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("currentVersionCode", currentVersionCode.toString())
                ?.addQueryParameter("currentVersionName", currentVersionName)
                ?.addQueryParameter("channel", "stable")
                ?.build()

            if (backendUrl != null) {
                val req = Request.Builder()
                    .url(backendUrl)
                    .header("Accept", "application/json")
                    .header("User-Agent", "$GITHUB_REPO/$currentVersionName")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body.string()
                        val parsed = AppUpdateVersionHelper.parseBackendVersionResponse(
                            rawJson = body,
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode
                        )
                        if (parsed != null) {
                            backendSucceeded = true
                            backendOutcome = parsed
                            if (parsed.update != null) {
                                return@withContext UpdateCheckResult.UpdateAvailable(parsed.update)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            // Continuamos con fallback directo a GitHub Releases
        }

        // 2. Fallback directo a GitHub Releases (cubre el caso de releases recién creadas aún no sincronizadas o backend sin conexión)
        val minHint = backendOutcome?.minSupportedVersionCode ?: 1
        try {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "$GITHUB_REPO/$currentVersionName")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext checkReleasesFallback(
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode,
                        minSupportedVersionCodeHint = minHint
                    )
                }
                if (!resp.isSuccessful) {
                    if (backendSucceeded) {
                        return@withContext UpdateCheckResult.UpToDate(currentVersionName)
                    }
                    return@withContext UpdateCheckResult.Error(
                        "No se pudo consultar actualizaciones (HTTP ${resp.code})."
                    )
                }
                val body = resp.body.string()
                val update = AppUpdateVersionHelper.parseSingleRelease(
                    rawJson = body,
                    currentVersionName = currentVersionName,
                    allowPrerelease = false,
                    currentVersionCode = currentVersionCode,
                    minSupportedVersionCodeHint = minHint
                )
                if (update != null) {
                    UpdateCheckResult.UpdateAvailable(update)
                } else {
                    UpdateCheckResult.UpToDate(currentVersionName)
                }
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (backendSucceeded) {
                return@withContext UpdateCheckResult.UpToDate(currentVersionName)
            }
            UpdateCheckResult.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Sin conexión para buscar actualizaciones."
            )
        }
    }

    private fun checkReleasesFallback(
        currentVersionName: String,
        currentVersionCode: Int,
        minSupportedVersionCodeHint: Int
    ): UpdateCheckResult {
        val req = Request.Builder()
            .url(RELEASES_LIST_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "$GITHUB_REPO/$currentVersionName")
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) {
                return UpdateCheckResult.UpToDate(currentVersionName)
            }
            if (!resp.isSuccessful) {
                return UpdateCheckResult.Error(
                    "No se pudo consultar actualizaciones (HTTP ${resp.code})."
                )
            }
            val body = resp.body.string()
            val update = AppUpdateVersionHelper.findLatestUpdateFromList(
                rawJson = body,
                currentVersionName = currentVersionName,
                allowPrerelease = false,
                currentVersionCode = currentVersionCode,
                minSupportedVersionCodeHint = minSupportedVersionCodeHint
            )
            return if (update != null) {
                UpdateCheckResult.UpdateAvailable(update)
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        }
    }

    fun updatesDir(context: Context): File {
        return File(context.cacheDir, "updates").apply { mkdirs() }
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        update: AvailableAppUpdate,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = updatesDir(context)
        dir.listFiles()?.forEach { existing ->
            runCatching { existing.delete() }
        }
        val safeTag = update.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val tempFile = File(dir, "HIfa-Couple-App-$safeTag.apk.part")
        val finalFile = File(dir, "HIfa-Couple-App-$safeTag.apk")
        val expectedSha256 = AppUpdateVersionHelper.normalizeSha256(update.sha256)

        try {
            val req = Request.Builder()
                .url(update.downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "$GITHUB_REPO/${BuildConfig.VERSION_NAME}")
                .build()

            val digest = if (expectedSha256.isNotBlank()) MessageDigest.getInstance("SHA-256") else null

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Error al descargar APK (HTTP ${resp.code}).")
                    )
                }
                val body = resp.body
                val total = body.contentLength().let { len ->
                    if (len > 0L) len else update.assetSizeBytes
                }
                onProgress(0L, total)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastEmitMs = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest?.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L) {
                                lastEmitMs = now
                                onProgress(downloaded, total)
                            }
                        }
                        output.flush()
                        onProgress(downloaded, total)
                    }
                }
            }

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("El archivo descargado está vacío.")
                )
            }

            if (digest != null && expectedSha256.isNotBlank()) {
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        SecurityException("La verificación de integridad SHA-256 del APK falló. Reintentá la descarga.")
                    )
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(finalFile)
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            tempFile.delete()
            Result.failure(e)
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
