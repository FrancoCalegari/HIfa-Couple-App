package com.example.hifa.franco.calegari.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.CycleResponse
import com.example.hifa.franco.calegari.data.model.DashboardResponse
import com.example.hifa.franco.calegari.data.model.MeResponse
import com.example.hifa.franco.calegari.data.model.NotitaDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private val Context.widgetDataStore by preferencesDataStore(name = "hifa_widget_store")

@Serializable
data class WidgetSnapshot(
    val isLoggedIn: Boolean = false,
    val userId: Int = 0,
    val myName: String = "",
    val partnerName: String = "",
    val relationshipStart: String = "",
    val daysTogetherFallback: Int = 0,
    val motto: String = "",
    val streakCount: Int = 0,
    val myNotitaText: String = "",
    val myNotitaUpdatedAt: String = "",
    val myNotitaDrawingFile: String = "",
    val partnerNotitaText: String = "",
    val partnerNotitaUpdatedAt: String = "",
    val partnerNotitaDrawingFile: String = "",
    val cycleNextPeriodStart: String = "",
    val cycleNextPeriodEnd: String = "",
    val cycleOvulationDate: String = "",
    val cycleFertileWindow: String = "",
    val cycleAlgoActive: Boolean = false,
    val cycleRecorded: Int = 0,
    val cycleTodayContraceptive: String = "",
    val cycleTodayFlow: String = "",
    val cycleTodayIntimacy: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
    val revision: Int = 0
)

object WidgetSnapshotHelpers {

