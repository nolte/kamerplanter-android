package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.network.ActionOutcome
import io.github.nolte.kamerplanter.core.network.InboxClient
import io.github.nolte.kamerplanter.core.network.InboxOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Answering care from the notification (F-17). */
@OptIn(ExperimentalCoroutinesApi::class)
class AnswerCareTest {

    private val home = Connection.LightMode("https://home.example", "demo")
    private val message = Message(
        tag = "care:p1:watering",
        occasion = "care:p1:watering:2026-12-31",
        kind = MessageKind.CARE,
        entryKey = "n1",
        title = "Monstera",
        body = "b",
        plantKey = "p1",
        careKind = "watering",
        taskKey = "t1",
        day = LocalDate.of(2026, 12, 31),
        canAnswer = true,
        instance = home.instance,
    )
    private val connections = FakeConnectionStore(home)
    private val store = InMemoryRecordStore(
        NotificationRecord(
            isOn = true,
            instance = home.instance,
            memory = Memory(home.instance, mapOf(message.occasion to Announced(message.tag))),
        ),
    )
    private val records = NotificationRecords(store)
    private val publisher = FakePublisher()
    private val instance = FakeInstance()

    private val answer = AnswerCare(
        inbox = instance,
        connections = connections,
        records = records,
        publisher = publisher,
        // Half past midnight in Berlin is still the day before in UTC, the instance's calendar.
        clock = Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), ZoneId.of("Europe/Berlin")),
    )

    private val postponedUntil get() = store.data.value.memory?.occasions?.get(message.occasion)?.postponedUntil

    @Test
    fun `done is recorded for the entry and its task, and leaves the phone clear`() = runTest {
        answer(message, Answer.DONE)

        assertEquals(listOf("confirm n1 t1"), instance.calls)
        assertTrue(publisher.onScreen.isEmpty())
        assertNull(postponedUntil)
    }

    @Test
    fun `tomorrow snoozes by a day and is remembered by the instance's calendar`() = runTest {
        answer(message, Answer.TOMORROW)

        assertEquals(listOf("snooze p1 watering 1"), instance.calls)
        assertTrue(publisher.onScreen.isEmpty())
        assertEquals(LocalDate.of(2027, 1, 1), postponedUntil)
    }

    @Test
    fun `a failed answer comes back with a note and is not repeated`() = runTest {
        val failures = listOf(
            ActionOutcome.Failed("timeout"),
            ActionOutcome.Unauthorized,
            ActionOutcome.NotPermitted,
        )
        failures.forEach { failure ->
            Answer.entries.forEach { given ->
                instance.calls.clear()
                publisher.failed.clear()
                instance.outcome = failure

                answer(message, given)

                assertEquals("$failure", 1, instance.calls.size)
                assertEquals("$failure", listOf(message), publisher.failed)
                assertNull(postponedUntil)
            }
        }
    }

    /** Switched off, disconnected or connected elsewhere since the notification appeared. */
    @Test
    fun `an answer to a notification of another time reaches nobody`() = runTest {
        store.updateData { it.forgotten() }

        answer(message, Answer.DONE)
        answer.onFailed(message)

        assertTrue(instance.calls.isEmpty())
        assertTrue(publisher.failed.isEmpty())
    }

    @Test
    fun `an answer never goes to another instance than the message's`() = runTest {
        connections.set(Connection.LightMode("https://other.example", "demo"))

        answer(message, Answer.DONE)

        assertTrue(instance.calls.isEmpty())
        assertEquals("said rather than dropped", listOf(message), publisher.failed)
    }

    /** Its notifications stay when an instance ends the sign-in. */
    @Test
    fun `an answer without a sign-in comes back`() = runTest {
        connections.clear()

        answer(message, Answer.TOMORROW)

        assertTrue(instance.calls.isEmpty())
        assertEquals(listOf(message), publisher.failed)
    }

    /** Android ended the check after it had posted and before it had remembered. */
    @Test
    fun `an answer to a message the app does not remember is sent all the same`() = runTest {
        store.updateData { it.copy(memory = Memory(home.instance)) }

        answer(message, Answer.TOMORROW)

        assertEquals(1, instance.calls.size)
        assertEquals(LocalDate.of(2027, 1, 1), postponedUntil)
    }

    @Test
    fun `a check that is just finishing does not overwrite tomorrow`() = runTest {
        records.publishing.lock()
        val memory = store.data.value.memory
        val answering = launch { answer(message, Answer.TOMORROW) }
        runCurrent()
        store.updateData { it.copy(memory = memory) }
        records.publishing.unlock()
        answering.join()

        assertEquals(LocalDate.of(2027, 1, 1), postponedUntil)
    }

    @Test
    fun `a message survives the way through an intent, and nonsense is no message`() {
        assertEquals(message, Message.fromJson(message.toJson()))
        assertNull(Message.fromJson("{}"))
        assertNull(Message.fromJson("hello"))
        assertNull(Message.fromJson(message.toJson().replace("2026-12-31\"", "soon\"")))
    }

    private class FakeInstance : InboxClient {

        val calls = mutableListOf<String>()
        var outcome: ActionOutcome = ActionOutcome.Done

        override suspend fun loadInbox(): InboxOutcome = error("not here")

        override suspend fun loadOpenCare() = null

        override suspend fun loadQuietHours() = null

        override suspend fun confirmCare(entryKey: String, taskKey: String?): ActionOutcome {
            calls += "confirm $entryKey $taskKey"
            return outcome
        }

        override suspend fun snoozeCare(plantKey: String, kind: String, days: Int): ActionOutcome {
            calls += "snooze $plantKey $kind $days"
            return outcome
        }
    }
}
