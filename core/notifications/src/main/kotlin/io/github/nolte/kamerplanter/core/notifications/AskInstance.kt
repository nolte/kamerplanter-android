package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.CareOverviewOutcome
import io.github.nolte.kamerplanter.core.network.InboxClient
import io.github.nolte.kamerplanter.core.network.InboxOutcome
import io.github.nolte.kamerplanter.core.network.OpenCare
import io.github.nolte.kamerplanter.core.network.QuietHours
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

/** Everything a check has to know from the instance, asked for at the same time. */
class AskInstance @Inject constructor(
    private val inbox: InboxClient,
    private val care: CareOverviewClient,
) {

    suspend operator fun invoke(): InstanceAnswer = coroutineScope {
        val entries = async { inbox.loadInbox() }
        val openCare = async { inbox.loadOpenCare() }
        val dueCare = async { care.loadDueCare() }
        val quietHours = async { inbox.loadQuietHours() }
        InstanceAnswer(entries.await(), openCare.await(), dueCare.await(), quietHours.await())
    }
}

class InstanceAnswer(
    val inbox: InboxOutcome,
    val openCare: List<OpenCare>?,
    val care: CareOverviewOutcome,
    val quietHours: QuietHours?,
) {
    /** By the inbox alone: only it can tell the instance's refusal from a stranger's. */
    val isRefused = inbox == InboxOutcome.Unauthorized
}
