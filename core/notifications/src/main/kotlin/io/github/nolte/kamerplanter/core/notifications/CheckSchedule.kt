package io.github.nolte.kamerplanter.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** The recurring check, as far as [NotificationControl] has to know it. */
interface CheckSchedule {

    /** Checks now and about every hour. Does nothing where that is already so, unless [afresh]. */
    fun start(afresh: Boolean)

    fun stop()
}

class WorkManagerCheckSchedule @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CheckSchedule {

    /**
     * Without a network constraint. WorkManager's asks for a network with internet access, and
     * a home network without it still holds the instance. A check without any network fails at
     * once and costs nothing.
     */
    override fun start(afresh: Boolean) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            if (afresh) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.HOURS).build(),
        )
    }

    override fun stop() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private companion object {
        const val WORK_NAME = "check-notifications"
    }
}

/**
 * Runs [CheckNotifications]. A failed check is made up for by the next one. Only one the user
 * overtook is repeated soon, because it asked about what no longer applies.
 */
class CheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val check = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).check()
        return if (check()) Result.success() else Result.retry()
    }

    /** WorkManager creates the worker, so it has to fetch what Hilt would otherwise inject. */
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun check(): CheckNotifications
    }
}
