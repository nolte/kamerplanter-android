package io.github.nolte.kamerplanter.core.notifications

import io.github.nolte.kamerplanter.core.network.CareAction
import io.github.nolte.kamerplanter.core.network.DueCare
import io.github.nolte.kamerplanter.core.network.InboxEntry
import io.github.nolte.kamerplanter.core.network.OpenCare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a check shows, holds back and takes away (F-16, F-18, F-19). */
class NotificationPlannerTest {

    private val today = LocalDate.of(2026, 12, 31)
    private val yesterday = today.minusDays(1)
    private val tomorrow = today.plusDays(1)

    /** Switched on earlier, with nothing in the inbox. */
    private val nothingKnown = Memory(INSTANCE)

    private fun at(
        day: LocalDate = today,
        time: String = "12:00",
        inView: Boolean = false,
        canAnswer: Boolean = true,
    ): Situation {
        val now = Instant.parse("${day}T$time:00Z")
        return Situation(
            instance = INSTANCE,
            now = now,
            zone = ZoneId.of("Europe/Berlin"),
            isQuiet = DEFAULT_QUIET_HOURS.cover(now),
            isCareInView = inView,
            canAnswer = canAnswer,
        )
    }

    private fun watering(key: String = "n1", due: LocalDate = today, level: Int = 0) = InboxEntry(
        key = key,
        type = "care.watering",
        title = "Monstera",
        body = "watering due",
        plantKey = "p1",
        careKind = "watering",
        taskKey = "t1",
        dueDate = due,
        escalationLevel = level,
        followsCare = true,
    )

    /** What the morning run writes: never closed, however the care ends. */
    private fun morning(due: LocalDate = today) = watering("n7", due).copy(followsCare = false, taskKey = null)

    private fun raised(level: Int, due: LocalDate = today) = watering("up$level", due, level)
        .copy(type = "care.watering.escalation", isEscalation = true, followsCare = false)

    private fun task(due: LocalDate? = today) =
        InboxEntry(key = "n2", type = "task.due", title = "Repot", body = "b", taskKey = "t2", dueDate = due)

    private fun frost(date: LocalDate) = InboxEntry(
        key = "n3",
        type = "frost_forecast_warning",
        title = "Frost warning",
        body = "b",
        siteKey = "s1",
        frostDate = date,
        minTemperature = -2.0,
    )

    private fun onDashboard(due: LocalDate = today, urgency: String = "due_today") =
        listOf(DueCare("p1", "Monstera", null, CareAction("watering", urgency, due.toString())))

    private fun openTask(due: LocalDate = today, key: String = "t1") = listOf(OpenCare(key, "p1", "watering", due))

    private fun plan(
        inbox: List<InboxEntry>,
        dueCare: List<DueCare>,
        memory: Memory?,
        situation: Situation,
        openCare: List<OpenCare> = emptyList(),
    ) = planNotifications(inbox, openCare, dueCare, memory, situation)

    private fun Plan.kinds() = show.map { it.kind }

    // --- What is shown (F-16) ---

    @Test
    fun `every kind the inbox holds is shown, in the app's terms`() {
        val plan = plan(
            listOf(
                watering(),
                task(),
                InboxEntry(key = "n4", type = "task.assigned", title = "Prune", body = "b", taskKey = "t4"),
                frost(tomorrow),
                InboxEntry(key = "n5", type = "sensor.alert", title = "Too dry", body = "Soil at 5 %"),
            ),
            onDashboard(),
            nothingKnown,
            at(),
        )

        assertEquals(
            listOf(
                MessageKind.CARE,
                MessageKind.TASK_DUE,
                MessageKind.TASK_ASSIGNED,
                MessageKind.FROST,
                MessageKind.GENERAL,
            ),
            plan.kinds(),
        )
        assertEquals("Too dry" to "Soil at 5 %", plan.show.last().let { it.title to it.body })
    }

    @Test
    fun `the daily summary is not shown`() {
        val summary = InboxEntry(key = "n9", type = "system.daily_summary", title = "Today", body = "b")

        assertTrue(plan(listOf(summary), emptyList(), nothingKnown, at()).show.isEmpty())
    }

    @Test
    fun `care is answered at the reminder and only by who may`() {
        val entries = listOf(raised(1, yesterday), watering("n1", yesterday, level = 1))
        val dashboard = onDashboard(yesterday, "overdue")

        val message = plan(entries, dashboard, nothingKnown, at()).show.single()
        val forViewer = plan(entries, dashboard, nothingKnown, at(canAnswer = false)).show.single()

        assertEquals("n1", message.entryKey)
        assertTrue(message.canAnswer)
        assertFalse(forViewer.canAnswer)
    }

    // --- On the right day (R28, R30) ---

