package io.github.nolte.kamerplanter

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.MessageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** Where taps on notifications lead when the app already has something open (F-17 acceptance-1). */
@RunWith(JUnit4::class)
class OpenMessageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    private fun care(plantKey: String) = Message(
        tag = "care:$plantKey:watering",
        occasion = "o",
        kind = MessageKind.CARE,
        entryKey = "n",
        title = plantKey,
        body = "",
        plantKey = plantKey,
    )

    @Test
    fun aSecondCareNotificationOpensItsOwnPlant() {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = TopLevelDestination.CAPTURE.route) {
                composable(TopLevelDestination.CAPTURE.route) {}
                composable(TopLevelDestination.TODAY.route) {}
                composable("plants/{plantKey}") {}
            }
        }
        composeRule.runOnIdle { navController.openMessage(care("p1")) }
        val first = composeRule.runOnIdle { navController.currentBackStackEntry }

        composeRule.runOnIdle { navController.openMessage(care("p2")) }

        composeRule.runOnIdle {
            val second = navController.currentBackStackEntry
            assertEquals("p2", second?.arguments?.getString("plantKey"))
            // The plant's page reads its key once per entry, so a reused one would keep p1.
            assertNotEquals(first?.id, second?.id)
            assertEquals(TopLevelDestination.TODAY.route, navController.previousBackStackEntry?.destination?.route)
        }

        composeRule.runOnIdle { navController.navigateToTab(TopLevelDestination.TODAY) }

        composeRule.runOnIdle {
            assertNotEquals("p1", navController.currentBackStackEntry?.arguments?.getString("plantKey"))
        }
    }
}
