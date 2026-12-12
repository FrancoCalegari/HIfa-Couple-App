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

class DaysTogetherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DaysTogetherGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncScheduler.schedulePeriodic(context)
    }
}

class DaysTogetherGlanceWidget : GlanceAppWidget() {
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
            val openDashboardAction = actionStartActivity(
                HifaShortcutRouter.createOpenRouteIntent(context, HifaShortcutRouter.ROUTE_DASHBOARD)
            )

            val days = WidgetSnapshotHelpers.computeDaysTogether(
                relationshipStart = snapshot.relationshipStart,
                fallbackDays = snapshot.daysTogetherFallback
            )
            val daysLabel = WidgetSnapshotHelpers.formatDaysCount(days)

            GlanceTheme {
                Column(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(Color(0xFFFDF2F6), Color(0xFF1F1926)))
                        .cornerRadius(20.dp)
                        .clickable(openDashboardAction)
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.fillMaxWidth()
                    ) {
                        val headerTitle = if (snapshot.isLoggedIn && snapshot.myName.isNotBlank() && snapshot.partnerName.isNotBlank()) {
                            "${snapshot.myName} & ${snapshot.partnerName}"
                        } else {
                            "Días Juntos"
                        }
                        Text(
                            text = headerTitle,
                            style = TextStyle(
                                color = ColorProvider(HifaBrandLight, HifaBrandDark),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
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
                                contentDescription = "Actualizar días juntos",
                                modifier = GlanceModifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    if (!snapshot.isLoggedIn && snapshot.relationshipStart.isBlank()) {
                        Text(
                            text = "Iniciá sesión en Hifa",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        )
                    } else {
                        Text(
                            text = daysLabel,
                            style = TextStyle(
                                color = ColorProvider(HifaBrandLight, HifaBrandDark),
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isWide) 32.sp else 28.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = if (days == 1) "día juntos" else "días juntos",
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            maxLines = 1
                        )

                        if (snapshot.relationshipStart.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            val subText = buildString {
                                append("Desde ${WidgetSnapshotHelpers.formatShortDate(snapshot.relationshipStart)}")
                                if (isWide && snapshot.streakCount > 0) {
                                    append(" · 🔥 ${snapshot.streakCount}")
                                }
                            }
                            Text(
                                text = subText,
                                style = TextStyle(
                                    color = ColorProvider(HifaLogoTeal, HifaLogoTeal),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }

                        if (isWide && snapshot.motto.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = "“${snapshot.motto}”",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }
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
            setTextViewText(android.R.id.text1, "Días Juntos · Toca para abrir Hifa")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(120.dp, 120.dp),
            DpSize(220.dp, 120.dp),
            DpSize(250.dp, 150.dp)
        )
    }
}