    @Test
    fun `care and tasks wait for their day, then appear although they were read early`() {
        val entries = listOf(
            watering(due = tomorrow).copy(readOn = today, isActedOn = true),
            task(due = tomorrow).copy(readOn = today),
        )

        val before = plan(entries, onDashboard(tomorrow, "upcoming"), nothingKnown, at())
        val onTheDay = plan(entries, onDashboard(tomorrow), before.memory, at(tomorrow))

        assertTrue(before.show.isEmpty())
        assertEquals(listOf(MessageKind.CARE, MessageKind.TASK_DUE), onTheDay.kinds())
    }

    @Test
    fun `care that is no longer open on its day is not announced`() {
        assertTrue(plan(listOf(watering()), emptyList(), nothingKnown, at()).show.isEmpty())
        assertTrue(
            plan(listOf(task().copy(isActedOn = true)), emptyList(), nothingKnown, at()).show.isEmpty(),
        )
    }

    @Test
    fun `a moved date counts, and takes the notification back`() {
        val shown = plan(listOf(task()), emptyList(), nothingKnown, at())
        val moved = plan(listOf(task(tomorrow)), emptyList(), shown.memory, at())
        val onTheDay = plan(listOf(task(tomorrow)), emptyList(), moved.memory, at(tomorrow))

        assertEquals(setOf("task.due:t2"), moved.remove)
        assertEquals(listOf(MessageKind.TASK_DUE), onTheDay.kinds())
    }

    @Test
    fun `an assignment does not wait for the task's day`() {
        val assigned = InboxEntry(
            key = "n4",
            type = "task.assigned",
            title = "Prune",
            body = "b",
            taskKey = "t4",
            dueDate = tomorrow,
        )

        assertEquals(
            listOf(MessageKind.TASK_ASSIGNED),
            plan(listOf(assigned), emptyList(), nothingKnown, at()).kinds(),
        )
    }

    @Test
    fun `a frost warning ends with its date`() {
        val shown = plan(listOf(frost(today)), emptyList(), nothingKnown, at())
        val after = plan(listOf(frost(today)), emptyList(), shown.memory, at(tomorrow))

        assertEquals(listOf(MessageKind.FROST), shown.kinds())
        assertEquals(setOf("frost:s1:$today"), after.remove)
        assertTrue(plan(listOf(frost(yesterday)), emptyList(), nothingKnown, at()).show.isEmpty())
    }

    // --- Which day counts ---

    /** `v0.6.1` ignores the growth phase's interval on the dashboard, and some kinds are never on it. */
    @Test
    fun `an open task counts, whatever the dashboard says`() {
        listOf(emptyList(), onDashboard(today.plusDays(4), "upcoming")).forEach { dashboard ->
            listOf(watering(), morning()).forEach { entry ->
                assertEquals(
                    listOf(MessageKind.CARE),
                    plan(listOf(entry), dashboard, nothingKnown, at(), openTask()).kinds(),
                )
            }
        }
        assertTrue(
            plan(listOf(watering(due = tomorrow)), onDashboard(), nothingKnown, at(), openTask(tomorrow))
                .show.isEmpty(),
        )
    }

    @Test
    fun `the morning's entry is not taken for the next occurrence`() {
        val shown = plan(listOf(morning()), onDashboard(), nothingKnown, at(), openTask())
        val postponed = shown.memory.postponed(shown.show.single(), tomorrow)
        val done = plan(listOf(morning()), onDashboard(tomorrow, "upcoming"), postponed, at(), openTask(tomorrow, "t9"))
        val next = plan(listOf(morning()), onDashboard(tomorrow), done.memory, at(tomorrow), openTask(tomorrow, "t9"))

        assertEquals(setOf("care:p1:watering"), done.remove)
        assertTrue(next.show.isEmpty())
    }

    /** `v0.6.1` leaves the plant's entry, or the one raised from it, on the day the task was moved from. */
    @Test
    fun `a task moved in the task editor counts on its new day`() {
        val confirmedEarlier = watering(due = yesterday).copy(readOn = yesterday, isActedOn = true)
        val readToday = listOf(watering(due = yesterday, level = 1).copy(readOn = today), raised(1, yesterday))

        assertTrue(plan(listOf(confirmedEarlier), emptyList(), nothingKnown, at(), openTask(tomorrow)).show.isEmpty())
        assertEquals(
            listOf(MessageKind.CARE),
            plan(listOf(confirmedEarlier), emptyList(), nothingKnown, at(), openTask()).kinds(),
        )
        assertEquals(1, plan(readToday, emptyList(), nothingKnown, at(), openTask()).show.size)
    }

    @Test
    fun `a care task of no known kind is announced as a task only`() {
        val care = InboxEntry(key = "n8", type = "care.reminder", title = "Repot", body = "b", taskKey = "t2")

        assertEquals(
            listOf(MessageKind.TASK_DUE),
            plan(listOf(care, task()), emptyList(), nothingKnown, at()).kinds(),
        )
        assertEquals(listOf(MessageKind.GENERAL), plan(listOf(care), emptyList(), nothingKnown, at()).kinds())
    }

