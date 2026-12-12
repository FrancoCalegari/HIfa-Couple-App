package com.example.hifa.franco.calegari.core.notifications

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.hifa.franco.calegari.data.model.CalendarEventDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class CalendarReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val eventId = inputData.getInt(KEY_EVENT_ID, 0)
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val body = inputData.getString(KEY_BODY).orEmpty()
        if (title.isBlank()) return Result.success()

        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_CALENDAR,
            notificationId = 20_000 + eventId,
            title = title,
            body = body
        )
        return Result.success()
    }

    companion object {
        const val KEY_EVENT_ID = "event_id"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
    }
}

object CalendarReminderScheduler {
    private const val TAG_REMINDERS = "hifa_calendar_reminders"

    fun syncEvents(
        context: Context,
        events: List<CalendarEventDto>,
        notificationsEnabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val wm = WorkManager.getInstance(context)
        wm.cancelAllWorkByTag(TAG_REMINDERS)

        if (!notificationsEnabled) return

        events.forEach { ev ->
            val triggerMillis = computeReminderTriggerMillis(
                startDatetime = ev.start_datetime,
                offsetValue = ev.remind_offset_value,
                offsetUnit = ev.remind_offset_unit
            ) ?: return@forEach

            val delayMillis = triggerMillis - nowMillis
            if (delayMillis > 0L) {
                val timeDisplay = ev.start_datetime.replace("T", " ")
                val body = buildString {
                    append("Empieza: ")
                    append(timeDisplay)
                    if (ev.description.isNotBlank()) {
                        append(" · ")
                        append(ev.description)
                    }
                }
                val req = OneTimeWorkRequestBuilder<CalendarReminderWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .addTag(TAG_REMINDERS)
                    .setInputData(
                        workDataOf(
                            CalendarReminderWorker.KEY_EVENT_ID to ev.id,
                            CalendarReminderWorker.KEY_TITLE to "Recordatorio: ${ev.title}",
                            CalendarReminderWorker.KEY_BODY to body
                        )
                    )
                    .build()
                wm.enqueue(req)
            }
        }
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG_REMINDERS)
    }

    internal fun computeReminderTriggerMillis(
        startDatetime: String,
        offsetValue: Int,
        offsetUnit: String
    ): Long? {
        val parsed = parseLocalDateTime(startDatetime) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = parsed
        }
        val safeOffset = offsetValue.coerceAtLeast(0)
        when (offsetUnit.lowercase(Locale.US)) {
            "minutes" -> cal.add(Calendar.MINUTE, -safeOffset)
            "hours" -> cal.add(Calendar.HOUR_OF_DAY, -safeOffset)
            "days" -> cal.add(Calendar.DAY_OF_YEAR, -safeOffset)
            "weeks" -> cal.add(Calendar.WEEK_OF_YEAR, -safeOffset)
            "months" -> cal.add(Calendar.MONTH, -safeOffset)
            else -> cal.add(Calendar.MINUTE, -safeOffset)
        }
        return cal.timeInMillis
    }

    private fun parseLocalDateTime(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val normalized = trimmed.replace(" ", "T")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                }
                return sdf.parse(normalized)?.time
            }
        }
        return null
    }
}
