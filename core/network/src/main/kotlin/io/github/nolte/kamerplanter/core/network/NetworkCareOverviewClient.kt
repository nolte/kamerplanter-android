package io.github.nolte.kamerplanter.core.network

import io.github.nolte.kamerplanter.core.connection.ConnectionStore
import io.github.nolte.kamerplanter.core.connection.CredentialStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads the tenant's open care reminders from the connected instance.
 *
 * One call. The dashboard already carries the plant's name beside each reminder, so nothing
 * has to be joined — which is also why this does not go through [NetworkPlantsClient], whose
 * list costs a request per plant for its thumbnails.
 */
@Singleton
class NetworkCareOverviewClient @Inject constructor(
    private val apis: InstanceApiFactory,
    private val connections: ConnectionStore,
    private val credentials: CredentialStore,
) : CareOverviewClient {

    override suspend fun loadDueCare(): CareOverviewOutcome = runCatchingCancellable {
        val connection = connections.connection.first()
            ?: return CareOverviewOutcome.Unavailable("the app is not connected to an instance")
        val credential = credentials.load()
        val response = apis.create(connection.baseUrl) { credential }
            .create(RawCareDashboardApi::class.java)
            .dashboard(tenantSlug = connection.tenantSlug)
        val entries = response.body()
        when {
            // 403 beside 401, as on every read in this module: the credential authenticated
            // but may not read this tenant, and a retry fixes neither.
            response.code() in CREDENTIAL_REFUSED -> CareOverviewOutcome.Unauthorized
            !response.isSuccessful || entries == null -> CareOverviewOutcome.Unavailable(
                "the instance answered HTTP ${response.code()}",
            )
            // Entry by entry, so one unreadable reminder costs itself and not the list.
            else -> CareOverviewOutcome.Loaded(entries.mapNotNull { it.asDueCare() })
        }
    }.getOrElse { failure ->
        CareOverviewOutcome.Unavailable(failure::class.simpleName.orEmpty())
    }
}