    /** `v0.6.1` leaves the entry as it was; only the dashboard moves, where there is no task. */
    @Test
    fun `care postponed on the instance returns on its new day`() {
        val shown = plan(listOf(watering()), onDashboard(), nothingKnown, at())
        val moved = plan(listOf(watering()), onDashboard(tomorrow, "upcoming"), shown.memory, at())
        val onTheDay = plan(listOf(watering()), onDashboard(tomorrow), moved.memory, at(tomorrow))

        assertEquals(setOf("care:p1:watering"), moved.remove)
        assertEquals(listOf(MessageKind.CARE), onTheDay.kinds())
    }

    @Test
    fun `a watering that was raised and then postponed is due, not overdue`() {
        val entry = watering(due = today, level = 1)

        assertEquals(listOf(MessageKind.CARE), plan(listOf(entry), onDashboard(), nothingKnown, at()).kinds())
    }

    // --- Once per occasion (R13 to R16) ---

    @Test
    fun `a task done and then reopened is announced, also when it was done before switching on`() {
        val done = plan(listOf(task().copy(isActedOn = true)), emptyList(), null, at())
        val reopened = plan(listOf(task()), emptyList(), done.memory, at(time = "13:00"))

        assertEquals(listOf(MessageKind.TASK_DUE), reopened.kinds())
    }

    @Test
    fun `two entries about one care give one notification`() {
        val plan = plan(listOf(watering("n1"), morning()), onDashboard(), nothingKnown, at())

        assertEquals(1, plan.show.size)
    }

    /** Whether the user swiped it is not known here, and does not have to be. */
    @Test
    fun `an occasion is announced once, and the next due date anew`() {
        val first = plan(listOf(watering()), onDashboard(), nothingKnown, at())
        val again = plan(listOf(watering()), onDashboard(), first.memory, at(time = "13:00"))
        val next =
            plan(listOf(watering(due = tomorrow)), onDashboard(tomorrow), again.memory, at(tomorrow))

        assertTrue(again.show.isEmpty())
        assertTrue(again.remove.isEmpty())
        assertEquals(tomorrow, next.show.single().day)
    }

    /** The morning entry stays unread when the care is confirmed through the plant's entry. */
    @Test
    fun `an entry left over from finished care says nothing`() {
        val shown = plan(listOf(watering("n1"), morning()), onDashboard(), nothingKnown, at())
        val done = plan(
            listOf(watering("n1", tomorrow).copy(readOn = today, isActedOn = true), morning()),
            onDashboard(tomorrow, "upcoming"),
            shown.memory,
            at(),
        )

        assertTrue(done.show.isEmpty())
        assertEquals(setOf("care:p1:watering"), done.remove)
    }

    @Test
    fun `a raised watering is announced again in place of the first`() {
        val first = plan(listOf(watering()), onDashboard(), nothingKnown, at())
        val entries = listOf(watering(level = 1).copy(readOn = today), raised(1))
        val later = today.plusDays(2)
        val second = plan(entries, onDashboard(today, "overdue"), first.memory, at(later))
        val third = plan(entries, onDashboard(today, "overdue"), second.memory, at(later, "13:00"))

        assertEquals(listOf(MessageKind.OVERDUE_WATERING), second.kinds())
        assertEquals(first.show.single().tag, second.show.single().tag)
        assertTrue(third.show.isEmpty())
    }

    @Test
    fun `what was read or answered elsewhere disappears`() {
        val entries = listOf(watering(), task(), InboxEntry(key = "n5", type = "x", title = "a", body = "b"))
        val shown = plan(entries, onDashboard(), nothingKnown, at())
        val read = plan(entries.map { it.copy(readOn = today) }, onDashboard(), shown.memory, at())
        val gone = plan(emptyList(), emptyList(), shown.memory, at())

        val all = setOf("care:p1:watering", "task.due:t2", "message:n5")
        assertEquals(all, read.remove)
        assertEquals(all, gone.remove)
        assertTrue(gone.memory.occasions.isEmpty())
    }

    // --- Postponed (R14, R22) ---

    @Test
    fun `postponed care returns on the day, and no raised level before it`() {
        val shown = plan(listOf(watering()), onDashboard(), nothingKnown, at())
        val memory = shown.memory.postponed(shown.show.single(), tomorrow)
        val raised = listOf(watering(level = 1), raised(1))

        val meanwhile = plan(raised, onDashboard(today, "overdue"), memory, at(time = "13:00"))
        val onTheDay = plan(raised, onDashboard(today, "overdue"), meanwhile.memory, at(tomorrow))
        val after = plan(raised, onDashboard(today, "overdue"), onTheDay.memory, at(tomorrow, "13:00"))

        assertTrue(meanwhile.show.isEmpty())
        assertEquals(1, onTheDay.show.size)
        assertTrue(after.show.isEmpty())
    }

