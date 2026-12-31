package io.github.nolte.kamerplanter.core.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.res.Configuration
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.LocalDate
import java.util.Locale

/** What Android is handed (F-16): the words, the channels, the group, the lock screen. */
@RunWith(JUnit4::class)
class NotificationPublisherTest {

    @get:Rule
    val permission: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GrantPermissionRule.grant()
        }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val system = context.getSystemService(NotificationManager::class.java)
    private val publisher = SystemNotificationPublisher(context)

    private val date = LocalDate.of(2026, 12, 31)
    private val watering = Message(
        tag = "care:p1:watering",
        occasion = "o1",
        kind = MessageKind.CARE,
        entryKey = "n1",
        title = "Monstera",
        body = "watering due on 31.12.2026: Monstera",
        plantKey = "p1",
        careKind = "watering",
        day = date,
    )
    private val task = Message("task.due:t2", "o2", MessageKind.TASK_DUE, "n2", "Repot", "b", day = date)
    private val frost = Message(
        tag = "frost:s1:$date",
        occasion = "o3",
        kind = MessageKind.FROST,
        entryKey = "n3",
        title = "Frost warning",
        body = "Frost is expected for Balcony.",
        day = date,
        minTemperature = -2.5,
    )
    private val unknown = Message("message:n4", "o4", MessageKind.GENERAL, "n4", "Too dry", "Soil at 5 %")

    @Before
    @After
    fun clear() {
        publisher.removeAll()
        awaitCount(0)
    }

    /** The system posts and cancels in its own time. */
    private fun awaitCount(count: Int): Map<String, StatusBarNotification> {
        repeat(ATTEMPTS) {
            val active = system.activeNotifications.filter { it.tag != null }
            if (active.size == count) return active.associateBy { it.tag }
            Thread.sleep(PAUSE_MILLIS)
        }
        error("expected $count notifications, found ${system.activeNotifications.map { it.tag }}")
    }

    private fun Notification.text(key: String) = extras.getCharSequence(key)?.toString().orEmpty()

    private fun wording(message: Message, language: String): MessageText {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(language))
        return message.wording(context.createConfigurationContext(configuration))
    }

    @Test
    fun knownKindsAreWordedByTheAppInBothLanguages() {
        assertTrue(wording(watering, "en").text.startsWith("Water · Due "))
        assertTrue(wording(watering, "de").text.startsWith("Gießen · Fällig am "))
        assertTrue(
            wording(watering.copy(kind = MessageKind.OVERDUE_WATERING), "de").text
                .startsWith("Gießen · Überfällig seit "),
        )
        assertTrue(wording(task, "de").text.startsWith("Aufgabe fällig am "))
        assertEquals("Dir zugewiesen", wording(task.copy(kind = MessageKind.TASK_ASSIGNED), "de").text)
        assertEquals("Frost erwartet", wording(frost, "de").title)
        assertEquals("Frost expected", wording(frost, "en").title)
        assertTrue("the place stands only there", wording(frost, "de").detail.contains("Balcony"))
    }

    @Test
    fun anUnknownKindKeepsTheInstancesWords() {
        publisher.show(listOf(unknown))

        val shown = awaitCount(2).getValue(unknown.tag).notification
        assertEquals("Too dry", shown.text(Notification.EXTRA_TITLE))
        assertEquals("Soil at 5 %", shown.text(Notification.EXTRA_TEXT))
        assertEquals("general", shown.channelId)
    }

    @Test
    fun eachThingHasItsOwnChannelAndNoneInterrupts() {
        publisher.prepare()

        val channels = system.notificationChannels.associateBy { it.id }
        listOf("care", "tasks", "frost", "general").forEach {
            assertEquals(it, NotificationManager.IMPORTANCE_DEFAULT, channels.getValue(it).importance)
        }
    }

    @Test
    fun severalAreOneGroupWithOneSound() {
        publisher.show(listOf(watering, task, frost))

        val shown = awaitCount(4).values.map { it.notification }
        assertEquals(setOf("inbox"), shown.map { it.group }.toSet())
        assertEquals(1, shown.count { it.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
        // A silent one leaves the sound to the summary, and the silent summary to its children.
        val sounding = shown.count {
            val isSummary = it.flags and Notification.FLAG_GROUP_SUMMARY != 0
            when (it.groupAlertBehavior) {
                Notification.GROUP_ALERT_ALL -> true
                Notification.GROUP_ALERT_SUMMARY -> isSummary
                else -> !isSummary
            }
        }
        assertEquals(1, sounding)
    }

    @Test
    fun aHidingLockScreenLearnsTheKindOnly() {
        publisher.show(listOf(watering))

        val shown = awaitCount(2).getValue(watering.tag).notification
        assertEquals(Notification.VISIBILITY_PRIVATE, shown.visibility)
        assertEquals(
            context.getString(R.string.message_public_care),
            shown.publicVersion.text(Notification.EXTRA_TITLE),
        )
        assertFalse(shown.publicVersion.extras.toString().contains("Monstera"))
    }

    @Test
    fun aLaterMessageReplacesTheOneWithItsTagAndTheSummaryGoesLast() {
        publisher.show(listOf(watering, task))
        awaitCount(3)
        publisher.show(listOf(watering.copy(kind = MessageKind.OVERDUE_WATERING)))
        awaitCount(3)

        publisher.remove(setOf(watering.tag))
        assertTrue(task.tag in awaitCount(2))
        publisher.remove(setOf(task.tag))
        awaitCount(0)
    }

    /** Beyond its limit Android drops notifications silently, the summary among them. */
    @Test
    fun asManyAsACheckMayShowFitBesideTheirSummary() {
        publisher.show(List(MAX_ON_SCREEN) { task.copy(tag = "task.due:k$it") })

        awaitCount(MAX_ON_SCREEN + 1)
        assertEquals(MAX_ON_SCREEN, publisher.onScreen().size)
    }

    @Test
    fun onlyCareTheUserMayAnswerOffersTheAnswers() {
        publisher.show(listOf(watering.copy(canAnswer = true), watering.copy(tag = "care:p2:watering"), task))

        val shown = awaitCount(4)
        assertEquals(
            listOf(R.string.message_action_done, R.string.message_action_tomorrow).map(context::getString),
            shown.getValue(watering.tag).notification.actions.map { it.title.toString() },
        )
        assertEquals(null, shown.getValue("care:p2:watering").notification.actions)
        assertEquals(null, shown.getValue(task.tag).notification.actions)
    }

    @Test
    fun aFailedAnswerComesBackWithItsNoteAndCanBeGivenAgain() {
        publisher.showFailed(watering.copy(canAnswer = true))

        val shown = awaitCount(2).getValue(watering.tag).notification
        assertEquals(
            context.getString(R.string.message_answer_failed),
            shown.text(Notification.EXTRA_TEXT),
        )
        assertEquals(2, shown.actions.size)
    }

    @Test
    fun aTapOnTheFoldedGroupKeepsItsMessages() {
        publisher.show(listOf(watering, task))

        val shown = awaitCount(3)
        val summary = shown.values.single { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
        assertEquals(0, summary.notification.flags and Notification.FLAG_AUTO_CANCEL)
        assertTrue(shown.getValue(task.tag).notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
    }

    @Test
    fun canShowFollowsTheSystemSetting() {
        assertEquals(NotificationManagerCompat.from(context).areNotificationsEnabled(), publisher.canShow())
    }

    private companion object {
        const val ATTEMPTS = 50
        const val PAUSE_MILLIS = 100L
    }
}
