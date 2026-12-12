package com.example.hifa.franco.calegari.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.hifa.franco.calegari.HifaShortcutRouter
import com.example.hifa.franco.calegari.R
import com.example.hifa.franco.calegari.ui.theme.HifaBrandDark
import com.example.hifa.franco.calegari.ui.theme.HifaBrandLight
import com.example.hifa.franco.calegari.ui.theme.HifaLogoTeal

class CycleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CycleGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncScheduler.schedulePeriodic(context)
    }
}

class CycleGlanceWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialSnapshot = WidgetSnapshotStore.readSnapshot(context)

        provideContent {
            val prefs = currentState<Preferences>()
            val snapshot = WidgetSnapshotStore.decodeSnapshotJson(
                prefs[WidgetSnapshotStore.KEY_SNAPSHOT_JSON]
            ) ?: initialSnapshot
            val size = LocalSize.current
            val isWide = size.width >= 210.dp
            val openCycleAction = actionStartActivity(
                HifaShortcutRouter.createOpenRouteIntent(context, HifaShortcutRouter.ROUTE_CYCLE)
            )

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(Color(0xFFFDF5F9), Color(0xFF1F1926)))
                        .cornerRadius(20.dp)
                        .clickable(openCycleAction)
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ciclo Menstrual",
                            style = TextStyle(
                                color = ColorProvider(HifaBrandLight, HifaBrandDark),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = GlanceModifier
                                .size(24.dp)
                                .cornerRadius(12.dp)
                                .background(ColorProvider(HifaBrandLight, HifaBrandDark))
                                .clickable(actionRunCallback<RefreshWidgetsAction>())
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_refresh),
                                contentDescription = "Actualizar ciclo",
                                modifier = GlanceModifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    if (!snapshot.isLoggedIn) {
                        Text(
                            text = "Iniciá sesión en Hifa para ver tu ciclo.",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        )
                    } else {
                        val countdown = WidgetSnapshotHelpers.computePeriodCountdown(
                            snapshot.cycleNextPeriodStart,
                            snapshot.cycleNextPeriodEnd
                        )
                        Text(
                            text = countdown.ifBlank { "Sin proyecciones aún" },
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isWide) 18.sp else 16.sp
                            ),
                            maxLines = 1
                        )

                        if (snapshot.cycleNextPeriodStart.isNotBlank()) {
                            Text(
                                text = "Próx. período: ${WidgetSnapshotHelpers.formatShortDate(snapshot.cycleNextPeriodStart)}",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1
                            )
                        }

                        if (snapshot.cycleOvulationDate.isNotBlank()) {
                            Text(
                                text = "Ovulación: ${WidgetSnapshotHelpers.formatShortDate(snapshot.cycleOvulationDate)}",
                                style = TextStyle(
                                    color = ColorProvider(HifaLogoTeal, HifaLogoTeal),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = GlanceModifier.height(4.dp))

                        val todayParts = buildList {
                            val pill = WidgetSnapshotHelpers.formatContraceptiveLabel(snapshot.cycleTodayContraceptive)
                            if (pill != "Sin registro") add("Hoy: $pill")
                            if (snapshot.cycleTodayFlow.isNotBlank() && snapshot.cycleTodayFlow != "ninguno") {
                                add("Flujo ${snapshot.cycleTodayFlow}")
                            }
                            if (snapshot.cycleTodayIntimacy) add("🔥")
                        }
                        val statusFooter = if (todayParts.isNotEmpty()) {
                            todayParts.joinToString(" · ")
                        } else if (!snapshot.cycleAlgoActive) {
                            "Calibración ${snapshot.cycleRecorded}/3 ciclos · Toca para registrar"
                        } else {
                            "Toca para registrar el día"
                        }

                        Text(
                            text = statusFooter,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 11.sp
                            ),
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Ciclo Menstrual · Toca para abrir Hifa")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(140.dp, 120.dp),
            DpSize(240.dp, 120.dp),
            DpSize(250.dp, 160.dp)
        )
    }
}
