package com.example.hifa.franco.calegari.core.scanner

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.io.File
import java.util.Locale
import kotlin.math.max

enum class SocVendor(val displayName: String) {
    QUALCOMM("Qualcomm Snapdragon"),
    MEDIATEK("MediaTek"),
    UNISOC("Unisoc"),
    OTHER("Genérico")
}

data class SocHardwareProfile(
    val vendor: SocVendor,
    val socLabel: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val isLowRam: Boolean,
    val isHighTier: Boolean
)

data class ReceiptProcessingTuning(
    val ocrConcurrency: Int,
    val targetMaxDimension: Int,
    val useContrastLut: Boolean,
    val allowOnDeviceVlm: Boolean,
    val eagerRecycleAfterOcr: Boolean,
    val workerThreadPriority: Int,
    val strategySummary: String
)

object ReceiptSocOptimizer {

    @Volatile
    private var cachedProfile: SocHardwareProfile? = null

    fun detectProfile(context: Context): SocHardwareProfile {
        cachedProfile?.let { return it }

        val manufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER
        } else {
            ""
        }
        val model = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL
        } else {
            ""
        }
        val cpuInfoHint = readProcCpuInfoHint()
        val combinedSignal = listOf(
            manufacturer,
            model,
            Build.HARDWARE,
            Build.BOARD,
            cpuInfoHint
        ).filter { it.isNotBlank() }.joinToString(" ")

        val vendor = classifyVendor(combinedSignal)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val (totalRamMb, isLowRam) = if (am != null) {
            am.getMemoryInfo(memInfo)
            (memInfo.totalMem / (1024L * 1024L)) to (memInfo.lowMemory || am.isLowRamDevice)
        } else {
            4096L to false
        }

        val isHighTier = classifyHighTier(
            vendor = vendor,
            signal = combinedSignal,
            cpuCores = cpuCores,
            totalRamMb = totalRamMb,
            isLowRam = isLowRam
        )

        val label = listOf(manufacturer, model)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            .joinToString(" ")
            .ifBlank { Build.HARDWARE.ifBlank { vendor.displayName } }

        val profile = SocHardwareProfile(
            vendor = vendor,
            socLabel = label,
            cpuCores = cpuCores,
            totalRamMb = totalRamMb,
            isLowRam = isLowRam,
            isHighTier = isHighTier
        )
        cachedProfile = profile
        return profile
    }

    internal fun classifyVendor(rawSignal: String): SocVendor {
        val norm = rawSignal.lowercase(Locale.ROOT)
        return when {
            listOf("qualcomm", "qcom", "snapdragon", "kryo", "adreno").any { it in norm } ||
                Regex("""\b(?:sm|sdm|msm|apq|qcs)\d{3,4}\b""").containsMatchIn(norm) -> SocVendor.QUALCOMM

            listOf("mediatek", "mtk", "dimensity", "helio").any { it in norm } ||
                Regex("""\bmt\d{4}[a-z0-9]*\b""").containsMatchIn(norm) -> SocVendor.MEDIATEK

            listOf("unisoc", "spreadtrum", "sprd", "tiger").any { it in norm } ||
                Regex("""\b(?:ums|sc|t)\d{3,5}[a-z0-9]*\b""").containsMatchIn(norm) -> SocVendor.UNISOC

            else -> SocVendor.OTHER
        }
    }

    internal fun classifyHighTier(
        vendor: SocVendor,
        signal: String,
        cpuCores: Int,
        totalRamMb: Long,
        isLowRam: Boolean
    ): Boolean {
        if (isLowRam || totalRamMb < 3500L || cpuCores < 6) return false
        val norm = signal.lowercase(Locale.ROOT)
        return when (vendor) {
            SocVendor.QUALCOMM -> {
                totalRamMb >= 4096L && !Regex("""\b(?:sm4|sdm4|msm89|qm2)\d+\b""").containsMatchIn(norm)
            }
            SocVendor.MEDIATEK -> {
                val isDimensityOrHelioG = "dimensity" in norm ||
                    Regex("""\bmt6[89]\d{2}\b""").containsMatchIn(norm) ||
                    Regex("""\bg9\d\b|\bg8\d\b""").containsMatchIn(norm)
                totalRamMb >= 4096L && (isDimensityOrHelioG || totalRamMb >= 5500L)
            }
            SocVendor.UNISOC -> {
                // Tiger T606/T612/T616/T700/T760/T820 con >= 4 GB RAM
                totalRamMb >= 4096L && ("t6" in norm || "t7" in norm || "t8" in norm || "ums" in norm)
            }
            SocVendor.OTHER -> totalRamMb >= 4096L && cpuCores >= 8
        }
    }

    fun tuningFor(profile: SocHardwareProfile): ReceiptProcessingTuning {
        return when (profile.vendor) {
            SocVendor.QUALCOMM -> {
                if (profile.isHighTier) {
                    val workers = (profile.cpuCores / 2).coerceIn(2, 4)
                    ReceiptProcessingTuning(
                        ocrConcurrency = workers,
                        targetMaxDimension = if (profile.totalRamMb >= 6144L) 1920 else 1760,
                        useContrastLut = true,
                        allowOnDeviceVlm = true,
                        eagerRecycleAfterOcr = false,
                        workerThreadPriority = Process.THREAD_PRIORITY_MORE_FAVORABLE,
                        strategySummary = "Qualcomm High-Tier (${workers}h · LUT · VLM/AICore)"
                    )
                } else {
                    ReceiptProcessingTuning(
                        ocrConcurrency = if (profile.isLowRam) 1 else 2,
                        targetMaxDimension = 1520,
                        useContrastLut = true,
                        allowOnDeviceVlm = false,
                        eagerRecycleAfterOcr = true,
                        workerThreadPriority = Process.THREAD_PRIORITY_BACKGROUND,
                        strategySummary = "Qualcomm Eco (2h · RAM-safe)"
                    )
                }
            }

            SocVendor.MEDIATEK -> {
                if (profile.isHighTier) {
                    // Dimensity / Helio G8x-G9x: 2-3 hilos balanceados para no saturar los núcleos pequeños
                    val workers = if (profile.totalRamMb >= 6144L && profile.cpuCores >= 8) 3 else 2
                    ReceiptProcessingTuning(
                        ocrConcurrency = workers,
                        targetMaxDimension = 1720,
                        useContrastLut = true,
                        allowOnDeviceVlm = profile.totalRamMb >= 6144L,
                        eagerRecycleAfterOcr = true,
                        workerThreadPriority = Process.THREAD_PRIORITY_DEFAULT,
                        strategySummary = "MediaTek Performance (${workers}h · LUT · big.LITTLE)"
                    )
                } else {
                    ReceiptProcessingTuning(
                        ocrConcurrency = 1,
                        targetMaxDimension = 1440,
                        useContrastLut = true,
                        allowOnDeviceVlm = false,
                        eagerRecycleAfterOcr = true,
                        workerThreadPriority = Process.THREAD_PRIORITY_BACKGROUND,
                        strategySummary = "MediaTek Helio Eco (1h · baja memoria)"
                    )
                }
            }

            SocVendor.UNISOC -> {
                // Unisoc: evitar contención de ancho de banda y omitir probe IPC a Gemini Nano/AICore
                val workers = if (profile.isHighTier) 2 else 1
                ReceiptProcessingTuning(
                    ocrConcurrency = workers,
                    targetMaxDimension = if (profile.isHighTier) 1560 else 1360,
                    useContrastLut = true,
                    allowOnDeviceVlm = false,
                    eagerRecycleAfterOcr = true,
                    workerThreadPriority = Process.THREAD_PRIORITY_BACKGROUND,
                    strategySummary = "Unisoc Tuned (${workers}h · LUT entero · sin VLM IPC)"
                )
            }

            SocVendor.OTHER -> {
                val workers = if (profile.isHighTier) 3 else if (profile.isLowRam) 1 else 2
                ReceiptProcessingTuning(
                    ocrConcurrency = workers,
                    targetMaxDimension = if (profile.isHighTier) 1760 else 1520,
                    useContrastLut = true,
                    allowOnDeviceVlm = profile.totalRamMb >= 6144L,
                    eagerRecycleAfterOcr = true,
                    workerThreadPriority = Process.THREAD_PRIORITY_DEFAULT,
                    strategySummary = "Estándar (${workers}h · LUT)"
                )
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun createOcrDispatcher(tuning: ReceiptProcessingTuning): CoroutineDispatcher {
        return Dispatchers.Default.limitedParallelism(tuning.ocrConcurrency.coerceIn(1, 4))
    }

    /**
     * Preprocesamiento rápido en enteros con LUT adaptativo por histograma de luminancia.
     * Mejora nitidez de tinta térmica gris/descolorida en tickets sin asignaciones float ni ColorMatrix,
     * optimizado para ancho de banda de memoria en MediaTek / Unisoc / Snapdragon.
     */
    fun preprocessReceiptBitmap(
        source: Bitmap,
        tuning: ReceiptProcessingTuning
    ): Bitmap {
        val scaled = downscaleIfNeeded(source, tuning.targetMaxDimension)
        if (!tuning.useContrastLut) return scaled

        val w = scaled.width
        val h = scaled.height
        if (w <= 0 || h <= 0) return scaled

        return try {
            val total = w * h
            val pixels = IntArray(total)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)

            // Muestreo rápido de histograma (paso 2 para minimizar ciclos en CPU móviles)
            val hist = IntArray(256)
            var sampledCount = 0
            var idx = 0
            while (idx < total) {
                val c = pixels[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (77 * r + 150 * g + 29 * b) shr 8
                hist[luma]++
                sampledCount++
                idx += 2
            }

            // Percentiles 2% y 96% para estirar contraste del papel térmico y tinta oscura
            val lowTarget = (sampledCount * 0.02f).toInt().coerceAtLeast(1)
            val highTarget = (sampledCount * 0.96f).toInt().coerceAtLeast(lowTarget + 1)

            var acc = 0
            var minLuma = 0
            var maxLuma = 255
            var foundMin = false
            for (v in 0..255) {
                acc += hist[v]
                if (!foundMin && acc >= lowTarget) {
                    minLuma = v
                    foundMin = true
                }
                if (acc >= highTarget) {
                    maxLuma = v
                    break
                }
            }

            val range = (maxLuma - minLuma).coerceAtLeast(24)
            if (range >= 230 && minLuma <= 12 && maxLuma >= 242) {
                // Ya tiene excelente contraste; evitar escritura extra
                return scaled
            }

            // Construir LUT de 256 entradas en enteros (con ligera curva S para texto más nítido)
            val lut = IntArray(256)
            val scaleFixed = (255 shl 10) / range
            for (v in 0..255) {
                val stretched = (((v - minLuma) * scaleFixed) shr 10).coerceIn(0, 255)
                val boosted = when {
                    stretched < 95 -> (stretched * 82) / 100
                    stretched > 195 -> (stretched + ((255 - stretched) / 3)).coerceAtMost(255)
                    else -> stretched
                }
                lut[v] = (0xFF shl 24) or (boosted shl 16) or (boosted shl 8) or boosted
            }

            for (i in 0 until total) {
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (77 * r + 150 * g + 29 * b) shr 8
                pixels[i] = lut[luma]
            }

            val out = createBitmap(w, h)
            out.setPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled !== source && tuning.eagerRecycleAfterOcr) {
                scaled.recycle()
            }
            out
        } catch (_: OutOfMemoryError) {
            scaled
        } catch (_: Exception) {
            scaled
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDimension || maxDimension <= 0) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return bitmap.scale(w, h)
    }

    private fun readProcCpuInfoHint(): String {
        return runCatching {
            val file = File("/proc/cpuinfo")
            if (!file.exists() || !file.canRead()) return@runCatching ""
            file.readLines()
                .filter { line ->
                    line.startsWith("Hardware", ignoreCase = true) ||
                        line.startsWith("Processor", ignoreCase = true) ||
                        line.startsWith("model name", ignoreCase = true)
                }
                .take(4)
                .joinToString(" ")
        }.getOrDefault("")
    }
}
