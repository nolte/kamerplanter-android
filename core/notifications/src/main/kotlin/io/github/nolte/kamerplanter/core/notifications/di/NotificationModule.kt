package io.github.nolte.kamerplanter.core.notifications.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.nolte.kamerplanter.core.notifications.CheckSchedule
import io.github.nolte.kamerplanter.core.notifications.NotificationPublisher
import io.github.nolte.kamerplanter.core.notifications.NotificationRecord
import io.github.nolte.kamerplanter.core.notifications.NotificationRecordSerializer
import io.github.nolte.kamerplanter.core.notifications.SystemNotificationPublisher
import io.github.nolte.kamerplanter.core.notifications.WorkManagerCheckSchedule
import java.time.Clock

/** Lies in the `datastore` directory, which the app's backup rules leave out as a whole. */
private val Context.notificationStore: DataStore<NotificationRecord> by dataStore(
    fileName = "notifications.json",
    serializer = NotificationRecordSerializer,
    // Off, as after installation. The switch is easy to find again; a crash at every start is not.
    corruptionHandler = ReplaceFileCorruptionHandler { NotificationRecord() },
)

@Module
@InstallIn(SingletonComponent::class)
internal interface NotificationModule {

    @Binds
    fun bindPublisher(impl: SystemNotificationPublisher): NotificationPublisher

    @Binds
    fun bindSchedule(impl: WorkManagerCheckSchedule): CheckSchedule

    companion object {

        @Provides
        fun provideStore(@ApplicationContext context: Context): DataStore<NotificationRecord> =
            context.notificationStore

        /** Not a singleton: it holds the time zone, and the phone may travel. */
        @Provides
        fun provideClock(): Clock = Clock.systemDefaultZone()
    }
}
