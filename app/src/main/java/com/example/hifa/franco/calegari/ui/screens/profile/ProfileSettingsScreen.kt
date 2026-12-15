package com.example.hifa.franco.calegari.ui.screens.profile

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.BuildConfig
import com.example.hifa.franco.calegari.core.diagnostics.BugReportEmailHelper
import com.example.hifa.franco.calegari.core.diagnostics.HifaDiagnosticLog
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.notifications.NotificationHelper
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncManager
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncState
import com.example.hifa.franco.calegari.core.updater.AppUpdateController
import com.example.hifa.franco.calegari.core.updater.AppUpdateStage
import com.example.hifa.franco.calegari.core.updater.AppUpdateUiState
import com.example.hifa.franco.calegari.data.model.CoupleDto
import com.example.hifa.franco.calegari.data.model.TastesDto
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.HifaAvatar
import com.example.hifa.franco.calegari.ui.components.HifaBadge
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.screens.onboarding.CoupleProfileScreen
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    repo: HifaRepository,
    user: UserDto,
    partner: UserDto?,
    couple: CoupleDto?,
    isBusy: Boolean,
    error: String?,
    statusMessage: String?,
    onClearMessages: () -> Unit,
    onSaveUserSettings: (
        firstName: String,
        lastName: String,
        age: Int,
        email: String,
        theme: String,
        language: String,
        currency: String,
        notificationsEnabled: Boolean,
        newPassword: String,
        avatarUri: Uri?
    ) -> Unit,
    onSaveCoupleProfile: (relationshipStart: String, motto: String, tastes: TastesDto) -> Unit,
    debugMode: Boolean = false,
    onSetDebugMode: (Boolean) -> Unit = {},
    appUpdateController: AppUpdateController? = null,
    chunkedSyncManager: ChunkedSyncManager? = null,
    onOpenBugReport: () -> Unit = {},
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0: Mi Perfil, 1: Gustos Pareja
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateUiState by (appUpdateController?.uiState?.collectAsState()
        ?: remember { mutableStateOf(AppUpdateUiState()) })
    val isOnline by (chunkedSyncManager?.isOnline?.collectAsState()
        ?: remember { mutableStateOf(repo.isOnlineNow()) })
    val syncState by (chunkedSyncManager?.state?.collectAsState()
        ?: remember { mutableStateOf(ChunkedSyncState()) })
    val cacheSummary by (repo.cacheSummaryFlow?.collectAsState()
        ?: remember { mutableStateOf(repo.getCacheSummary()) })

    var firstName by remember(user) { mutableStateOf(user.first_name) }
    var lastName by remember(user) { mutableStateOf(user.last_name) }
    var ageText by remember(user) { mutableStateOf(user.age.toString()) }
    var email by remember(user) { mutableStateOf(user.email) }
    var theme by remember(user) { mutableStateOf(user.theme) }
    var language by remember(user) { mutableStateOf(user.language) }
    var currency by remember(user) { mutableStateOf(user.currency) }
    var notificationsEnabled by remember(user) { mutableStateOf(user.notifications_enabled == 1) }
    var newPassword by remember { mutableStateOf("") }
    var pickedAvatar by remember { mutableStateOf<Uri?>(null) }
    var serverStatus by remember { mutableStateOf<String?>(null) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }
    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.canPostNotifications(context)) }
    val recentErrorCount = remember(syncState.syncRevision) { HifaDiagnosticLog.errorCount() }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedAvatar = uri }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted && NotificationHelper.canPostNotifications(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Perfil y Ajustes", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenBugReport) {
                        Icon(Icons.Rounded.BugReport, contentDescription = "Reportar un error o sugerir mejora")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Cerrar sesión")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Mi Cuenta") }
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("Pareja y Gustos") }
            }

            if (subTab == 1) {
                CoupleProfileScreen(
                    user = user,
                    partner = partner,
                    couple = couple,
                    isBusy = isBusy,
                    error = error,
                    statusMessage = statusMessage,
                    onClearMessages = onClearMessages,
                    onRefresh = onRefresh,
                    onSave = onSaveCoupleProfile,
                    isStandaloneOnboarding = false
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    HifaErrorBanner(message = error, onDismiss = onClearMessages)
                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(statusMessage, modifier = Modifier.padding(12.dp))
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            HifaAvatar(
                                avatarUrl = pickedAvatar?.toString() ?: user.avatar_url,
                                name = "${user.first_name} ${user.last_name}",
                                size = 60.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${user.first_name} ${user.last_name}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (partner != null) {
                                    Spacer(Modifier.height(4.dp))
                                    HifaBadge(text = "Pareja: ${partner.first_name}")
                                }
                            }
                            OutlinedButton(onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Preferencias", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Apellido") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = ageText,
                                    onValueChange = { ageText = it.filter { c -> c.isDigit() } },
                                    label = { Text("Edad") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Correo") }, singleLine = true, modifier = Modifier.weight(2f))
                            }

                            Text("Tema", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { (k, lbl) ->
                                    FilterChip(selected = theme == k, onClick = { theme = k }, label = { Text(lbl) })
                                }
                            }

                            Text("Moneda", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("ARS", "USD", "EUR").forEach { c ->
                                    FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
                                }
                            }

                            Text("Idioma", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("es" to "Español", "en" to "English").forEach { (l, lbl) ->
                                    FilterChip(selected = language == l, onClick = { language = l }, label = { Text(lbl) })
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Notificaciones de pareja y agenda")
                                    if (notificationsEnabled && !hasNotifPerm) {
                                        Text(
                                            "Permiso del sistema pendiente para mostrar avisos",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = { enabled ->
                                        notificationsEnabled = enabled
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasNotificationPermission(context)) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            }
                            if (notificationsEnabled && !hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                OutlinedButton(
                                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Permitir notificaciones en Android")
                                }
                            }

                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it },
                                label = { Text("Nueva contraseña (opcional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    onSaveUserSettings(
                                        firstName,
                                        lastName,
                                        ageText.toIntOrNull() ?: user.age,
                                        email,
                                        theme,
                                        language,
                                        currency,
                                        notificationsEnabled,
                                        newPassword,
                                        pickedAvatar
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Guardar Preferencias")
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Caché Offline y Sincronización",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                HifaBadge(text = if (isOnline) "En línea" else "Sin conexión")
                            }

                            val cacheKb = (cacheSummary.totalBytes / 1024L).coerceAtLeast(0L)
                            val lastSyncLabel = remember(syncState.lastSuccessfulSyncAtMs, cacheSummary.lastSavedAtEpochMs) {
                                val ts = syncState.lastSuccessfulSyncAtMs ?: cacheSummary.lastSavedAtEpochMs
                                ts?.let { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(it)) }
                                    ?: "Sin datos guardados todavía"
                            }
                            Text(
                                "Datos guardados: ${cacheSummary.entryCount} módulos ($cacheKb KB) · Última actualización: $lastSyncLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Orden de carga: 1° Economía y Productos · 2° Inicio y Agenda · 3° Resto. Se actualiza automáticamente al volver internet.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (syncState.isSyncing) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        "Sincronizando: ${syncState.currentChunk?.label ?: "datos"}...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            cacheNotice?.let { msg ->
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        if (!isOnline) {
                                            cacheNotice = "Sin internet ahora. Se sincronizará automáticamente al reconectar."
                                        } else {
                                            cacheNotice = "Actualizando por prioridad (Economía y Productos primero)..."
                                            chunkedSyncManager?.triggerPrioritySync("Sincronización manual")
                                        }
                                    },
                                    enabled = !syncState.isSyncing && chunkedSyncManager != null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sincronizar")
                                }
                                OutlinedButton(
                                    onClick = {
                                        repo.clearOfflineCache()
                                        cacheNotice = "Caché local limpiada."
                                    },
                                    enabled = cacheSummary.entryCount > 0,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Limpiar caché")
                                }
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Bug Report y Feedback",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (recentErrorCount > 0) {
                                    HifaBadge(text = "$recentErrorCount error(es)")
                                }
                            }
                            Text(
                                "¿Encontraste un fallo o tienes una idea de mejora? Envía un correo directo a ${BugReportEmailHelper.BUG_REPORT_EMAIL} con tu app de correo y el diagnóstico técnico opcional.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = onOpenBugReport,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Reportar error o sugerir mejora")
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                            Text("Aplicación y Sesión", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Modo debug", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Muestra información técnica del escáner y la conexión",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = debugMode,
                                    onCheckedChange = onSetDebugMode
                                )
                            }

                            if (debugMode) {
                                HorizontalDivider()
                                Text(
                                    "API: ${BuildConfig.API_BASE_URL}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (serverStatus != null) {
                                    Text(
                                        serverStatus!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }

                            Text(
                                "Versión instalada: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (appUpdateController != null) {
                                val isCheckingUpdate = updateUiState.stage == AppUpdateStage.CHECKING
                                val foundUpdate = updateUiState.availableUpdate
                                OutlinedButton(
                                    onClick = {
                                        appUpdateController.checkForUpdates(
                                            manual = foundUpdate == null,
                                            forceDialog = true
                                        )
                                    },
                                    enabled = !isCheckingUpdate,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isCheckingUpdate) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            isCheckingUpdate -> "Buscando actualizaciones..."
                                            foundUpdate != null -> "Actualizar a ${foundUpdate.tagName}"
                                            else -> "Buscar actualizaciones"
                                        }
                                    )
                                }

                                updateUiState.statusMessage?.let { msg ->
                                    Text(
                                        msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                updateUiState.errorMessage?.let { err ->
                                    Text(
                                        err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (debugMode) {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            serverStatus = when (val res = repo.getMobileManifest()) {
                                                is ApiResult.Success -> {
                                                    val latest = res.data.latest_android_version?.takeIf { it.isNotBlank() }
                                                    if (latest != null) {
                                                        "Conectado ✓ (Schema v${res.data.schemaVersion} · Última: v$latest)"
                                                    } else {
                                                        "Conectado ✓ (Schema v${res.data.schemaVersion})"
                                                    }
                                                }
                                                is ApiResult.Error -> "Error: ${res.message}"
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.CloudDone, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Probar API")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onLogout,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cerrar Sesión")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}
