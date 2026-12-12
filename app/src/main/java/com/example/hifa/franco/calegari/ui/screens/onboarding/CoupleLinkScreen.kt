package com.example.hifa.franco.calegari.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.BuildConfig
import com.example.hifa.franco.calegari.data.model.UserDto
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoupleLinkScreen(
    user: UserDto,
    isBusy: Boolean,
    error: String?,
    statusMessage: String?,
    initialPartnerCode: String? = null,
    onClearMessages: () -> Unit,
    onRegenerateCode: () -> Unit,
    onLinkCouple: (String) -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    var partnerCode by remember(initialPartnerCode) { mutableStateOf(initialPartnerCode.orEmpty()) }
    LaunchedEffect(initialPartnerCode) {
        if (!initialPartnerCode.isNullOrBlank() && partnerCode.isBlank()) {
            partnerCode = initialPartnerCode
        }
    }
    var copiedFeedback by remember { mutableStateOf(false) }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val shareLink = "${BuildConfig.WEB_URL.trimEnd('/')}/?pair=${user.pair_code}"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vincular Pareja") },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !isBusy) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Salir")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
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
                    Text(
                        text = statusMessage,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "1. Comparte tu código con tu pareja",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Hola ${user.first_name}, uno de los dos comparte este código y el otro lo ingresa abajo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "TU CÓDIGO ÚNICO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = user.pair_code,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(user.pair_code))
                                copiedFeedback = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedFeedback) "¡Copiado!" else "Copiar Código")
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(shareLink))
                                copiedFeedback = true
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Link")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onRegenerateCode,
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Generar nuevo código")
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "2. Ingresar código de mi pareja",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = partnerCode,
                        onValueChange = { partnerCode = it.uppercase() },
                        label = { Text("Código de tu pareja *") },
                        placeholder = { Text("HIFA-A1B2C3") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onLinkCouple(partnerCode) },
                        enabled = !isBusy && partnerCode.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Vincularnos ahora", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
