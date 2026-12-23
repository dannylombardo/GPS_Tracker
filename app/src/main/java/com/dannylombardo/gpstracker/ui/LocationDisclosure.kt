package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

/**
 * Google Play's "prominent disclosure" for background location: shown in the app, right before
 * Android's own "Allow all the time" prompt, saying plainly that location is collected while the
 * app is closed, for which features, and where it goes. Keep the words "location" and "when the
 * app is closed or not in use" in it; Play's review looks for them.
 */
@Composable
internal fun BackgroundLocationDisclosure(onContinue: () -> Unit, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.MyLocation, contentDescription = null) },
        title = { Text("Record drives in the background") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Driven collects location data to record your drives automatically, " +
                        "even when the app is closed or not in use. It's used to:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "• Start recording by itself when you begin driving\n" +
                        "• Save each drive's route, distance and speed\n" +
                        "• Notice gas station stops, to offer logging a fill-up",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "GPS only runs while you're driving. Your drives stay on this phone. To spot gas stations, " +
                        "the places where a drive stopped are looked up on OpenStreetMap (you can turn this off in Settings).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "On the next screen, choose \"Allow all the time\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { uriHandler.openUri(PRIVACY_POLICY_URL) }) { Text("Read the privacy policy") }
            }
        },
        confirmButton = { TextButton(onClick = onContinue) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}
