package com.example.hifa.franco.calegari.core.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.example.hifa.franco.calegari.BuildConfig
import com.example.hifa.franco.calegari.data.model.UploadRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

object MediaResolver {

    // Vercel serverless payload limit is ~4.5 MB. Base64 adds ~33% overhead -> ~3.2 MB binary max.
    private const val MAX_UPLOAD_BINARY_BYTES = 3_200_000L

    const val DEFAULT_IMAGE_MAX_DIMENSION = 1080
    const val AVATAR_MAX_DIMENSION = 512
    const val DEFAULT_TARGET_IMAGE_BYTES = 280_000
    const val AVATAR_TARGET_IMAGE_BYTES = 120_000
    const val AI_SCAN_TARGET_IMAGE_BYTES = 220_000
    const val RECEIPT_MAX_DIMENSION = 1800
    const val RECEIPT_TARGET_IMAGE_BYTES = 420_000
    const val RECEIPT_JPEG_QUALITY = 84
    const val DEFAULT_WEBP_QUALITY = 78

    data class PreparedUpload(
        val filename: String,
        val mimeType: String,
        val dataUrl: String
    ) {
        val isVideo: Boolean get() = mimeType.startsWith("video/", ignoreCase = true)
    }

    sealed class PreparedUploadResult {
        data class Success(val data: PreparedUpload) : PreparedUploadResult()
        data class Error(val message: String) : PreparedUploadResult()
    }

