package io.github.nolte.kamerplanter.feature.plants.message

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.MessageKind
import io.github.nolte.kamerplanter.feature.plants.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** The one message a tap leads to (F-17). */
@RunWith(JUnit4::class)
class MessageScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val openPlant =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.message_open_plant)

    @Test
    fun aMessageIsShownInFullAndLeadsToItsPlantWhereItHasOne() {
        val general = Message("message:n1", "o", MessageKind.GENERAL, "n1", "Too dry", "Soil at 5 %")
        var message by mutableStateOf(general)
        val opened = mutableListOf<String>()
        composeRule.setContent { MessageScreen(message = message, onBack = {}, onOpenPlant = { opened += it }) }

        composeRule.onNodeWithText("Too dry").assertIsDisplayed()
        composeRule.onAllNodesWithText("Soil at 5 %").assertCountEquals(1)
        composeRule.onNodeWithText(openPlant).assertDoesNotExist()

        message = general.copy(plantKey = "p1")
        composeRule.onNodeWithText(openPlant).performClick()
        assertEquals(listOf("p1"), opened)
    }

    @Test
    fun theInstancesOwnSentenceStandsBelowTheAppsWords() {
        val task = Message("task.due:t1", "o", MessageKind.TASK_DUE, "n1", "Repot", "Task due on 31.12.2026: Repot")
        composeRule.setContent { MessageScreen(message = task, onBack = {}, onOpenPlant = {}) }

        composeRule.onNodeWithText("Repot").assertIsDisplayed()
        composeRule.onNodeWithText("Task due on 31.12.2026: Repot").assertIsDisplayed()
    }
}
