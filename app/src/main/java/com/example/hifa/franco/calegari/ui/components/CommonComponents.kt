package com.example.hifa.franco.calegari.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.data.model.MeasureHelper
import com.example.hifa.franco.calegari.ui.theme.HifaBrandLight
import com.example.hifa.franco.calegari.ui.theme.HifaLogoBlue
import com.example.hifa.franco.calegari.ui.theme.HifaLogoTeal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatMoney(amount: Double, currency: String = "ARS"): String {
    val locale = when (currency.uppercase()) {
        "USD" -> Locale.US
        "EUR" -> Locale.GERMANY
        else -> Locale.forLanguageTag("es-AR")
    }
    val nf = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }
    val prefix = when (currency.uppercase()) {
        "USD" -> "US$"
        "EUR" -> "€"
        else -> "$"
    }
    val absStr = nf.format(kotlin.math.abs(amount))
    return if (amount < 0) "-$prefix$absStr" else "$prefix$absStr"
}

fun todayIsoDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun currentMonthIso(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

fun nowIsoDateTime(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).format(Date())

@Composable
fun HifaAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val resolved = MediaResolver.resolveUrl(avatarUrl)
    val isRealImage = !resolved.isNullOrBlank() && !resolved.startsWith("data:image/svg+xml")
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "H" }

    if (isRealImage) {
        AsyncImage(
            model = resolved,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(HifaBrandLight, HifaLogoTeal, HifaLogoBlue)
                    )
                )
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.38f).sp
            )
        }
    }
}

@Composable
fun HifaNetworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val resolved = MediaResolver.resolveUrl(url) ?: return
    AsyncImage(
        model = resolved,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@Composable
fun HifaBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun HifaErrorBanner(
    message: String?,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (message.isNullOrBlank()) return
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                }
            }
        }
    }
}

@Composable
fun HifaLoadingBox(
    label: String = "Cargando...",
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize().padding(24.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cal = Calendar.getInstance()
    if (value.length >= 10) {
        runCatching {
            val parts = value.take(10).split("-")
            cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        }
    }

    fun launchPicker() {
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val formatted = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                onValueChange(formatted)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                launchPicker()
            }
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("YYYY-MM-DD") },
        singleLine = true,
        readOnly = true,
        interactionSource = interactionSource,
        trailingIcon = {
            IconButton(onClick = { launchPicker() }) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = "Elegir fecha")
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun DateTimePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cal = Calendar.getInstance()
    if (value.length >= 16) {
        runCatching {
            val datePart = value.substring(0, 10).split("-")
            val timePart = value.substring(11, 16).split(":")
            cal.set(
                datePart[0].toInt(),
                datePart[1].toInt() - 1,
                datePart[2].toInt(),
                timePart[0].toInt(),
                timePart[1].toInt()
            )
        }
    }

    fun launchPicker() {
        DatePickerDialog(
            context,
            { _, y, m, d ->
                TimePickerDialog(
                    context,
                    { _, h, min ->
                        val formatted = String.format(
                            Locale.US,
                            "%04d-%02d-%02dT%02d:%02d",
                            y, m + 1, d, h, min
                        )
                        onValueChange(formatted)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                launchPicker()
            }
        }
    }

    OutlinedTextField(
        value = value.replace("T", " "),
        onValueChange = {},
        label = { Text(label) },
        placeholder = { Text("YYYY-MM-DD HH:mm") },
        singleLine = true,
        readOnly = true,
        interactionSource = interactionSource,
        trailingIcon = {
            IconButton(onClick = { launchPicker() }) {
                Icon(Icons.Rounded.Schedule, contentDescription = "Elegir fecha y hora")
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Eliminar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun FullscreenImageDialog(
    url: String,
    title: String = "",
    onDismiss: () -> Unit
) {
    val resolved = remember(url) { MediaResolver.resolveUrl(url) }
    if (resolved.isNullOrBlank()) {
        onDismiss()
        return
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                offset + pan
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.2f
                                }
                            }
                        )
                    }
            ) {
                AsyncImage(
                    model = resolved,
                    contentDescription = title.ifBlank { "Imagen" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Cerrar",
                        tint = Color.White
                    )
                }
                if (title.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MeasureInputGroup(
    valueText: String,
    onValueChange: (String) -> Unit,
    unit: String,
    onUnitChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    valueLabel: String = "Contenido neto",
    valuePlaceholder: String = "Ej: 500, 1.5",
    unitLabel: String = "Unidad"
) {
    var expanded by remember { mutableStateOf(false) }
    val normalizedCurrent = MeasureHelper.normalizeMeasureUnit(unit)

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = valueText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
                onValueChange(filtered)
            },
            label = { Text(valueLabel) },
            placeholder = { Text(valuePlaceholder) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1.15f)
        )

        Box(modifier = Modifier.weight(0.95f)) {
            OutlinedTextField(
                value = if (normalizedCurrent.isBlank()) "—" else normalizedCurrent,
                onValueChange = {},
                readOnly = true,
                label = { Text(unitLabel) },
                trailingIcon = {
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = "Seleccionar unidad"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { expanded = true }
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                MeasureHelper.UNIT_OPTIONS.forEach { (optValue, optLabel) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                optLabel,
                                fontWeight = if (optValue == normalizedCurrent) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            expanded = false
                            onUnitChange(optValue)
                        }
                    )
                }
            }
        }
    }
}
