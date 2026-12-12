package com.example.hifa.franco.calegari.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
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

class NotitasWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NotitasGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncScheduler.schedulePeriodic(context)
    }
}

class NotitasGlanceWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_BUCKETS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialSnapshot = WidgetSnapshotStore.readSnapshot(context)
        var cachedRevision = -1
        var cachedPartnerBitmap: Bitmap? = null
        var cachedMyBitmap: Bitmap? = null

        fun ensureBitmaps(snapshot: WidgetSnapshot) {
            if (cachedRevision == snapshot.revision) return
            cachedRevision = snapshot.revision
            val distinctCount = listOf(
                snapshot.partnerNotitaDrawingFile,
                snapshot.myNotitaDrawingFile
            ).count { it.isNotBlank() }.coerceAtLeast(1)

            cachedPartnerBitmap = snapshot.partnerNotitaDrawingFile
                .takeIf { it.isNotBlank() }
                ?.let { fileName ->
                    WidgetBitmapUtils.decodeDownsampledWidgetBitmap(
                        context = context,
                        sourceFile = WidgetBitmapUtils.widgetCacheFile(context, fileName),
                        distinctImageCount = distinctCount,
                        maxWidthDp = 180,
                        maxHeightDp = 96,
                        config = Bitmap.Config.RGB_565
                    )
                }

            cachedMyBitmap = snapshot.myNotitaDrawingFile
                .takeIf { it.isNotBlank() }
                ?.let { fileName ->
                    WidgetBitmapUtils.decodeDownsampledWidgetBitmap(
                        context = context,
                        sourceFile = WidgetBitmapUtils.widgetCacheFile(context, fileName),
                        distinctImageCount = distinctCount,
                        maxWidthDp = 180,
                        maxHeightDp = 96,
                        config = Bitmap.Config.RGB_565
                    )
                }
        }

        ensureBitmaps(initialSnapshot)

        provideContent {
            val prefs = currentState<Preferences>()
            val snapshot = WidgetSnapshotStore.decodeSnapshotJson(
                prefs[WidgetSnapshotStore.KEY_SNAPSHOT_JSON]
            ) ?: initialSnapshot
            ensureBitmaps(snapshot)

            val size = LocalSize.current
            val useTwoColumns = size.width >= 260.dp && size.height < 210.dp
            val openNotitasAction = actionStartActivity(
                HifaShortcutRouter.createOpenRouteIntent(context, HifaShortcutRouter.ROUTE_NOTITAS)
            )

            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .cornerRadius(20.dp)
                        .clickable(openNotitasAction)
                        .padding(12.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Notitas en Pareja",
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
                                .size(28.dp)
                                .cornerRadius(14.dp)
                                .background(ColorProvider(HifaBrandLight, HifaBrandDark))
                                .clickable(actionRunCallback<RefreshWidgetsAction>())
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_refresh),
                                contentDescription = "Actualizar notitas",
                                modifier = GlanceModifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(8.dp))

                    if (!snapshot.isLoggedIn) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .background(GlanceTheme.colors.surfaceVariant)
                                .cornerRadius(14.dp)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Iniciá sesión en Hifa para ver sus notitas.",
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            )
                        }
                    } else if (useTwoColumns) {
                        Row(
                            modifier = GlanceModifier.fillMaxSize()
                        ) {
                            NotitaPanel(
                                badgeText = "Recibida",
                                authorName = snapshot.partnerName.ifBlank { "Pareja" },
                                messageText = snapshot.partnerNotitaText,
                                updatedAt = snapshot.partnerNotitaUpdatedAt,
                                bitmap = cachedPartnerBitmap,
                                accentColor = ColorProvider(HifaBrandLight, HifaBrandDark),
                                emptyText = "Sin notita recibida aún",
                                modifier = GlanceModifier.defaultWeight().fillMaxSize()
                            )
                            Spacer(modifier = GlanceModifier.width(8.dp))
                            NotitaPanel(
                                badgeText = "Enviada",
                                authorName = snapshot.myName.ifBlank { "Tú" },
                                messageText = snapshot.myNotitaText,
                                updatedAt = snapshot.myNotitaUpdatedAt,
                                bitmap = cachedMyBitmap,
                                accentColor = ColorProvider(HifaLogoTeal, HifaLogoTeal),
                                emptyText = "No enviaste notita aún",
                                modifier = GlanceModifier.defaultWeight().fillMaxSize()
                            )
                        }
                    } else {
                        Column(
                            modifier = GlanceModifier.fillMaxSize()
                        ) {
                            NotitaPanel(
                                badgeText = "Recibida",
                                authorName = snapshot.partnerName.ifBlank { "Pareja" },
                                messageText = snapshot.partnerNotitaText,
                                updatedAt = snapshot.partnerNotitaUpdatedAt,
                                bitmap = cachedPartnerBitmap,
                                accentColor = ColorProvider(HifaBrandLight, HifaBrandDark),
                                emptyText = "Sin notita recibida aún",
                                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
                            )
                            Spacer(modifier = GlanceModifier.height(6.dp))
                            NotitaPanel(
                                badgeText = "Enviada",
                                authorName = snapshot.myName.ifBlank { "Tú" },
                                messageText = snapshot.myNotitaText,
                                updatedAt = snapshot.myNotitaUpdatedAt,
                                bitmap = cachedMyBitmap,
                                accentColor = ColorProvider(HifaLogoTeal, HifaLogoTeal),
                                emptyText = "No enviaste notita aún",
                                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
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
            setTextViewText(android.R.id.text1, "Notitas en Pareja · Toca para abrir Hifa")
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    companion object {
        private val RESPONSIVE_BUCKETS = setOf(
            DpSize(180.dp, 140.dp),
            DpSize(270.dp, 150.dp),
            DpSize(270.dp, 230.dp)
        )
    }
}

@Composable
private fun NotitaPanel(
    badgeText: String,
    authorName: String,
    messageText: String,
    updatedAt: String,
    bitmap: Bitmap?,
    accentColor: androidx.glance.unit.ColorProvider,
    emptyText: String,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .background(ColorProvider(Color(0xFFF9EFF3), Color(0xFF282233)))
            .cornerRadius(14.dp)
            .padding(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier.fillMaxWidth()
        ) {
            Text(
                text = "$badgeText · $authorName",
                style = TextStyle(
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            val ts = WidgetSnapshotHelpers.formatNotitaTimestamp(updatedAt)
            if (ts.isNotBlank()) {
                Text(
                    text = ts,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(4.dp))

        if (messageText.isBlank() && bitmap == null) {
            Text(
                text = emptyText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp
                ),
                maxLines = 2
            )
        } else {
            if (messageText.isNotBlank()) {
                Text(
                    text = messageText,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 12.sp
                    ),
                    maxLines = if (bitmap != null) 2 else 3
                )
            }
            if (bitmap != null) {
                Spacer(modifier = GlanceModifier.height(4.dp))
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = "$badgeText de $authorName",
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .background(Color.White)
                        .cornerRadius(8.dp)
                )
            }
        }
    }
}
