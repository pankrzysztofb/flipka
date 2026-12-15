package pl.pankrzysztofb.flipka.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pl.pankrzysztofb.flipka.data.FlipkaRepository
import pl.pankrzysztofb.flipka.domain.SrsEngine
import java.time.LocalTime

class DailyCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = FlipkaRepository(applicationContext)
        val prefs = repo.getPreferences()
        if (!prefs.notificationsEnabled) {
            FlipkaNotificationManager.cancelReminder(applicationContext)
            return Result.success()
        }

        val nowTime = LocalTime.now()
        val reminderTime = LocalTime.of(
            prefs.reminderHour.coerceIn(0, 23),
            prefs.reminderMinute.coerceIn(0, 59)
        )
        val todayKey = SrsEngine.localDateKey()
        val alreadyAlertedToday = FlipkaNotificationManager.getLastAlertDate(applicationContext) == todayKey
        val alreadyPosted = FlipkaNotificationManager.isReminderCurrentlyPosted(applicationContext)

        // Ensure alarm stays scheduled even after OEM restrictions
        ReminderScheduler.scheduleNextDailyAlarm(
            applicationContext,
            prefs.reminderHour,
            prefs.reminderMinute
        )

        if (!nowTime.isBefore(reminderTime)) {
            val shouldAlert = !alreadyAlertedToday
            FlipkaNotificationManager.syncDueNotification(
                context = applicationContext,
                repository = repo,
                alertUser = shouldAlert
            )
        } else if (alreadyPosted) {
            // Keep existing notification count fresh (e.g. after midnight rollover) without buzzing early
            FlipkaNotificationManager.syncDueNotification(
                context = applicationContext,
                repository = repo,
                alertUser = false
            )
        }

        return Result.success()
    }
}