    private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}""")

    fun computeDaysTogether(
        relationshipStart: String,
        fallbackDays: Int,
        today: LocalDate = LocalDate.now()
    ): Int {
        val clean = isoDateRegex.find(relationshipStart.trim())?.value
        if (!clean.isNullOrBlank()) {
            val parsed = runCatching { LocalDate.parse(clean) }.getOrNull()
            if (parsed != null) {
                return ChronoUnit.DAYS.between(parsed, today).toInt().coerceAtLeast(0)
            }
        }
        return fallbackDays.coerceAtLeast(0)
    }

    fun formatDaysCount(days: Int): String {
        val fmt = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-AR"))
        return fmt.format(days.coerceAtLeast(0))
    }

    fun computePeriodCountdown(
        nextPeriodStart: String,
        nextPeriodEnd: String,
        today: LocalDate = LocalDate.now()
    ): String {
        val startStr = isoDateRegex.find(nextPeriodStart.trim())?.value ?: return ""
        val startDate = runCatching { LocalDate.parse(startStr) }.getOrNull() ?: return ""
        val endStr = isoDateRegex.find(nextPeriodEnd.trim())?.value
        val endDate = endStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        if (endDate != null && !today.isBefore(startDate) && !today.isAfter(endDate)) {
            val dayInPeriod = ChronoUnit.DAYS.between(startDate, today).toInt() + 1
            return "En período (día $dayInPeriod)"
        }
        val diff = ChronoUnit.DAYS.between(today, startDate).toInt()
        return when {
            diff == 0 -> "Inicia hoy"
            diff == 1 -> "Mañana"
            diff > 1 -> "En $diff días"
            else -> "Hace ${-diff} días"
        }
    }

    fun formatContraceptiveLabel(code: String): String = when (code.trim().lowercase(Locale.ROOT)) {
        "tomado" -> "Tomada ✓"
        "doble", "pastilla_doble", "pastilla doble" -> "Pastilla doble (×2)"
        "olvidado" -> "Olvidada ✕"
        "placebo" -> "Placebo"
        else -> "Sin registro"
    }

    fun formatShortDate(isoDate: String): String {
        val clean = isoDateRegex.find(isoDate.trim())?.value ?: return isoDate.trim()
        val parts = clean.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}" else clean
    }

    fun formatNotitaTimestamp(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length < 16) return trimmed
        val datePart = formatShortDate(trimmed.take(10))
        val timePart = trimmed.substring(11, 16)
        return "$datePart $timePart"
    }
}

object WidgetSnapshotStore {

    val KEY_SNAPSHOT_JSON = stringPreferencesKey("widget_snapshot_json")
    val KEY_GLANCE_REVISION = intPreferencesKey("widget_glance_revision")

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    suspend fun readSnapshot(context: Context): WidgetSnapshot {
        val prefs = context.widgetDataStore.data.first()
        val raw = prefs[KEY_SNAPSHOT_JSON] ?: return WidgetSnapshot()
        return runCatching { json.decodeFromString<WidgetSnapshot>(raw) }.getOrDefault(WidgetSnapshot())
    }

    suspend fun writeSnapshotAndRefreshAll(
        context: Context,
        transform: (WidgetSnapshot) -> WidgetSnapshot
    ): WidgetSnapshot {
        var updated = WidgetSnapshot()
        var encodedSnapshot = ""
        context.widgetDataStore.edit { prefs ->
            val prev = prefs[KEY_SNAPSHOT_JSON]?.let {
                runCatching { json.decodeFromString<WidgetSnapshot>(it) }.getOrNull()
            } ?: WidgetSnapshot()
            val candidate = transform(prev)
            updated = candidate.copy(
                revision = prev.revision + 1,
                lastSyncedAtMillis = System.currentTimeMillis()
            )
            encodedSnapshot = json.encodeToString(WidgetSnapshot.serializer(), updated)
            prefs[KEY_SNAPSHOT_JSON] = encodedSnapshot
        }
        pushGlanceRevisionUpdates(context, updated.revision, encodedSnapshot)
        return updated
    }

    private suspend fun <T : GlanceAppWidget> pushUpdateForWidget(
        manager: GlanceAppWidgetManager,
        context: Context,
        widget: T,
        cls: Class<T>,
        revision: Int,
        encodedSnapshot: String
    ) {
        val ids = runCatching { manager.getGlanceIds(cls) }.getOrDefault(emptyList())
        if (ids.isEmpty()) return
        for (glanceId in ids) {
            runCatching {
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[KEY_GLANCE_REVISION] = revision
                    prefs[KEY_SNAPSHOT_JSON] = encodedSnapshot
                }
            }
        }
        runCatching { widget.updateAll(context) }
    }

    suspend fun pushGlanceRevisionUpdates(
        context: Context,
        revision: Int,
        encodedSnapshot: String
    ) {
        val manager = GlanceAppWidgetManager(context)
        pushUpdateForWidget(
            manager,
            context,
            NotitasGlanceWidget(),
            NotitasGlanceWidget::class.java,
            revision,
            encodedSnapshot
        )
        pushUpdateForWidget(
            manager,
            context,
            DaysTogetherGlanceWidget(),
            DaysTogetherGlanceWidget::class.java,
            revision,
            encodedSnapshot
        )
        pushUpdateForWidget(
            manager,
            context,
            CycleGlanceWidget(),
            CycleGlanceWidget::class.java,
            revision,
            encodedSnapshot
        )
    }

    fun decodeSnapshotJson(raw: String?): WidgetSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<WidgetSnapshot>(raw) }.getOrNull()
    }

    suspend fun applyMe(context: Context, me: MeResponse) {
        writeSnapshotAndRefreshAll(context) { prev ->
            prev.copy(
                isLoggedIn = true,
                userId = me.user.id,
                myName = me.user.first_name.ifBlank { prev.myName },
                partnerName = me.partner?.first_name?.ifBlank { prev.partnerName } ?: prev.partnerName,
                relationshipStart = me.couple?.relationship_start?.ifBlank { prev.relationshipStart } ?: prev.relationshipStart,
                motto = me.couple?.shared_info?.motto?.ifBlank { prev.motto } ?: prev.motto,
                streakCount = me.couple?.streak_count ?: prev.streakCount
            )
        }
    }

    suspend fun applyDashboard(context: Context, dash: DashboardResponse) {
        writeSnapshotAndRefreshAll(context) { prev ->
            prev.copy(
                isLoggedIn = true,
                myName = dash.me.first_name.ifBlank { prev.myName },
                partnerName = dash.partner.first_name.ifBlank { prev.partnerName },
                relationshipStart = dash.relationship_start.ifBlank { prev.relationshipStart },
                daysTogetherFallback = dash.days_together,
                motto = dash.motto,
                streakCount = dash.streak_count
            )
        }
    }

    suspend fun applyNotitas(
        context: Context,
        notitas: List<NotitaDto>,
        currentUserId: Int,
        authToken: String?
    ) {
        val effectiveUserId = if (currentUserId > 0) currentUserId else readSnapshot(context).userId
        val mine = if (effectiveUserId > 0) {
            notitas.find { it.author_user_id == effectiveUserId }
        } else {
            notitas.firstOrNull()
        }
        val partner = if (effectiveUserId > 0) {
            notitas.find { it.author_user_id != effectiveUserId }
        } else {
            notitas.getOrNull(1)
        }

        val myDrawingFile = if (mine != null && mine.drawing_data_url.isNotBlank()) {
            WidgetBitmapUtils.cacheNotitaDrawing(context, mine.drawing_data_url, "my_notita.webp", authToken)
        } else {
            WidgetBitmapUtils.widgetCacheFile(context, "my_notita.webp").delete()
            ""
        }
        val partnerDrawingFile = if (partner != null && partner.drawing_data_url.isNotBlank()) {
            WidgetBitmapUtils.cacheNotitaDrawing(context, partner.drawing_data_url, "partner_notita.webp", authToken)
        } else {
            WidgetBitmapUtils.widgetCacheFile(context, "partner_notita.webp").delete()
            ""
        }

        writeSnapshotAndRefreshAll(context) { prev ->
            prev.copy(
                isLoggedIn = true,
                userId = if (effectiveUserId > 0) effectiveUserId else prev.userId,
                partnerName = partner?.first_name?.ifBlank { prev.partnerName } ?: prev.partnerName,
                myNotitaText = mine?.text_content?.trim().orEmpty(),
                myNotitaUpdatedAt = mine?.updated_at?.trim().orEmpty(),
                myNotitaDrawingFile = myDrawingFile,
                partnerNotitaText = partner?.text_content?.trim().orEmpty(),
                partnerNotitaUpdatedAt = partner?.updated_at?.trim().orEmpty(),
                partnerNotitaDrawingFile = partnerDrawingFile
            )
        }
    }

    suspend fun applyCycle(context: Context, cycle: CycleResponse) {
        val todayStr = LocalDate.now().toString()
        val todayLog = cycle.todayLog ?: cycle.logs.find { it.date == todayStr }
        writeSnapshotAndRefreshAll(context) { prev ->
            prev.copy(
                isLoggedIn = true,
                cycleNextPeriodStart = cycle.projections.nextPeriodStart,
                cycleNextPeriodEnd = cycle.projections.nextPeriodEnd,
                cycleOvulationDate = cycle.projections.ovulationDate,
                cycleFertileWindow = cycle.projections.fertileWindow,
                cycleAlgoActive = cycle.analysis.algorithmActive,
                cycleRecorded = cycle.analysis.cyclesRecorded,
                cycleTodayContraceptive = todayLog?.contraceptive.orEmpty(),
                cycleTodayFlow = todayLog?.flow ?: "ninguno",
                cycleTodayIntimacy = todayLog?.intimacy == 1
            )
        }
    }

    suspend fun clearOnLogout(context: Context) {
        WidgetBitmapUtils.widgetCacheFile(context, "my_notita.webp").delete()
        WidgetBitmapUtils.widgetCacheFile(context, "partner_notita.webp").delete()
        writeSnapshotAndRefreshAll(context) {
            WidgetSnapshot(isLoggedIn = false)
        }
    }

    suspend fun hasAnyActiveWidget(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return runCatching { manager.getGlanceIds(NotitasGlanceWidget::class.java).isNotEmpty() }.getOrDefault(false) ||
            runCatching { manager.getGlanceIds(DaysTogetherGlanceWidget::class.java).isNotEmpty() }.getOrDefault(false) ||
            runCatching { manager.getGlanceIds(CycleGlanceWidget::class.java).isNotEmpty() }.getOrDefault(false)
    }

    suspend fun syncAllFromRepository(
        context: Context,
        repo: HifaRepository,
        authToken: String?
    ): Boolean {
        if (!repo.hasToken()) {
            clearOnLogout(context)
            return false
        }
        var currentUserId = readSnapshot(context).userId
        when (val meRes = repo.getMe()) {
            is ApiResult.Success -> {
                currentUserId = meRes.data.user.id
                applyMe(context, meRes.data)
            }
            is ApiResult.Error -> {
                if (meRes.code == 401) {
                    clearOnLogout(context)
                    return false
                }
            }
        }
        when (val dashRes = repo.getDashboard()) {
            is ApiResult.Success -> applyDashboard(context, dashRes.data)
            is ApiResult.Error -> Unit
        }
        when (val notitasRes = repo.getNotitas()) {
            is ApiResult.Success -> applyNotitas(context, notitasRes.data.notitas, currentUserId, authToken)
            is ApiResult.Error -> Unit
        }
        val monthStr = LocalDate.now().toString().take(7)
        when (val cycleRes = repo.getCycle(monthStr)) {
            is ApiResult.Success -> applyCycle(context, cycleRes.data)
            is ApiResult.Error -> Unit
        }
        return true
    }
}
