package com.example.hifa.franco.calegari.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.util.Base64
import android.view.WindowManager
import com.example.hifa.franco.calegari.core.network.MediaResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

object WidgetBitmapUtils {

    private val imageHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return 6L * bounds.width().toLong() * bounds.height().toLong()
            }
        }
        val dm = context.resources.displayMetrics
        return 6L * dm.widthPixels.toLong() * dm.heightPixels.toLong()
    }

    fun decodeDownsampledWidgetBitmap(
        context: Context,
        sourceFile: File,
        distinctImageCount: Int = 1,
        maxWidthDp: Int = 220,
        maxHeightDp: Int = 110,
        config: Bitmap.Config = Bitmap.Config.RGB_565
    ): Bitmap? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        val density = context.resources.displayMetrics.density
        val targetWidthPx = max(1, (maxWidthDp * density).toInt())
        val targetHeightPx = max(1, (maxHeightDp * density).toInt())
        val requestedBytesPerPixel = when (config) {
            Bitmap.Config.ALPHA_8 -> 1L
            Bitmap.Config.RGB_565 -> 2L
            else -> 4L
        }
        val perImageCapBytes = calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inPreferredConfig = config
        }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val bytesPerPixel = if (bounds.outConfig != null && bounds.outConfig != config) {
            4L
        } else {
            requestedBytesPerPixel
        }
        var sampleSize = 1
        while (
            (bounds.outWidth / (sampleSize * 2) >= targetWidthPx &&
                bounds.outHeight / (sampleSize * 2) >= targetHeightPx) ||
            (bounds.outWidth / sampleSize > targetWidthPx * 2) ||
            (bounds.outHeight / sampleSize > targetHeightPx * 2)
        ) {
            sampleSize *= 2
        }
        while (
            (max(1, bounds.outWidth / sampleSize).toLong() *
                max(1, bounds.outHeight / sampleSize).toLong() *
                bytesPerPixel) > perImageCapBytes
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = config
        }
        return BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
    }

    fun widgetCacheFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "widget_cache").apply { mkdirs() }
        return File(dir, fileName)
    }

    suspend fun cacheNotitaDrawing(
        context: Context,
        rawUrlOrDataUrl: String,
        targetFileName: String,
        authToken: String? = null
    ): String = withContext(Dispatchers.IO) {
        val trimmed = rawUrlOrDataUrl.trim()
        val outFile = widgetCacheFile(context, targetFileName)
        if (trimmed.isBlank()) {
            if (outFile.exists()) outFile.delete()
            return@withContext ""
        }

        val bytes = decodeSourceBytes(trimmed, authToken) ?: return@withContext ""
        val decoded = decodeBounded(bytes, maxWidthPx = 420, maxHeightPx = 220) ?: return@withContext ""
        // Flatten onto opaque white RGB_565 so drawings stay crisp and strictly 2 bytes/px.
        val flat = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.RGB_565)
        val canvas = Canvas(flat)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(decoded, 0f, 0f, null)
        if (flat !== decoded) decoded.recycle()

        try {
            FileOutputStream(outFile).use { out ->
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                flat.compress(fmt, 85, out)
            }
            targetFileName
        } catch (_: Throwable) {
            ""
        } finally {
            flat.recycle()
        }
    }

    private fun decodeSourceBytes(raw: String, authToken: String?): ByteArray? {
        if (raw.startsWith("data:", ignoreCase = true)) {
            val commaIdx = raw.indexOf(',')
            if (commaIdx <= 0) return null
            val header = raw.substring(0, commaIdx)
            val payload = raw.substring(commaIdx + 1)
            return if (header.contains(";base64", ignoreCase = true)) {
                runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
            } else {
                null
            }
        }
        val resolved = MediaResolver.resolveUrl(raw) ?: return null
        val reqBuilder = Request.Builder().url(resolved)
        if (!authToken.isNullOrBlank() && resolved.startsWith("https://hifa-proyecto.vercel.app")) {
            reqBuilder.addHeader("Authorization", "Bearer $authToken")
        }
        return runCatching {
            imageHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()
            }
        }.getOrNull()
    }

    private fun decodeBounded(bytes: ByteArray, maxWidthPx: Int, maxHeightPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (
            (bounds.outWidth / (sampleSize * 2) >= maxWidthPx &&
                bounds.outHeight / (sampleSize * 2) >= maxHeightPx) ||
            (bounds.outWidth / sampleSize > maxWidthPx * 2) ||
            (bounds.outHeight / sampleSize > maxHeightPx * 2)
        ) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: return null

        val scale = min(
            maxWidthPx.toFloat() / decoded.width.toFloat(),
            maxHeightPx.toFloat() / decoded.height.toFloat()
        ).coerceAtMost(1f)
        if (scale >= 0.98f) return decoded

        val targetW = max(1, (decoded.width * scale).toInt())
        val targetH = max(1, (decoded.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }
}