    @Test
    fun `postponed care that was done meanwhile does not return`() {
        val shown = plan(listOf(watering()), onDashboard(), nothingKnown, at())
        val memory = shown.memory.postponed(shown.show.single(), tomorrow)

        assertTrue(plan(listOf(watering()), emptyList(), memory, at(tomorrow)).show.isEmpty())
    }

    // --- Switching on (R6) ---

    @Test
    fun `what is there when switching on is known, what is still to come is not`() {
        val entries = listOf(watering(), task(tomorrow), InboxEntry(key = "n5", type = "x", title = "a", body = "b"))

        val first = plan(entries, onDashboard(), null, at())
        val second = plan(entries, onDashboard(), first.memory, at(time = "13:00"))
        val onTheDay = plan(entries, onDashboard(), second.memory, at(tomorrow))

        assertTrue(first.show.isEmpty())
        assertTrue(second.show.isEmpty())
        assertEquals(listOf(MessageKind.TASK_DUE), onTheDay.kinds())
    }

    @Test
    fun `another instance starts from nothing and clears the old one's notifications`() {
        val shown = plan(listOf(task()), emptyList(), nothingKnown, at())
        val other = plan(listOf(task()), emptyList(), shown.memory, at().copy(instance = "other"))

        assertTrue(other.show.isEmpty())
        assertEquals(setOf("task.due:t2"), other.remove)
        assertEquals("other", other.memory.instance)
    }

    // --- Android's limit ---

    @Test
    fun `what Android has no room for waits, and frost does not`() {
        val tasks = (1..30).map { task().copy(key = "k$it", taskKey = "k$it") }
        val first = plan(tasks, emptyList(), nothingKnown, at())
        val tags = first.show.map { it.tag }.toSet()
        val full = plan(tasks + frost(tomorrow), emptyList(), first.memory, at().copy(onScreen = tags))
        val afterSwipes = plan(tasks + frost(tomorrow), emptyList(), full.memory, at())

        assertEquals(MAX_ON_SCREEN - KEPT_FOR_FROST, first.show.size)
        assertEquals(listOf(MessageKind.FROST), full.kinds())
        assertEquals(tasks.size - first.show.size, afterSwipes.show.size)
        assertTrue(afterSwipes.show.none { it.tag in tags })

        val done = tasks.map { if (it.taskKey == "k1") it.copy(isActedOn = true) else it }
        val freed = plan(done, emptyList(), first.memory, at().copy(onScreen = tags))
        assertEquals("the place of what is done is free at once", 1, freed.show.size)
    }

    @Test
    fun `many frost warnings leave less room for the rest`() {
        val tasks = (1..30).map { task().copy(key = "k$it", taskKey = "k$it") }
        val frosts = (1..6).map { frost(tomorrow).copy(key = "f$it", siteKey = "s$it") }
        val plan = plan(tasks + frosts, emptyList(), nothingKnown, at())

        assertEquals(MAX_ON_SCREEN, plan.show.size)
        assertEquals(6, plan.show.count { it.kind == MessageKind.FROST })
    }

    // --- Quiet hours (R17, R18) ---

    @Test
    fun `quiet hours hold back what is new, not what is over`() {
        val shown = plan(listOf(task()), emptyList(), nothingKnown, at())
        val entries = listOf(task().copy(isActedOn = true), frost(tomorrow))

        val night = plan(entries, emptyList(), shown.memory, at(time = "22:00"))
        val morning = plan(entries, emptyList(), night.memory, at(tomorrow, "06:30"))

        assertTrue(night.show.isEmpty())
        assertEquals(setOf("task.due:t2"), night.remove)
        assertEquals(listOf(MessageKind.FROST), morning.kinds())
    }

    // --- While "Today" is open (R31) ---

    @Test
    fun `care in view refreshes the list and is not posted later, other kinds are posted`() {
        val entries = listOf(watering(), task())

        val inView = plan(entries, onDashboard(), nothingKnown, at(inView = true))
        val later = plan(entries, onDashboard(), inView.memory, at(time = "13:00"))
        val raised = plan(
            listOf(watering(level = 1), raised(1)),
            onDashboard(today, "overdue"),
            later.memory,
            at(tomorrow),
        )

        assertTrue(inView.refreshCareInView)
        assertEquals(listOf(MessageKind.TASK_DUE), inView.kinds())
        assertTrue(later.show.isEmpty())
        assertEquals(listOf(MessageKind.OVERDUE_WATERING), raised.kinds())
    }

    private companion object {
        const val INSTANCE = "https://garden.example/demo"
    }
}