    fun resolveUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("/")) {
            BuildConfig.WEB_URL.trimEnd('/') + trimmed
        } else {
            trimmed
        }
    }

    suspend fun uriToDataUrl(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_IMAGE_MAX_DIMENSION,
        targetMaxBytes: Int = DEFAULT_TARGET_IMAGE_BYTES
    ): Pair<String, String>? {
        return when (val res = uriToPreparedUpload(context, uri, maxDimension, targetMaxBytes)) {
            is PreparedUploadResult.Success -> res.data.filename to res.data.dataUrl
            is PreparedUploadResult.Error -> null
        }
    }

    suspend fun uriToPreparedUpload(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_IMAGE_MAX_DIMENSION,
        targetMaxBytes: Int = DEFAULT_TARGET_IMAGE_BYTES
    ): PreparedUploadResult = withContext(Dispatchers.IO) {
        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
        val filename = queryFileName(context, uri)
            ?: if (mimeType.startsWith("video/")) "video.mp4" else "upload.webp"

        if (mimeType.equals("image/gif", ignoreCase = true)) {
            val knownSize = queryFileSize(context, uri)
            if (knownSize != null && knownSize <= 1_500_000L) {
                val rawBytes = readBytesWithinLimit(context, uri, 1_500_000L)
                if (rawBytes != null) {
                    val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                    return@withContext PreparedUploadResult.Success(
                        PreparedUpload(
                            filename = filename,
                            mimeType = "image/gif",
                            dataUrl = "data:image/gif;base64,$b64"
                        )
                    )
                }
            }
        }

        if (mimeType.startsWith("image/")) {
            val decoded = decodeBitmapFromUri(context, uri, maxDimension = maxDimension)
                ?: return@withContext PreparedUploadResult.Error("No se pudo abrir o decodificar la imagen seleccionada.")
            val bytes = compressBitmapUnderBudget(
                bitmap = decoded,
                format = preferredWebpFormat(),
                initialQuality = DEFAULT_WEBP_QUALITY,
                targetMaxBytes = targetMaxBytes
            )
            decoded.recycle()
            if (bytes.size.toLong() > MAX_UPLOAD_BINARY_BYTES) {
                return@withContext PreparedUploadResult.Error("La imagen comprimida supera el límite permitido.")
            }
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val cleanName = replaceExtension(filename, "webp")
            PreparedUploadResult.Success(
                PreparedUpload(
                    filename = cleanName,
                    mimeType = "image/webp",
                    dataUrl = "data:image/webp;base64,$b64"
                )
            )
        } else {
            val knownSize = queryFileSize(context, uri)
            if (knownSize != null && knownSize > MAX_UPLOAD_BINARY_BYTES) {
                return@withContext PreparedUploadResult.Error(
                    "El archivo supera el límite máximo permitido (~3.2 MB para subir al servidor)."
                )
            }
            val bytes = readBytesWithinLimit(context, uri, MAX_UPLOAD_BINARY_BYTES)
                ?: return@withContext PreparedUploadResult.Error(
                    "No se pudo leer el archivo o supera el límite máximo (~3.2 MB)."
                )
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            PreparedUploadResult.Success(
                PreparedUpload(
                    filename = filename,
                    mimeType = mimeType,
                    dataUrl = "data:$mimeType;base64,$b64"
                )
            )
        }
    }

    fun bitmapToPngDataUrl(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/png;base64,$b64"
    }

    fun bitmapToWebpDataUrl(
        bitmap: Bitmap,
        maxDimension: Int = DEFAULT_IMAGE_MAX_DIMENSION,
        quality: Int = DEFAULT_WEBP_QUALITY,
        targetMaxBytes: Int = DEFAULT_TARGET_IMAGE_BYTES
    ): String {
        val scaled = scaleDown(bitmap, maxDimension)
        val bytes = compressBitmapUnderBudget(
            bitmap = scaled,
            format = preferredWebpFormat(),
            initialQuality = quality,
            targetMaxBytes = targetMaxBytes
        )
        if (scaled !== bitmap) scaled.recycle()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:image/webp;base64,$b64"
    }

    fun bitmapToJpegDataUrl(
        bitmap: Bitmap,
        maxDimension: Int = DEFAULT_IMAGE_MAX_DIMENSION,
        quality: Int = DEFAULT_WEBP_QUALITY,
        targetMaxBytes: Int = DEFAULT_TARGET_IMAGE_BYTES
    ): String {
        val scaled = scaleDown(bitmap, maxDimension)
        val bytes = compressBitmapUnderBudget(
            bitmap = scaled,
            format = Bitmap.CompressFormat.JPEG,
            initialQuality = quality,
            targetMaxBytes = targetMaxBytes
        )
        if (scaled !== bitmap) scaled.recycle()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    suspend fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_IMAGE_MAX_DIMENSION
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val orientation = readExifOrientation(context, uri)
            val oriented = applyExifOrientation(raw, orientation)
            if (oriented !== raw) raw.recycle()

            val scaled = scaleDown(oriented, maxDimension)
            if (scaled !== oriented) oriented.recycle()
            scaled
        } catch (_: Exception) {
            null
        }
    }

    fun prepareCroppedBitmapForVlm(bitmap: Bitmap, maxDimension: Int = 768): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        // Center-crop outer 8% margin to focus on product packaging/label
        val padX = (w * 0.08f).toInt().coerceAtLeast(0)
        val padY = (h * 0.08f).toInt().coerceAtLeast(0)
        val cropW = (w - padX * 2).coerceAtLeast(1)
        val cropH = (h - padY * 2).coerceAtLeast(1)
        val cropped = if (w > 200 && h > 200) {
            Bitmap.createBitmap(bitmap, padX, padY, cropW, cropH)
        } else {
            bitmap
        }
        val scaled = scaleDown(cropped, maxDimension)
        if (cropped !== bitmap && cropped !== scaled) {
            cropped.recycle()
        }
        return scaled
    }

    fun buildUploadRequest(filename: String, dataUrl: String): UploadRequest {
        return UploadRequest(filename = filename, dataUrl = dataUrl)
    }

    fun replaceExtension(filename: String, newExt: String): String {
        val clean = filename.trim().ifBlank { "upload" }
        val base = clean.substringBeforeLast('.', missingDelimiterValue = clean)
        val ext = newExt.trimStart('.')
        return "$base.$ext"
    }

    internal fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, targetMaxDim: Int): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || targetMaxDim <= 0) return 1
        var inSampleSize = 1
        val maxSide = max(rawWidth, rawHeight)
        while ((maxSide / (inSampleSize * 2)) >= targetMaxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun preferredWebpFormat(): Bitmap.CompressFormat {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }

    private fun compressBitmapUnderBudget(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        initialQuality: Int,
        targetMaxBytes: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        var quality = initialQuality.coerceIn(35, 95)
        bitmap.compress(format, quality, out)
        var bytes = out.toByteArray()

        while (bytes.size > targetMaxBytes && quality > 48) {
            quality = (quality - 12).coerceAtLeast(48)
            out.reset()
            bitmap.compress(format, quality, out)
            bytes = out.toByteArray()
        }

        if (bytes.size > targetMaxBytes) {
            val reducedMax = (max(bitmap.width, bitmap.height) * 0.72f).toInt().coerceAtLeast(320)
            val smaller = scaleDown(bitmap, reducedMax)
            if (smaller !== bitmap) {
                out.reset()
                smaller.compress(format, 58, out)
                smaller.recycle()
                val smallerBytes = out.toByteArray()
                if (smallerBytes.size < bytes.size) {
                    bytes = smallerBytes
                }
            }
        }
        return bytes
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun readBytesWithinLimit(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return@use null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
