package io.github.nolte.kamerplanter.feature.plants.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nolte.kamerplanter.core.notifications.Message
import io.github.nolte.kamerplanter.core.notifications.wording
import io.github.nolte.kamerplanter.feature.plants.R

/**
 * One message in full, where the app has no better place to lead a tap (R20).
 *
 * Shows what the notification carried and asks the instance nothing: the message may be gone
 * there by now, and it still says what the user tapped on. There is no list of others by
 * decision.
 */
@Composable
fun MessageScreen(
    message: Message,
    onBack: () -> Unit,
    onOpenPlant: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wording = message.wording(LocalContext.current)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.message_back),
            )
        }
        Text(text = wording.title, style = MaterialTheme.typography.headlineSmall)
        // The app's short wording first, then whatever the instance's own sentence adds.
        listOf(wording.text, message.body).filter { it.isNotBlank() }.distinct().forEach {
            Text(text = it, style = MaterialTheme.typography.bodyLarge)
        }
        message.plantKey?.let { plantKey ->
            Button(onClick = { onOpenPlant(plantKey) }) { Text(stringResource(R.string.message_open_plant)) }
        }
    }
}
