package pl.pankrzysztofb.flipka.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import pl.pankrzysztofb.flipka.data.model.AppPreferences
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    const val ACTION_DAILY_REMINDER = "io.github.pankrzysztofb.flipka.ACTION_DAILY_REMINDER"
    private const val ALARM_REQUEST_CODE = 3001
    private const val PERIODIC_WORK_NAME = "flipka_due_safety_check"

    fun rescheduleAll(context: Context, prefs: AppPreferences) {
        if (!prefs.notificationsEnabled) {
            cancelDailyAlarm(context)
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
            FlipkaNotificationManager.cancelReminder(context)
            return
        }

        scheduleNextDailyAlarm(context, prefs.reminderHour, prefs.reminderMinute)
        ensurePeriodicSafetyWorker(context)
    }

    fun scheduleNextDailyAlarm(context: Context, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_DAILY_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val now = ZonedDateTime.now()
        var nextTrigger = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)

        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }

        val triggerAtMillis = nextTrigger.toInstant().toEpochMilli()

        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelDailyAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_DAILY_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun ensurePeriodicSafetyWorker(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(2, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
