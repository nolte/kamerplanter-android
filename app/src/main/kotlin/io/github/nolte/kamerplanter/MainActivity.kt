package io.github.nolte.kamerplanter

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.AndroidEntryPoint
import io.github.nolte.kamerplanter.core.connection.DiscoveryLinkParser
import io.github.nolte.kamerplanter.core.connection.PendingDiscovery
import io.github.nolte.kamerplanter.core.notifications.ACTION_OPEN_MESSAGE
import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.fromJson
import io.github.nolte.kamerplanter.core.notifications.message
import io.github.nolte.kamerplanter.feature.microscope.MicroscopeScreen
import io.github.nolte.kamerplanter.feature.pestdetection.PLANT_KEY_ARG
import io.github.nolte.kamerplanter.feature.pestdetection.PestDetectionScreen
import io.github.nolte.kamerplanter.feature.plants.PlantDetailScreen
import io.github.nolte.kamerplanter.feature.plants.PlantDetailViewModel
import io.github.nolte.kamerplanter.feature.plants.PlantsScreen
import io.github.nolte.kamerplanter.feature.plants.calendar.CalendarScreen
import io.github.nolte.kamerplanter.feature.plants.capture.PlantCaptureScreen
import io.github.nolte.kamerplanter.feature.plants.message.MessageScreen
import io.github.nolte.kamerplanter.feature.plants.today.TodayScreen
import io.github.nolte.kamerplanter.feature.settings.SettingsScreen
import io.github.nolte.kamerplanter.ui.theme.KamerplanterTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /**
     * Where a `/connect` link is left for the Settings screen to pick up.
     *
     * The activity does not know what a connection flow is, and the screen may not exist yet:
     * a link scanned with the system camera starts the app cold. Handing it over through a
     * held value covers both that and the warm case below.
     */
    @Inject
    lateinit var pendingDiscovery: PendingDiscovery

    /** The message of a tapped notification, until the navigation below has gone there. */
    private val tappedMessage = MutableStateFlow<Message?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: on a recreation — a rotation, say — the same intent is
        // delivered again, and re-offering it would restart a flow the user may have left.
        if (savedInstanceState == null) {
            offerDiscoveryLink(intent)
            offerMessage(intent)
        }
        setContent {
            KamerplanterTheme {
                KamerplanterApp(discoveries = pendingDiscovery.arrivals, tappedMessage = tappedMessage)
            }
        }
    }

    /** Reached because the activity is `singleTop`: a link arriving while the app is open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerDiscoveryLink(intent)
        offerMessage(intent)
    }

    private fun offerMessage(intent: Intent?) {
        if (intent?.action != ACTION_OPEN_MESSAGE) return
        // Opened again from the list of recent apps, which repeats the tap of back then.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.message()?.let { tappedMessage.value = it }
    }

    /**
     * Publishes what an incoming link turned out to be, and silently ignores anything else.
     *
     * A foreign URL that happens to carry `/connect` is dropped here rather than shown as an
     * error. The user asked to open a web address; landing in the app on a screen complaining
     * about it would be a worse answer than the app simply not claiming it.
     *
     * A link the app *recognises* and cannot act on is not that case, and used to be treated
     * as if it were: the manifest claims any host's `/connect` path whatever the query carries,
     * so tapping a link from a newer release opened the app, which then did nothing at all —
     * while scanning that same URL explained itself. Both now travel the same refusal to the
     * same screen (#40).
     */
    private fun offerDiscoveryLink(intent: Intent?) {
        val raw = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        DiscoveryLinkParser.read(raw)?.let(pendingDiscovery::offer)
    }
}

/** Pest detection, pushed onto whichever tab the user started it from. */
private const val PEST_DETECTION_ROUTE = "pest-detection"

/**
 * The same destination, entered for a named plant.
 *
 * One route with an optional argument rather than two destinations: the screen is identical
 * either way, and the only difference — whether a finding is filed against a plant — is
 * exactly what an argument is for.
 */
private const val PEST_DETECTION_FOR_PLANT_ROUTE = "pest-detection/{$PLANT_KEY_ARG}"

private const val PLANT_DETAIL_ROUTE = "plants/{${PlantDetailViewModel.PLANT_KEY_ARG}}"

/** Adding a plant: an action on the Plants tab, pushed so Back returns to the list (R-8). */
private const val PLANT_CAPTURE_ROUTE = "plant-capture"

/**
 * The top-level destinations, in the order the bar shows them.
 *
 * Today is first in the bar and not where the app opens: the start destination stays Capture
 * (requirement R1 of `todays-care`), so the order here and `startDestination` below are two
 * separate decisions.
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    TODAY("today", R.string.tab_today, Icons.Filled.Today),
    CALENDAR("calendar", R.string.tab_calendar, Icons.Filled.CalendarMonth),
    CAPTURE("capture", R.string.tab_capture, Icons.Filled.PhotoCamera),
    PLANTS("plants", R.string.tab_plants, Icons.Filled.Yard),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings),
}

/** Follows the taps on notifications. The graph is set by then: `NavHost` does that before an effect runs. */
@Composable
private fun OpenTappedMessages(tappedMessage: MutableStateFlow<Message?>, navController: NavHostController) {
    LaunchedEffect(tappedMessage) {
        tappedMessage.filterNotNull().collect { message ->
            tappedMessage.value = null
            navController.openMessage(message)
        }
    }
}

