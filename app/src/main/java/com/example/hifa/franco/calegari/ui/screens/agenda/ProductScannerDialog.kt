package com.example.hifa.franco.calegari.ui.screens.agenda

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.hifa.franco.calegari.core.scanner.ProductHybridPipeline
import com.google.mlkit.vision.barcode.BarcodeScanning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ProductScanCaptureResult(
    val mainBitmap: Bitmap? = null,
    val extraBitmaps: List<Bitmap> = emptyList(),
    val barcode: String? = null
)

private enum class ScannerStep {
    BARCODE_OR_SINGLE,
    FRONT_MAIN_PHOTO
}

/**
 * Escáner en 2 pasos cuando hay código de barras:
 * 1) Al escanear el código de barras, guarda esa 1ª foto como 2ª imagen (extra/trasera).
 * 2) Luego pide sacar la 2ª foto (frente del producto) para usarla como 1ª imagen (principal).
 * Si el producto no tiene código de barras (ej. frutas y verduras), captura la foto directamente como principal.
 */
@Composable
fun ProductScannerDialog(
    debugMode: Boolean = false,
    onDismiss: () -> Unit,
    onScanComplete: (ProductScanCaptureResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var scanStep by remember { mutableStateOf(ScannerStep.BARCODE_OR_SINGLE) }
    var detectedBarcode by remember { mutableStateOf<String?>(null) }
    var autoCapturedCode by remember { mutableStateOf<String?>(null) }
    var backBarcodeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var deliveredResult by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (!deliveredResult) {
                backBarcodeBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (!hasCameraPermission) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        "Necesitamos permiso de cámara para escanear productos.",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Permitir cámara")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cerrar", color = Color.White)
                    }
                }
            } else {
                val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
                val barcodeScanner = remember {
                    runCatching {
                        BarcodeScanning.getClient(ProductHybridPipeline.createBarcodeScannerOptions())
                    }.onFailure { err ->
                        cameraError = err.message ?: "No se pudo iniciar el lector de códigos."
                    }.getOrNull()
                }
                val cameraController = remember(context, barcodeScanner) {
                    LifecycleCameraController(context).apply {
                        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                        if (barcodeScanner != null) {
                            setEnabledUseCases(
                                CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
                            )
                            setImageAnalysisAnalyzer(
                                mainExecutor,
                                MlKitAnalyzer(
                                    listOf(barcodeScanner),
                                    ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                                    mainExecutor
                                ) { result ->
                                    if (scanStep != ScannerStep.BARCODE_OR_SINGLE || isCapturing) return@MlKitAnalyzer
                                    val barcodes = result.getValue(barcodeScanner)
                                    val firstValue = barcodes?.firstNotNullOfOrNull {
                                        it.rawValue?.trim()?.takeIf { v -> v.isNotBlank() }
                                    }
                                    if (!firstValue.isNullOrBlank() && firstValue != detectedBarcode) {
                                        detectedBarcode = firstValue
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            )
                        } else {
                            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                        }
                    }
                }

                fun capturePhoto(onSuccess: (Bitmap) -> Unit) {
                    if (isCapturing) return
                    isCapturing = true
                    cameraError = null
                    cameraController.takePicture(
                        mainExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bmp = runCatching { imageProxyToRotatedBitmap(image) }.getOrNull()
                                image.close()
                                isCapturing = false
                                if (bmp != null) {
                                    onSuccess(bmp)
                                } else {
                                    cameraError = "No se pudo procesar la foto."
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                isCapturing = false
                                cameraError = exception.message ?: "Error al sacar la foto."
                            }
                        }
                    )
                }

                // Al detectar el código de barras por primera vez, captura automáticamente esa foto como 2ª imagen y pasa al paso de foto frontal
                LaunchedEffect(detectedBarcode, scanStep) {
                    val code = detectedBarcode
                    if (scanStep == ScannerStep.BARCODE_OR_SINGLE &&
                        !code.isNullOrBlank() &&
                        autoCapturedCode != code &&
                        !isCapturing
                    ) {
                        autoCapturedCode = code
                        delay(280)
                        if (scanStep == ScannerStep.BARCODE_OR_SINGLE && !isCapturing) {
                            capturePhoto { bmp ->
                                backBarcodeBitmap?.let { if (!it.isRecycled) it.recycle() }
                                backBarcodeBitmap = bmp
                                scanStep = ScannerStep.FRONT_MAIN_PHOTO
                            }
                        }
                    }
                }

                DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
                    runCatching {
                        cameraController.bindToLifecycle(lifecycleOwner)
                    }.onFailure { err ->
                        cameraError = err.message ?: "No se pudo abrir la cámara."
                    }
                    onDispose {
                        runCatching { cameraController.enableTorch(false) }
                        runCatching { cameraController.unbind() }
                        runCatching { barcodeScanner?.close() }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = cameraController
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top controls
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        val headerText = when {
                            scanStep == ScannerStep.FRONT_MAIN_PHOTO -> "Foto principal (2/2)"
                            debugMode -> "Escanear producto (Debug)"
                            else -> "Escanear producto"
                        }
                        Text(
                            headerText,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                torchEnabled = !torchEnabled
                                cameraController.enableTorch(torchEnabled)
                            },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                contentColor = if (torchEnabled) Color.Yellow else Color.White
                            )
                        ) {
                            Icon(
                                if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = if (torchEnabled) "Apagar linterna" else "Encender linterna"
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar escáner")
                        }
                    }
                }

                // Reticle guide in center
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.8f)
                        .aspectRatio(if (scanStep == ScannerStep.FRONT_MAIN_PHOTO) 1.0f else 1.45f)
                        .border(
                            BorderStroke(
                                width = 2.5.dp,
                                color = when {
                                    scanStep == ScannerStep.FRONT_MAIN_PHOTO -> Color(0xFF60A5FA)
                                    detectedBarcode != null -> Color(0xFF4ADE80)
                                    else -> Color.White.copy(alpha = 0.85f)
                                }
                            ),
                            shape = RoundedCornerShape(18.dp)
                        )
                )

                // Bottom panel
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    if (!cameraError.isNullOrBlank()) {
                        Text(
                            cameraError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (scanStep == ScannerStep.BARCODE_OR_SINGLE) {
                        if (detectedBarcode != null) {
                            Surface(
                                color = Color(0xFF14532D),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Código detectado",
                                            color = Color(0xFFBBF7D0),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Text(
                                            detectedBarcode!!,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        if (isCapturing) "Guardando foto..." else "Listo",
                                        color = Color(0xFFBBF7D0),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        } else {
                            Text(
                                if (debugMode) {
                                    "Debug: Apunta al código (se toma como 2ª foto) o saca foto directa sin código."
                                } else {
                                    "Apunta al código de barras o saca una foto directa del producto."
                                },
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = {
                                capturePhoto { bmp ->
                                    val liveCode = detectedBarcode
                                    if (!liveCode.isNullOrBlank()) {
                                        backBarcodeBitmap?.let { if (!it.isRecycled) it.recycle() }
                                        backBarcodeBitmap = bmp
                                        scanStep = ScannerStep.FRONT_MAIN_PHOTO
                                    } else {
                                        scope.launch {
                                            val codeInPhoto = ProductHybridPipeline.detectBarcodeFromBitmap(bmp)
                                            if (!codeInPhoto.isNullOrBlank()) {
                                                detectedBarcode = codeInPhoto
                                                autoCapturedCode = codeInPhoto
                                                backBarcodeBitmap?.let { if (!it.isRecycled) it.recycle() }
                                                backBarcodeBitmap = bmp
                                                scanStep = ScannerStep.FRONT_MAIN_PHOTO
                                            } else {
                                                deliveredResult = true
                                                onScanComplete(
                                                    ProductScanCaptureResult(
                                                        mainBitmap = bmp,
                                                        extraBitmaps = emptyList(),
                                                        barcode = null
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isCapturing,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .semantics(mergeDescendants = true) {}
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Capturando...")
                            } else {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (detectedBarcode != null) "Continuar con foto del frente"
                                    else "Sacar foto"
                                )
                            }
                        }
                    } else {
                        // Paso 2: Foto del frente como 1ª foto (la del código queda como 2ª foto)
                        Surface(
                            color = Color(0xFF1E3A8A).copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                backBarcodeBitmap?.let { bmp ->
                                    Box {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Segunda foto guardada",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.75f),
                                            shape = RoundedCornerShape(4.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(2.dp)
                                        ) {
                                            Text(
                                                "2ª",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "2ª foto guardada · Código ${detectedBarcode.orEmpty()}",
                                        color = Color(0xFFBFDBFE),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text(
                                        "Ahora fotografía el frente del producto (1ª foto)",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        backBarcodeBitmap?.let { if (!it.isRecycled) it.recycle() }
                                        backBarcodeBitmap = null
                                        detectedBarcode = null
                                        autoCapturedCode = null
                                        scanStep = ScannerStep.BARCODE_OR_SINGLE
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Repetir código",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                capturePhoto { frontBmp ->
                                    val extras = listOfNotNull(backBarcodeBitmap)
                                    deliveredResult = true
                                    onScanComplete(
                                        ProductScanCaptureResult(
                                            mainBitmap = frontBmp,
                                            extraBitmaps = extras,
                                            barcode = detectedBarcode
                                        )
                                    )
                                }
                            },
                            enabled = !isCapturing,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .semantics(mergeDescendants = true) {}
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Capturando...")
                            } else {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Sacar foto principal")
                            }
                        }

                        TextButton(
                            onClick = {
                                val fallbackMain = backBarcodeBitmap
                                deliveredResult = true
                                onScanComplete(
                                    ProductScanCaptureResult(
                                        mainBitmap = fallbackMain,
                                        extraBitmaps = emptyList(),
                                        barcode = detectedBarcode
                                    )
                                )
                            },
                            enabled = !isCapturing
                        ) {
                            Text(
                                "Omitir y usar solo la foto capturada",
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun imageProxyToRotatedBitmap(image: ImageProxy): Bitmap {
    val raw = image.toBitmap()
    val rotation = image.imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    return rotated
}
