package com.caudal.emmanuelmx.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.caudal.emmanuelmx.MainActivity
import com.caudal.emmanuelmx.R
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager job evaluating smart finance reminders locally and posting
 * privacy-safe notifications across user-configurable Android notification channels.
 */
class FinanceReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = NotificationStore(applicationContext)
        val prefs = store.getPreferences()
        if (!prefs.masterEnabled) return Result.success()

        val snapshot = store.loadSnapshot() ?: return Result.success()
        NotificationHelper.ensureChannels(applicationContext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val alerts = NotificationStore.evaluateReminders(snapshot, prefs)
        val notifier = NotificationManagerCompat.from(applicationContext)
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alerts.forEach { alert ->
            val notification = NotificationCompat.Builder(applicationContext, alert.channel.channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(alert.title)
                .setContentText(alert.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(
                    if (snapshot.hideBalances || snapshot.flagSecureEnabled) {
                        NotificationCompat.VISIBILITY_PRIVATE
                    } else {
                        NotificationCompat.VISIBILITY_PUBLIC
                    }
                )
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()
            runCatching { notifier.notify(alert.id, notification) }
        }
        return Result.success()
    }
}

object NotificationHelper {
    private const val WORK_NAME = "caudal_smart_reminders"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                ReminderChannel.DEBTS.channelId,
                context.getString(R.string.notif_channel_debts),
                NotificationManager.IMPORTANCE_HIGH
            ),
            NotificationChannel(
                ReminderChannel.RECURRING.channelId,
                context.getString(R.string.notif_channel_recurring),
                NotificationManager.IMPORTANCE_DEFAULT
            ),
            NotificationChannel(
                ReminderChannel.BUDGETS.channelId,
                context.getString(R.string.notif_channel_budgets),
                NotificationManager.IMPORTANCE_DEFAULT
            ),
            NotificationChannel(
                ReminderChannel.GOALS.channelId,
                context.getString(R.string.notif_channel_goals),
                NotificationManager.IMPORTANCE_LOW
            ),
            NotificationChannel(
                ReminderChannel.SAFE_DAY.channelId,
                context.getString(R.string.notif_channel_safe_day),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        mgr.createNotificationChannels(channels)
    }

    fun schedulePeriodicReminders(context: Context) {
        ensureChannels(context)
        val request = PeriodicWorkRequestBuilder<FinanceReminderWorker>(6, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelReminders(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