@Composable
fun KamerplanterApp(
    discoveries: Flow<Unit> = emptyFlow(),
    tappedMessage: MutableStateFlow<Message?> = remember { MutableStateFlow(null) },
) {
    val navController = rememberNavController()
    OpenTappedMessages(tappedMessage, navController)
    // A scanned `/connect` link has to land where it can be acted on, and Settings owns the
    // connection flow. This listens to *arrivals* rather than to the link itself: the link is
    // consumed by the screen that shows the offer, and its collector outlives this one — it
    // keeps running while the app is backgrounded. Sharing the value would mean the screen took
    // it before this ever saw it, leaving the user on whichever tab they were on with the offer
    // invisible behind Settings.
    LaunchedEffect(discoveries) {
        discoveries.collect { navController.navigateToTab(TopLevelDestination.SETTINGS) }
    }
    Scaffold(
        bottomBar = { KamerplanterNavigationBar(navController) },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.CAPTURE.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopLevelDestination.CAPTURE.route) {
                MicroscopeScreen(
                    onIdentifyPest = { navController.navigate(PEST_DETECTION_ROUTE) },
                )
            }
            // Not a tab: it is an action taken on a capture rather than a place, and it is
            // entered from the Capture tab today and from a plant tomorrow (#10). Reached by
            // an ordinary push, so Back returns to whichever of those it came from.
            composable(PEST_DETECTION_ROUTE) {
                PestDetectionScreen(
                    onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
                )
            }
            composable(
                route = PEST_DETECTION_FOR_PLANT_ROUTE,
                arguments = listOf(navArgument(PLANT_KEY_ARG) { type = NavType.StringType }),
            ) {
                PestDetectionScreen(
                    onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
                )
            }
            agendaDestinations(navController)
            composable(
                route = MESSAGE_ROUTE,
                arguments = listOf(navArgument(MESSAGE_ARG) { type = NavType.StringType }),
            ) { entry ->
                entry.arguments?.getString(MESSAGE_ARG)?.let(Message::fromJson)?.let { message ->
                    MessageScreen(
                        message = message,
                        onBack = { navController.popBackStack() },
                        onOpenPlant = { navController.navigate("plants/$it") },
                    )
                }
            }
            plantDestinations(navController)
            composable(TopLevelDestination.SETTINGS.route) { SettingsScreen() }
        }
    }
}

/** What there is to do: "Today" and the calendar. A plant opened from either is pushed onto it. */
private fun NavGraphBuilder.agendaDestinations(navController: NavHostController) {
    composable(TopLevelDestination.TODAY.route) {
        TodayScreen(
            onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
            // Pushed onto this tab, so Back from the plant returns to what is due.
            onOpenPlant = { navController.navigate("plants/$it") },
        )
    }
    composable(TopLevelDestination.CALENDAR.route) {
        CalendarScreen(
            onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
            // Pushed onto this tab, so Back from the plant returns to the day left here.
            onOpenPlant = { navController.navigate("plants/$it") },
        )
    }
}

/**
 * The Plants tab and what hangs off it: a plant's page, and the form that adds one. Together
 * because they share the plant-detail route, which both the list and the form navigate to.
 */
private fun NavGraphBuilder.plantDestinations(navController: NavHostController) {
    composable(TopLevelDestination.PLANTS.route) {
        PlantsScreen(
            // The disconnected and credential-rejected states both point here: the
            // list cannot fix either, and Settings is where a connection is made.
            onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
            onOpenPlant = { navController.navigate("plants/$it") },
            onAddPlant = { navController.navigate(PLANT_CAPTURE_ROUTE) },
        )
    }
    composable(PLANT_CAPTURE_ROUTE) {
        PlantCaptureScreen(
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
            // The form is done with: Back from the new plant's page returns to the
            // list, not to a form that would create the plant a second time (R32).
            onCreated = { key ->
                navController.navigate("plants/$key") {
                    popUpTo(PLANT_CAPTURE_ROUTE) { inclusive = true }
                }
            },
        )
    }
    composable(
        route = PLANT_DETAIL_ROUTE,
        arguments = listOf(
            navArgument(PlantDetailViewModel.PLANT_KEY_ARG) { type = NavType.StringType },
        ),
    ) {
        PlantDetailScreen(
            onBack = { navController.popBackStack() },
            // Pushed, not swapped: Back from the camera returns to the plant it was
            // opened for, which is where the finding belongs.
            onDetectPests = { navController.navigate("pest-detection/$it") },
        )
    }
}

/**
 * Switches tabs the same way the bottom bar does, so a jump from the Plants tab into Settings
 * leaves the back stack in the state a tap on Settings would have.
 */
internal fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Opens [message] on top of a fresh "Today", so that Back leads there and not out of the app.
 *
 * Fresh, and the message always as an entry of its own: brought back, "Today" could have the
 * plant of an earlier notification on top, and that page would be reused for this one.
 */
internal fun NavHostController.openMessage(message: Message) {
    navigate(TopLevelDestination.TODAY.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }
    // Or the tab would bring the earlier plant back later on.
    clearBackStack(TopLevelDestination.TODAY.route)
    navigate(message.route())
}

/** One line whatever the font size: five tabs leave too little room for "Einstellungen" as it is. */
@Composable
private fun TabLabel(text: String) {
    Text(
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 5.sp,
            maxFontSize = LocalTextStyle.current.fontSize,
            stepSize = 0.5.sp,
        ),
    )
}

@Composable
private fun KamerplanterNavigationBar(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = {
                    navController.navigate(destination.route) {
                        // Standard bottom-nav behaviour: single instance per tab, restore
                        // its state, and keep only the start destination on the back stack.
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(imageVector = destination.icon, contentDescription = null) },
                label = { TabLabel(stringResource(destination.labelRes)) },
            )
        }
    }
}
