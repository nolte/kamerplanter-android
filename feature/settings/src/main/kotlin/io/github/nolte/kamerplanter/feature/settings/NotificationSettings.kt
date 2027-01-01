package io.github.nolte.kamerplanter.feature.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.nolte.kamerplanter.core.notifications.NotificationControl
import io.github.nolte.kamerplanter.core.notifications.NotificationStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val control: NotificationControl,
) : ViewModel() {

    /** `null` until it was read, so the switch does not appear off for a moment. */
    val status: StateFlow<NotificationStatus?> =
        control.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    fun switch(on: Boolean) {
        viewModelScope.launch { control.switch(on) }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}

/** What the section can do besides being switched. */
internal class NotificationActions(
    val onSwitch: (Boolean) -> Unit,
    val onOpenSystemSettings: () -> Unit,
    /** The way to local network access, or `null` while Android does not withhold it. */
    val localNetwork: PermissionActions?,
    /** The way to the app's data usage, or `null` while Android does not restrict it. */
    val onOpenDataUsage: (() -> Unit)?,
)

/**
 * The notification switch, wired to Android's permission.
 *
 * Switching on is the only thing that asks for it (R4). Refused or withdrawn, the section says
 * so and leads to the system settings instead of asking again (R32).
 */
@Composable
internal fun NotificationSettings(
    isConnected: Boolean,
    localNetwork: PermissionActions?,
    viewModel: NotificationSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val status by viewModel.status.collectAsStateWithLifecycle()
    var isBlocked by remember { mutableStateOf(context.blocksNotifications()) }
    var isDataRestricted by remember { mutableStateOf(context.restrictsBackgroundData()) }
    // The system settings change both without telling the app.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isBlocked = context.blocksNotifications()
        isDataRestricted = context.restrictsBackgroundData()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        isBlocked = context.blocksNotifications()
    }

    status?.let {
        NotificationSection(
            status = it,
            isConnected = isConnected,
            isBlocked = isBlocked,
            actions = NotificationActions(
                onSwitch = { on ->
                    viewModel.switch(on)
                    if (on && isBlocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onOpenSystemSettings = { context.openNotificationSettings() },
                localNetwork = localNetwork,
                onOpenDataUsage = if (isDataRestricted) context::openDataUsage else null,
            ),
        )
    }
}

/**
 * The switch, and below it whatever keeps it from doing what it says.
 *
 * Without a connection there is nothing to switch. All that is left to say then is that the
 * instance ended the sign-in, if that is why there is none.
 */
@Composable
internal fun NotificationSection(
    status: NotificationStatus,
    isConnected: Boolean,
    isBlocked: Boolean,
    actions: NotificationActions,
) {
    if (!isConnected) {
        if (status.isOn && status.isRefused) Problem(stringResource(R.string.settings_notifications_refused))
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = status.isOn, role = Role.Switch, onValueChange = actions.onSwitch),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_notifications_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.settings_notifications_body),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            // The row is what is tapped and read out.
            Switch(checked = status.isOn, onCheckedChange = null)
        }
        if (status.isOn) {
            NotificationProblems(status, isBlocked, actions)
            Text(text = status.lastCheckLabel(), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NotificationProblems(status: NotificationStatus, isBlocked: Boolean, actions: NotificationActions) {
    if (status.isRefused) Problem(stringResource(R.string.settings_notifications_refused))
    if (isBlocked) {
        Problem(
            text = stringResource(R.string.settings_notifications_blocked),
            actionLabel = stringResource(R.string.settings_notifications_open_system),
            onAction = actions.onOpenSystemSettings,
        )
    }
    // Only once a check went unanswered. Whether an address needs the permission cannot be
    // told from the address (R35).
    val localNetwork = actions.localNetwork
    if (status.isUnreachable && localNetwork != null) {
        Problem(
            text = stringResource(R.string.settings_failed_local_network),
            actionLabel = stringResource(
                if (localNetwork.canAsk) {
                    R.string.settings_grant_local_network
                } else {
                    R.string.settings_open_app_settings
                },
            ),
            onAction = if (localNetwork.canAsk) localNetwork.onRequest else localNetwork.onOpenSettings,
        )
    }
    // By the outcome as well: on an unmetered network the restriction does no harm (R36).
    if (status.isUnreachable && actions.onOpenDataUsage != null) {
        Problem(
            text = stringResource(R.string.settings_notifications_data_restricted),
            actionLabel = stringResource(R.string.settings_notifications_open_data_usage),
            onAction = actions.onOpenDataUsage,
        )
    }
}

@Composable
private fun Problem(text: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (actionLabel != null) {
        TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** When the instance last answered, so that a silent outage can be noticed (R34). */
@Composable
private fun NotificationStatus.lastCheckLabel(): String = lastCheckMillis?.let {
    val time = DateUtils.formatDateTime(
        LocalContext.current,
        it,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
    stringResource(R.string.settings_notifications_last_check, time)
} ?: stringResource(R.string.settings_notifications_no_check)

private fun Context.blocksNotifications(): Boolean = !NotificationManagerCompat.from(this).areNotificationsEnabled()

private fun Context.openNotificationSettings() = startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** Whether Android keeps this app off metered networks in the background: for itself or by Data Saver. */
internal fun Context.restrictsBackgroundData(): Boolean =
    getSystemService(ConnectivityManager::class.java).restrictBackgroundStatus ==
        ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED

/** The app's own data usage, where both restrictions are lifted. Not every phone has that page. */
private fun Context.openDataUsage() {
    val app = "package:$packageName".toUri()
    try {
        startActivity(
            Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, app)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
