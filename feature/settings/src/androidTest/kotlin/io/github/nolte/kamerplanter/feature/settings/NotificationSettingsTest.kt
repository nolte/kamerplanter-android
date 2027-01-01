package io.github.nolte.kamerplanter.feature.settings

import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.notifications.NotificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** What stands beside the notification switch in each state a user has to tell apart (F-15). */
@RunWith(JUnit4::class)
class NotificationSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val calls = mutableListOf<String>()

    private var status by mutableStateOf(NotificationStatus(false, false, false, null))
    private var isConnected by mutableStateOf(true)
    private var isBlocked by mutableStateOf(false)
    private var localNetwork by mutableStateOf<PermissionActions?>(null)
    private var isDataRestricted by mutableStateOf(false)

    private fun show() = composeRule.setContent {
        NotificationSection(
            status = status,
            isConnected = isConnected,
            isBlocked = isBlocked,
            actions = NotificationActions(
                onSwitch = { calls += "switch $it" },
                onOpenSystemSettings = { calls += "system settings" },
                localNetwork = localNetwork,
                onOpenDataUsage = if (isDataRestricted) ({ calls += "data usage" }) else null,
            ),
        )
    }

    private fun node(id: Int) = composeRule.onNodeWithText(resources.getString(id))

    @Test
    fun offIsTheDefaultAndSaysNothingMore() {
        isBlocked = true
        show()

        composeRule.onNode(isToggleable()).assertIsOff().performClick()

        assertEquals(listOf("switch true"), calls)
        node(R.string.settings_notifications_blocked).assertDoesNotExist()
        node(R.string.settings_notifications_no_check).assertDoesNotExist()
    }

    @Test
    fun theLastCheckIsNamed() {
        status = NotificationStatus(true, false, false, null)
        show()
        node(R.string.settings_notifications_no_check).assertIsDisplayed()

        status = status.copy(lastCheckMillis = 1_798_700_000_000)
        node(R.string.settings_notifications_no_check).assertDoesNotExist()
        val label = resources.getString(R.string.settings_notifications_last_check, "").trim()
        composeRule.onNode(hasText(label, substring = true)).assertIsDisplayed()
    }

    @Test
    fun blockedByAndroidLeadsToTheSystemSettings() {
        status = NotificationStatus(true, false, false, null)
        isBlocked = true
        show()

        node(R.string.settings_notifications_blocked).assertIsDisplayed()
        node(R.string.settings_notifications_open_system).performClick()
        assertEquals(listOf("system settings"), calls)
    }

    @Test
    fun aMissingLocalNetworkPermissionIsNamedOnlyWhenACheckWentUnanswered() {
        status = NotificationStatus(true, false, false, null)
        localNetwork = PermissionActions({ calls += "request" }, canAsk = true, { calls += "app settings" })
        show()
        node(R.string.settings_failed_local_network).assertDoesNotExist()

        status = status.copy(isUnreachable = true)
        node(R.string.settings_failed_local_network).assertIsDisplayed()
        node(R.string.settings_grant_local_network).performClick()

        localNetwork = PermissionActions({ calls += "request" }, canAsk = false, { calls += "app settings" })
        node(R.string.settings_open_app_settings).performClick()
        assertEquals(listOf("request", "app settings"), calls)

        localNetwork = null
        node(R.string.settings_failed_local_network).assertDoesNotExist()
    }

    @Test
    fun restrictedBackgroundDataIsNamedOnlyWhenACheckWentUnanswered() {
        status = NotificationStatus(true, false, false, null)
        isDataRestricted = true
        show()
        node(R.string.settings_notifications_data_restricted).assertDoesNotExist()

        status = status.copy(isUnreachable = true)
        node(R.string.settings_notifications_data_restricted).assertIsDisplayed()
        node(R.string.settings_notifications_open_data_usage).performClick()
        assertEquals(listOf("data usage"), calls)

        isDataRestricted = false
        node(R.string.settings_notifications_data_restricted).assertDoesNotExist()
    }

    /** Against Android itself: what the user sets on the app's data usage page is what is read. */
    @Test
    fun theRestrictionIsReadFromAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val uid = context.applicationInfo.uid
        fun policy(change: String) {
            val command = "cmd netpolicy $change restrict-background-blacklist $uid"
            val output = instrumentation.uiAutomation.executeShellCommand(command)
            // Read to its end, or the command may still be running.
            ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        }

        // Data Saver restricts every app, whatever is set for this one.
        assumeFalse(context.restrictsBackgroundData())
        try {
            policy("add")
            assertTrue(context.restrictsBackgroundData())
        } finally {
            policy("remove")
        }
        assertFalse(context.restrictsBackgroundData())
    }

    @Test
    fun aRefusalIsNamedWithAndWithoutTheConnection() {
        status = NotificationStatus(true, isRefused = true, false, null)
        show()
        node(R.string.settings_notifications_refused).assertIsDisplayed()

        isConnected = false
        node(R.string.settings_notifications_refused).assertIsDisplayed()
        composeRule.onNode(isToggleable()).assertDoesNotExist()
    }
}
