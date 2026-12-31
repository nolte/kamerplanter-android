package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When checks run, and when the phone is cleared (F-15). */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationControlTest {

    private val home = Connection.LightMode("https://home.example", "demo")
    private val other = Connection.LightMode("https://other.example", "demo")
    private val connections = FakeConnectionStore(home)
    private val store = InMemoryRecordStore()
    private val schedule = FakeSchedule()
    private val publisher = FakePublisher()
    private val control = NotificationControl(NotificationRecords(store), connections, schedule, publisher)

    private val message = Message(
        tag = "care:p1:watering",
        occasion = "care:p1:watering:2026-12-31",
        kind = MessageKind.CARE,
        entryKey = "n1",
        title = "Monstera",
        body = "b",
    )

    /** What a check leaves behind. */
    private suspend fun shownFor(connection: Connection) {
        val instance = connection.instance
        store.updateData { it.copy(lastCheckMillis = 1, instance = instance, memory = Memory(instance)) }
        publisher.show(listOf(message))
    }

    private fun TestScope.running() {
        backgroundScope.launch { control.keepInStep() }
        runCurrent()
    }

    @Test
    fun `is off after installation and checks nothing`() = runTest {
        running()

        assertFalse(control.status.first().isOn)
        assertFalse(schedule.isRunning)
    }

    @Test
    fun `checks while switched on and connected`() = runTest {
        running()
        control.switch(on = true)
        runCurrent()
        assertTrue(schedule.isRunning)

        control.switch(on = false)
        runCurrent()
        assertFalse(schedule.isRunning)
    }

    /** Android starts a new process for the check itself; it must not start over. */
    @Test
    fun `a new process leaves the running check and what is shown alone`() = runTest {
        store.updateData { it.copy(isOn = true) }
        shownFor(home)
        schedule.start(afresh = false)
        running()

        assertEquals(1, schedule.starts)
        assertEquals(1, publisher.onScreen.size)
    }

    @Test
    fun `switching off clears the phone, switching on starts from nothing`() = runTest {
        control.switch(on = true)
        shownFor(home)
        running()

        control.switch(on = false)
        runCurrent()

        assertTrue(publisher.onScreen.isEmpty())
        assertNull(store.data.value.memory)
    }

    @Test
    fun `disconnecting stops the checks, clears the phone and forgets the instance`() = runTest {
        control.switch(on = true)
        shownFor(home)
        running()

        control.onDisconnecting()
        connections.clear()
        runCurrent()

        assertFalse(schedule.isRunning)
        assertTrue(publisher.onScreen.isEmpty())
        assertNull(store.data.value.memory)
        val status = control.status.first()
        assertTrue("the switch stays as it was", status.isOn)
        assertFalse("the user ended this, not the instance", status.isRefused)
    }

    /** The switch comes alive again for a moment, while the connection is still being erased. */
    @Test
    fun `disconnecting after a refusal is the user's step, not the instance's`() = runTest {
        control.switch(on = true)
        shownFor(home)
        running()
        store.updateData { it.copy(isRefused = true) }
        runCurrent()

        control.onDisconnecting()
        runCurrent()
        connections.clear()
        runCurrent()
        control.onDisconnected()
        runCurrent()

        assertTrue(publisher.onScreen.isEmpty())
        assertFalse(control.status.first().isRefused)
        assertFalse(schedule.isRunning)
    }

    @Test
    fun `another instance clears the old one's notifications and is checked at once`() = runTest {
        control.switch(on = true)
        shownFor(home)
        running()

        connections.set(other)
        control.onConnected()
        runCurrent()

        assertTrue(publisher.onScreen.isEmpty())
        assertNull(store.data.value.memory)
        assertNull(store.data.value.lastCheckMillis)
        assertTrue(schedule.isRunning)
        assertEquals(2, schedule.starts)
    }

    @Test
    fun `a refusal stops the checks until the user connects again, to the same instance too`() = runTest {
        control.switch(on = true)
        running()
        store.updateData { it.copy(isRefused = true) }
        runCurrent()
        assertFalse(schedule.isRunning)
        assertTrue(control.status.first().isRefused)

        control.onConnected()
        runCurrent()
        assertTrue(schedule.isRunning)
        assertFalse(control.status.first().isRefused)
    }

    /**
     * A session renewal refused while the app was in use clears the connection by itself. The
     * care is still open, and connecting to the same instance again would not announce it anew.
     */
    @Test
    fun `a connection the instance ended is reported as refused and leaves what is shown`() = runTest {
        control.switch(on = true)
        shownFor(home)
        running()

        connections.clear()
        runCurrent()

        assertTrue(control.status.first().isRefused)
        assertFalse(schedule.isRunning)
        assertEquals(1, publisher.onScreen.size)

        connections.set(home)
        control.onConnected()
        runCurrent()
        assertTrue(schedule.isRunning)
        assertEquals(1, publisher.onScreen.size)
        assertEquals(Memory(home.instance), store.data.value.memory)

        connections.clear()
        runCurrent()
        connections.set(other)
        runCurrent()
        assertTrue("another instance", publisher.onScreen.isEmpty())
    }

    @Test
    fun `a refusal before the first check has its reason too`() = runTest {
        running()
        control.switch(on = true)
        connections.clear()
        runCurrent()

        assertTrue(control.status.first().isRefused)
    }
}
