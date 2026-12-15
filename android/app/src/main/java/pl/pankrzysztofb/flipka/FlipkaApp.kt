package pl.pankrzysztofb.flipka

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pl.pankrzysztofb.flipka.data.FlipkaRepository
import pl.pankrzysztofb.flipka.notifications.FlipkaNotificationManager
import pl.pankrzysztofb.flipka.notifications.ReminderScheduler

class FlipkaApp : Application() {

    lateinit var repository: FlipkaRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        repository = FlipkaRepository(this)
        FlipkaNotificationManager.ensureChannel(this)
        appScope.launch {
            val prefs = repository.getPreferences()
            ReminderScheduler.rescheduleAll(this@FlipkaApp, prefs)
        }
    }
}
