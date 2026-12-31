package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.connection.TenantRole
import io.github.nolte.kamerplanter.core.network.ActionOutcome
import io.github.nolte.kamerplanter.core.network.CareAction
import io.github.nolte.kamerplanter.core.network.CareOverviewClient
import io.github.nolte.kamerplanter.core.network.CareOverviewOutcome
import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.InboxClient
import io.github.nolte.kamerplanter.core.network.InboxEntry
import io.github.nolte.kamerplanter.core.network.InboxOutcome
import io.github.nolte.kamerplanter.core.network.OpenCare
import io.github.nolte.kamerplanter.core.network.QuietHours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What one check does with the instance's answer, a missing one and a refusal (F-15, F-19). */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckNotificationsTest {

    private val today = LocalDate.of(2026, 12, 31)
    private val connection = Connection.LightMode("https://garden.example", "demo")
    private val connections = FakeConnectionStore(connection)
    private val store = InMemoryRecordStore(
        NotificationRecord(isOn = true, memory = Memory(connection.instance)),
    )
    private val publisher = FakePublisher()
    private val instance = FakeInstance()
    private val careInView = CareInView()

    private val watering = InboxEntry(
        key = "n1",
        type = "care.watering",
        title = "Monstera",
        body = "b",
        plantKey = "p1",
        careKind = "watering",
        taskKey = "t1",
        dueDate = today,
    )
    private val wateringDue =
        DueCare("p1", "Monstera", null, CareAction("watering", "due_today", today.toString()))

    private suspend fun check(time: String = "12:00", day: LocalDate = today) = CheckNotifications(
        askInstance = AskInstance(inbox = instance, care = instance),
        connections = connections,
        records = NotificationRecords(store),
        publisher = publisher,
        clock = Clock.fixed(Instant.parse("${day}T$time:00Z"), ZoneId.of("Europe/Berlin")),
        careInView = careInView,
    )()

    private fun dueToday() {
        instance.inbox = InboxOutcome.Loaded(listOf(watering))
        instance.care = CareOverviewOutcome.Loaded(listOf(wateringDue))
    }

    @Test
    fun `shows what is due, once, and says when it checked`() = runTest {
        dueToday()

        check()
        check()

        assertEquals(1, publisher.shown.size)
        assertEquals(setOf("care:p1:watering"), publisher.onScreen.keys)
        assertEquals(Instant.parse("${today}T12:00:00Z").toEpochMilli(), store.data.value.lastCheckMillis)
    }

    @Test
    fun `asks nothing while switched off, refused or disconnected`() = runTest {
        store.updateData { it.copy(isOn = false) }
        check()
        store.updateData { it.copy(isOn = true, isRefused = true) }
        check()
        store.updateData { it.copy(isRefused = false) }
        connections.set(null)
        check()

        assertEquals(0, instance.asked)
    }

    /** Away from home: nothing is said, nothing is lost. */
    @Test
    fun `an unreachable instance is silent and caught up with later`() = runTest {
        instance.inbox = InboxOutcome.Unavailable("timeout", isUnreachable = true)
        check()

        assertTrue(store.data.value.isUnreachable)
        assertNull(store.data.value.lastCheckMillis)
        assertTrue(publisher.shown.isEmpty())

        dueToday()
        check()

        assertFalse(store.data.value.isUnreachable)
        assertEquals(1, publisher.onScreen.size)
    }

    /** Without the dashboard, care that is long done could not be told from care that is open. */
    @Test
    fun `half an answer changes nothing on the screen`() = runTest {
        dueToday()
        check()
        instance.inbox = InboxOutcome.Loaded(emptyList())
        instance.care = CareOverviewOutcome.Unavailable("HTTP 500")
        check()

        assertEquals(1, publisher.onScreen.size)
        assertFalse(store.data.value.isUnreachable)
    }

    @Test
    fun `a refused credential stops the checks`() = runTest {
        instance.inbox = InboxOutcome.Unauthorized
        check()
        check()

        assertTrue(store.data.value.isRefused)
        assertEquals(1, instance.asked)
    }

    /** The refused renewal of a session clears the connection before the check hears of it. */
    @Test
    fun `a refusal that ended the connection is still recorded`() = runTest {
        instance.inbox = InboxOutcome.Unauthorized
        instance.meanwhile = { connections.set(null) }
        check()

        assertTrue(store.data.value.isRefused)
    }

    @Test
    fun `a result that arrives after the user disconnected is dropped`() = runTest {
        dueToday()
        instance.meanwhile = {
            store.updateData { it.forgotten() }
            connections.set(null)
        }
        check()

        assertTrue(publisher.shown.isEmpty())
        assertNull(store.data.value.memory)
    }

    /** Switched on away from home: what falls due before the first answer is news all the same. */
    @Test
    fun `a late first check knows what fell due since the first attempt`() = runTest {
        store.updateData { it.copy(memory = null) }
        instance.inbox = InboxOutcome.Unavailable("timeout", isUnreachable = true)
        check(day = today.minusDays(1))

        dueToday()
        check()

        assertEquals(1, publisher.shown.size)
    }

    @Test
    fun `only a check the user overtook asks to be repeated`() = runTest {
        dueToday()
        assertTrue(check())

        instance.meanwhile = { store.updateData { it.copy(generation = it.generation + 1) } }
        assertFalse(check())
    }

    @Test
    fun `what a check left behind that Android ended is cleared up`() = runTest {
        dueToday()
        check()
        publisher.onScreen["care:p9:watering"] = publisher.onScreen.values.single()
        check()

        assertEquals(setOf("care:p1:watering"), publisher.onScreen.keys)
    }

    @Test
    fun `quiet hours come from the instance, else the last known, else its default`() = runTest {
        dueToday()
        val noon = QuietHours(true, LocalTime.of(12, 0), LocalTime.of(14, 0), ZoneId.of("UTC"))

        check(time = "21:30")
        assertTrue("22:30 in Berlin lies in the default hours", publisher.shown.isEmpty())

        instance.quietHours = noon
        check(time = "12:30")
        assertTrue("the instance's own hours", publisher.shown.isEmpty())

        instance.quietHours = null
        check(time = "13:00")
        assertTrue("the last known hours", publisher.shown.isEmpty())

        check(time = "21:30")
        assertEquals("the default no longer counts", 1, publisher.shown.size)
    }

    @Test
    fun `what Android blocked is shown once it no longer does`() = runTest {
        dueToday()
        publisher.isBlocked = true
        check()
        publisher.isBlocked = false
        check()

        assertEquals(1, publisher.shown.size)
    }

    @Test
    fun `a role that only reads is offered no answer, an unknown one is`() = runTest {
        dueToday()
        check()
        assertTrue(publisher.onScreen.values.single().canAnswer)

        connections.set(connection.copy(tenantRole = TenantRole.VIEWER))
        store.updateData { it.copy(memory = Memory(connection.instance)) }
        check()
        assertFalse(publisher.onScreen.values.single().canAnswer)
    }

    @Test
    fun `care due while Today is open refreshes the list, a frost warning is posted`() = runTest {
        dueToday()
        val frost = InboxEntry("n2", "frost_forecast_warning", "Frost", "b", siteKey = "s1", frostDate = today)
        instance.inbox = InboxOutcome.Loaded(listOf(watering, frost))
        var refreshes = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { careInView.refreshes.collect { refreshes++ } }

        careInView.isShown = true
        check()
        assertEquals(1, refreshes)
        assertEquals(listOf(MessageKind.FROST), publisher.onScreen.values.map { it.kind })

        careInView.isShown = false
        check()
        assertEquals("nothing new, so nothing to refresh or post", 1, refreshes)
        assertEquals(1, publisher.shown.size)
    }

    private class FakeInstance : InboxClient, CareOverviewClient {

        var inbox: InboxOutcome = InboxOutcome.Loaded(emptyList())
        var care: CareOverviewOutcome = CareOverviewOutcome.Loaded(emptyList())
        var openCare: List<OpenCare>? = emptyList()
        var quietHours: QuietHours? = null

        /** Happens while the request is on its way. */
        var meanwhile: suspend () -> Unit = {}
        var asked = 0

        override suspend fun loadInbox(): InboxOutcome {
            asked++
            meanwhile()
            return inbox
        }

        override suspend fun loadDueCare() = care

        override suspend fun loadOpenCare() = openCare

        override suspend fun loadQuietHours() = quietHours

        override suspend fun confirmCare(entryKey: String, taskKey: String?): ActionOutcome = error("not here")

        override suspend fun snoozeCare(plantKey: String, kind: String, days: Int): ActionOutcome = error("not here")
    }
}
