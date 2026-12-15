package pl.pankrzysztofb.flipka.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import pl.pankrzysztofb.flipka.data.FlipkaRepository
import java.time.LocalTime

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = FlipkaRepository(context)
                val prefs = repo.getPreferences()
                if (prefs.notificationsEnabled) {
                    FlipkaNotificationManager.syncDueNotification(
                        context = context,
                        repository = repo,
                        alertUser = true
                    )
                    ReminderScheduler.scheduleNextDailyAlarm(
                        context = context,
                        hour = prefs.reminderHour,
                        minute = prefs.reminderMinute
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED
            )
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = FlipkaRepository(context)
                val prefs = repo.getPreferences()
                ReminderScheduler.rescheduleAll(context, prefs)
                if (prefs.notificationsEnabled) {
                    val nowTime = LocalTime.now()
                    val reminderTime = LocalTime.of(
                        prefs.reminderHour.coerceIn(0, 23),
                        prefs.reminderMinute.coerceIn(0, 59)
                    )
                    if (!nowTime.isBefore(reminderTime)) {
                        FlipkaNotificationManager.syncDueNotification(
                            context = context,
                            repository = repo,
                            alertUser = false
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
