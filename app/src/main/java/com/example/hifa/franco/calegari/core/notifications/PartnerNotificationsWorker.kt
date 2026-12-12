package com.example.hifa.franco.calegari.core.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.hifa.franco.calegari.HifaApp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.widget.WidgetSnapshotStore
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class PartnerNotificationsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HifaApp ?: return Result.success()
        val container = app.container

        if (NotificationHelper.canPostNotifications(applicationContext)) {
            runCatching { container.appUpdateController.checkInBackgroundAndNotify() }
        }

        if (container.tokenStorage.getTokenSync().isNullOrBlank()) {
            return Result.success()
        }
        if (!container.tokenStorage.isNotificationsEnabled()) {
            return Result.success()
        }
        if (!NotificationHelper.canPostNotifications(applicationContext)) {
            return Result.success()
        }

        return when (val res = container.repository.getMe()) {
            is ApiResult.Success -> {
                val me = res.data
                if (me.user.notifications_enabled != 1) {
                    return Result.success()
                }
                val lastNotifiedId = container.tokenStorage.getLastNotifiedId()
                val unread = me.notifications
                    .filter { it.read == 0 && it.id > lastNotifiedId }
                    .sortedBy { it.id }

                if (unread.isNotEmpty()) {
                    unread.takeLast(3).forEach { notif ->
                        NotificationHelper.showNotification(
                            context = applicationContext,
                            channelId = NotificationHelper.CHANNEL_PARTNER,
                            notificationId = 10_000 + notif.id,
                            title = notif.title,
                            body = notif.body
                        )
                    }
                    container.tokenStorage.saveLastNotifiedId(unread.maxOf { it.id })
                    if (WidgetSnapshotStore.hasAnyActiveWidget(applicationContext)) {
                        container.repository.getDashboard()
                        container.repository.getNotitas()
                        container.repository.getCycle(LocalDate.now().toString().take(7))
                    }
                }
                Result.success()
            }
            is ApiResult.Error -> {
                if (res.code == 401 || runAttemptCount >= 2) Result.success() else Result.retry()
            }
        }
    }
}

object PartnerNotificationsScheduler {
    private const val WORK_NAME = "hifa_partner_notifications_poll"

    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<PartnerNotificationsWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
