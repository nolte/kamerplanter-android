package io.github.nolte.kamerplanter

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.nolte.kamerplanter.core.notifications.NotificationControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class KamerplanterApplication : Application() {

    @Inject
    lateinit var notifications: NotificationControl

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // For the life of the process: a disconnect has to end the checks and clear the
        // notifications whichever screen it came from, and a refused session comes from none.
        scope.launch { notifications.keepInStep() }
    }
}
