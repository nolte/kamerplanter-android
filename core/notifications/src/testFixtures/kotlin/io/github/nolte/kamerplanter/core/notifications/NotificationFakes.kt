package io.github.nolte.kamerplanter.core.notifications

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.MutableStateFlow

/** The JVM stand-in for the file the [NotificationRecord] is kept in. */
class InMemoryRecordStore(initial: NotificationRecord = NotificationRecord()) : DataStore<NotificationRecord> {

    override val data = MutableStateFlow(initial)

    override suspend fun updateData(
        transform: suspend (t: NotificationRecord) -> NotificationRecord,
    ): NotificationRecord = transform(data.value).also { data.value = it }
}

/** Keeps what would be on the phone's screen. */
class FakePublisher : NotificationPublisher {

    var isBlocked = false

    val onScreen = mutableMapOf<String, Message>()

    /** One entry per call that showed something, which is one sound each. */
    val shown = mutableListOf<List<Message>>()

    override fun canShow() = !isBlocked

    override fun onScreen(): Set<String> = onScreen.keys.toSet()

    override fun prepare() = Unit

    override fun show(messages: List<Message>) {
        if (messages.isEmpty()) return
        shown += messages
        messages.associateByTo(onScreen) { it.tag }
    }

    /** What came back because its answer failed. */
    val failed = mutableListOf<Message>()

    override fun showFailed(message: Message) {
        failed += message
        onScreen[message.tag] = message
    }

    override fun remove(tags: Set<String>) {
        onScreen -= tags
    }

    override fun removeAll() = onScreen.clear()
}

class FakeSchedule : CheckSchedule {

    var isRunning = false
        private set

    /** How often the check was started anew rather than left as it was. */
    var starts = 0
        private set

    override fun start(afresh: Boolean) {
        if (afresh || !isRunning) starts++
        isRunning = true
    }

    override fun stop() {
        isRunning = false
    }
}
