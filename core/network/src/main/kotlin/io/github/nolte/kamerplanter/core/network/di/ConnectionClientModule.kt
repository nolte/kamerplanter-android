package io.github.nolte.kamerplanter.core.network.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nolte.kamerplanter.core.connection.ConnectionClient
import io.github.nolte.kamerplanter.core.network.CalendarClient
import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.InboxClient
import io.github.nolte.kamerplanter.core.network.NetworkCalendarClient
import io.github.nolte.kamerplanter.core.network.NetworkCareOverviewClient
import io.github.nolte.kamerplanter.core.network.NetworkConnectionClient
import io.github.nolte.kamerplanter.core.network.NetworkInboxClient
import io.github.nolte.kamerplanter.core.network.NetworkPestDetectionClient
import io.github.nolte.kamerplanter.core.network.NetworkPlantActionsClient
import io.github.nolte.kamerplanter.core.network.NetworkPlantCaptureClient
import io.github.nolte.kamerplanter.core.network.NetworkPlantPageClient
import io.github.nolte.kamerplanter.core.network.NetworkPlantPhasesClient
import io.github.nolte.kamerplanter.core.network.NetworkPlantsClient
import io.github.nolte.kamerplanter.core.network.PestDetectionClient
import io.github.nolte.kamerplanter.core.network.PlantActionsClient
import io.github.nolte.kamerplanter.core.network.PlantCaptureClient
import io.github.nolte.kamerplanter.core.network.PlantPageClient
import io.github.nolte.kamerplanter.core.network.PlantPhasesClient
import io.github.nolte.kamerplanter.core.network.PlantsClient
import javax.inject.Singleton

/**
 * Binds this module's app-facing clients to their networking implementations.
 *
 * One binding for every build variant, replacing the debug/release split in
 * `:feature:settings` (R34). That split existed only because no implementation existed: the
 * fake kept the flow clickable in debug while release bound something that refused every
 * attempt. Both are gone, and with them the reason `:feature:settings` had to enable a
 * release unit-test variant to keep the two halves honest.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface ConnectionClientModule {

    @Binds
    @Singleton
    fun bindConnectionClient(impl: NetworkConnectionClient): ConnectionClient

    @Binds
    @Singleton
    fun bindPlantsClient(impl: NetworkPlantsClient): PlantsClient

    @Binds
    @Singleton
    fun bindPlantActionsClient(impl: NetworkPlantActionsClient): PlantActionsClient

    /** Reads one plant's page, a section at a time (#11). */
    @Binds
    @Singleton
    fun bindPlantPageClient(impl: NetworkPlantPageClient): PlantPageClient

    /** Moves a plant through its phases (R-12). */
    @Binds
    @Singleton
    fun bindPlantPhasesClient(impl: NetworkPlantPhasesClient): PlantPhasesClient

    @Binds
    @Singleton
    fun bindPestDetectionClient(impl: NetworkPestDetectionClient): PestDetectionClient

    /** Adds a plant, by photo or by hand (R-8). */
    @Binds
    @Singleton
    fun bindPlantCaptureClient(impl: NetworkPlantCaptureClient): PlantCaptureClient

    /** Reads the open care reminders of every plant (R-9). */
    @Binds
    @Singleton
    fun bindCareOverviewClient(impl: NetworkCareOverviewClient): CareOverviewClient

    /** Reads a month of the instance's calendar (R-13). */
    @Binds
    @Singleton
    fun bindCalendarClient(impl: NetworkCalendarClient): CalendarClient

    /** Reads the notification inbox and answers care from it (R-11). */
    @Binds
    @Singleton
    fun bindInboxClient(impl: NetworkInboxClient): InboxClient
}
