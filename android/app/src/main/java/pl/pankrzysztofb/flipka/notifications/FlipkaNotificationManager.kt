package pl.pankrzysztofb.flipka.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import pl.pankrzysztofb.flipka.MainActivity
import pl.pankrzysztofb.flipka.R
import pl.pankrzysztofb.flipka.data.FlipkaRepository
import pl.pankrzysztofb.flipka.domain.SrsEngine

object FlipkaNotificationManager {

    const val CHANNEL_ID = "flipka_daily_due"
    const val REMINDER_NOTIFICATION_ID = 1001
    const val TEST_NOTIFICATION_ID = 1002
    const val EXTRA_OPEN_DECK_ID = "extra_open_deck_id"

    private const val PREFS_STATE_NAME = "flipka_notif_meta"
    private const val KEY_LAST_ALERT_DATE = "last_alert_date"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Przypomnienia o fiszkach",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Utrzymuje powiadomienie i kropkę na ikonie Flipki, dopóki pozostają fiszki do nauki na dziś."
            setShowBadge(true)
            enableLights(true)
            lightColor = Color.parseColor("#EAB308")
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isReminderCurrentlyPosted(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return runCatching {
            manager.activeNotifications.any { it.id == REMINDER_NOTIFICATION_ID }
        }.getOrDefault(false)
    }

    fun getLastAlertDate(context: Context): String? {
        return context.getSharedPreferences(PREFS_STATE_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_ALERT_DATE, null)
    }

    private fun setLastAlertDate(context: Context, dateKey: String) {
        context.getSharedPreferences(PREFS_STATE_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_ALERT_DATE, dateKey)
            .apply()
    }

    fun cancelReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(REMINDER_NOTIFICATION_ID)
    }

    /**
     * Synchronizes the persistent due-cards notification with current SRS state.
     * - Automatically cancels the notification (and clears launcher dot) when totalDue == 0.
     * - Posts or quietly updates the notification when totalDue > 0.
     * Returns the current totalDue count.
     */
    suspend fun syncDueNotification(
        context: Context,
        repository: FlipkaRepository,
        alertUser: Boolean = false,
        showTestIfZero: Boolean = false
    ): Int {
        ensureChannel(context)
        val prefs = repository.getPreferences()

        if (!prefs.notificationsEnabled || !hasNotificationPermission(context)) {
            cancelReminder(context)
            return 0
        }

        val summary = repository.computeDueNotificationSummary()
        val totalDue = summary.totalDue

        if (totalDue <= 0) {
            cancelReminder(context)
            if (showTestIfZero) {
                postAllDoneTestNotification(context)
            }
            return 0
        }

        val dueDecks = summary.deckItems.filter { it.dueCount > 0 }
        val singleDeckId = if (dueDecks.size == 1) dueDecks.first().deckId else null

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (singleDeckId != null) {
                putExtra(EXTRA_OPEN_DECK_ID, singleDeckId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Flipka — ${SrsEngine.pluralPl(totalDue, "fiszka", "fiszki", "fiszek")} na dziś"
        val shortText = when (dueDecks.size) {
            1 -> {
                val item = dueDecks.first()
                "${item.emoji} ${item.title} — kliknij, aby rozpocząć naukę"
            }
            else -> {
                dueDecks.take(3).joinToString(" • ") { "${it.emoji} ${it.title}: ${it.dueCount}" }
            }
        }

        val bigText = dueDecks.joinToString("\n") { item ->
            "${item.emoji} ${item.title}: ${SrsEngine.pluralPl(item.dueCount, "fiszka", "fiszki", "fiszek")} na dziś"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_flipka)
            .setColor(Color.parseColor("#EAB308"))
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentPendingIntent)
            .setNumber(totalDue)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(prefs.stickyNotification)
            .setOnlyAlertOnce(!alertUser)
            .setSilent(!alertUser)
            .addAction(
                R.drawable.ic_stat_flipka,
                "Ucz się teraz",
                contentPendingIntent
            )

        if (hasNotificationPermission(context)) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(REMINDER_NOTIFICATION_ID, builder.build())
            if (alertUser) {
                setLastAlertDate(context, SrsEngine.localDateKey())
            }
        }
        return totalDue
    }

    private fun postAllDoneTestNotification(context: Context) {
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            2002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_flipka)
            .setColor(Color.parseColor("#10B981"))
            .setContentTitle("Flipka — powiadomienia działają ✓")
            .setContentText("Nie masz teraz żadnych fiszek do nauki na dziś. Przypomnienie pojawi się, gdy wrócą powtórki.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
    }
}
