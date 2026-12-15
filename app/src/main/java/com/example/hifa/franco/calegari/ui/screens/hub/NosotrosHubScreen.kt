package com.example.hifa.franco.calegari.ui.screens.hub

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.HifaShortcutRouter
import com.example.hifa.franco.calegari.R
import com.example.hifa.franco.calegari.ui.theme.*
import com.example.hifa.franco.calegari.widget.CycleWidgetReceiver
import com.example.hifa.franco.calegari.widget.DaysTogetherWidgetReceiver
import com.example.hifa.franco.calegari.widget.NotitasWidgetReceiver

data class HubToolItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color
)

private val hubTools = listOf(
    HubToolItem("daily", "Pregunta del Día", "Racha diaria y recuerdos", Icons.Rounded.LocalFireDepartment, HifaDanger),
    HubToolItem("notitas", "Notitas y Notas", "Dibujo en vivo y notas", Icons.Rounded.Draw, HifaBrandLight),
    HubToolItem("plans", "Planes y Citas", "IA, azar y journaling", Icons.Rounded.AutoAwesome, HifaWarning),
    HubToolItem("roulettes", "Ruletas", "Gira y decide juntos", Icons.Rounded.Casino, HifaLogoTeal),
    HubToolItem("kamasutra", "Juegos+", "Dados 3D, poses y colección", Icons.Rounded.Whatshot, HifaBrandLight),
    HubToolItem("cravings", "Antojos", "Lista y sugerencias", Icons.Rounded.CardGiftcard, HifaBrandDark),
    HubToolItem("goals", "Metas y Proyectos", "Ahorro, rutina y tiempo", Icons.Rounded.TrackChanges, HifaLogoBlue),
    HubToolItem("capsules", "Cápsula del Tiempo", "Cartas para el futuro", Icons.Rounded.HourglassBottom, HifaLogoTeal),
    HubToolItem("notebooks", "Cuadernos", "Páginas Markdown", Icons.Rounded.MenuBook, HifaLogoBlue),
    HubToolItem("cycle", "Ciclo Menstrual", "Calendario y proyecciones", Icons.Rounded.Spa, HifaBrandLight)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NosotrosHubScreen(
    onOpenTool: (String) -> Unit
) {
    val context = LocalContext.current
    var showPinDialog by remember { mutableStateOf(false) }
    var pinFeedback by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nosotros", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        onClick = {
                            pinFeedback = null
                            showPinDialog = true
                        }
                    ) {
                        Icon(
                            Icons.Rounded.Widgets,
                            contentDescription = "Accesos directos y widgets"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            items(hubTools, key = { it.route }, contentType = { "hub_tool_card" }) { item ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                        .clickable { onOpenTool(item.route) }
                ) {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    ) {
                        Surface(
                            color = item.tint.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(item.icon, contentDescription = null, tint = item.tint)
                            }
                        }
                        Column {
                            Text(item.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        val cycleShort = stringResource(R.string.shortcut_cycle_short)
        val cycleLong = stringResource(R.string.shortcut_cycle_long)
        val notitasShort = stringResource(R.string.shortcut_notitas_short)
        val notitasLong = stringResource(R.string.shortcut_notitas_long)
        val daysShort = stringResource(R.string.shortcut_days_short)
        val daysLong = stringResource(R.string.shortcut_days_long)
        val canPinShortcuts = remember(context) { HifaShortcutRouter.canPinShortcuts(context) }
        val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }
        val canPinWidgets = remember(appWidgetManager) {
            runCatching { appWidgetManager.isRequestPinAppWidgetSupported }.getOrDefault(false)
        }

        fun requestWidgetPin(receiverClass: Class<*>, label: String) {
            val ok = runCatching {
                appWidgetManager.requestPinAppWidget(ComponentName(context, receiverClass), null, null)
            }.getOrDefault(false)
            pinFeedback = if (ok) {
                "Solicitud enviada para fijar el widget \"$label\"."
            } else {
                "Tu launcher no permite fijar widgets desde la app; agrégalo desde la pantalla de inicio."
            }
        }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Accesos directos y Widgets", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "Agregalos directo a tu pantalla de inicio o mantené presionado el ícono de Hifa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    pinFeedback?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text("Accesos directos", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = {
                            val ok = HifaShortcutRouter.requestPinShortcut(
                                context = context,
                                shortcutId = "shortcut_cycle",
                                shortLabel = cycleShort,
                                longLabel = cycleLong,
                                iconRes = R.drawable.ic_shortcut_cycle,
                                route = HifaShortcutRouter.ROUTE_CYCLE
                            )
                            pinFeedback = if (ok) "Acceso directo \"Ciclo\" fijado." else "No se pudo fijar desde este launcher."
                        },
                        enabled = canPinShortcuts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Spa, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Fijar acceso \"Ciclo\"")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = HifaShortcutRouter.requestPinShortcut(
                                context = context,
                                shortcutId = "shortcut_notitas",
                                shortLabel = notitasShort,
                                longLabel = notitasLong,
                                iconRes = R.drawable.ic_shortcut_notitas,
                                route = HifaShortcutRouter.ROUTE_NOTITAS
                            )
                            pinFeedback = if (ok) "Acceso directo \"Notitas\" fijado." else "No se pudo fijar desde este launcher."
                        },
                        enabled = canPinShortcuts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Draw, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Fijar acceso \"Notitas\"")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = HifaShortcutRouter.requestPinShortcut(
                                context = context,
                                shortcutId = "shortcut_days_together",
                                shortLabel = daysShort,
                                longLabel = daysLong,
                                iconRes = R.drawable.ic_shortcut_days,
                                route = HifaShortcutRouter.ROUTE_DASHBOARD
                            )
                            pinFeedback = if (ok) "Acceso directo \"Días juntos\" fijado." else "No se pudo fijar desde este launcher."
                        },
                        enabled = canPinShortcuts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Fijar acceso \"Días juntos\"")
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Widgets de pantalla", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    FilledTonalButton(
                        onClick = { requestWidgetPin(NotitasWidgetReceiver::class.java, "Notitas en Pareja") },
                        enabled = canPinWidgets,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Draw, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Agregar widget Notitas en Pareja")
                    }
                    FilledTonalButton(
                        onClick = { requestWidgetPin(DaysTogetherWidgetReceiver::class.java, "Días Juntos") },
                        enabled = canPinWidgets,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Agregar widget Días Juntos")
                    }
                    FilledTonalButton(
                        onClick = { requestWidgetPin(CycleWidgetReceiver::class.java, "Ciclo Menstrual") },
                        enabled = canPinWidgets,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Spa, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Agregar widget Ciclo Menstrual")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}
