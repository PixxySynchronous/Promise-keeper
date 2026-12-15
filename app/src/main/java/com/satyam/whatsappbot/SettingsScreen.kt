package com.satyam.whatsappbot

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything that can be changed, on one page. Permissions open the setup guide ([SetupGuide]). */
@Composable
fun SettingsScreen(status: SetupStatus, refreshStatus: () -> Unit, openSetup: () -> Unit, openFeatures: () -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    var alarm by remember { mutableStateOf(ReminderSettings.alarmByDefault(context)) }
    var time by remember { mutableStateOf(ReminderSettings.defaultTime(context)) }
    var pickingTime by remember { mutableStateOf(false) }
    var snooze by remember { mutableStateOf(ReminderSettings.snoozeMinutes(context)) }
    var pickingSnooze by remember { mutableStateOf(false) }
    var payments by remember { mutableStateOf(PaymentApps.isOn(context)) }
    val paymentApps = remember { PaymentApps.installedNames(context) }
    var updates by remember { mutableStateOf(UpdateReminder.isOn(context)) }
    var verifying by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        ScreenTitle("Settings", back)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PinkyCard {
                // Android lets the app switch its service off, but only the user can switch it back on.
                SettingRow(
                    if (status.accessibility) "Promise Keeper is on" else "Promise Keeper is off",
                    if (status.accessibility) "Watching WhatsApp for promises" else "Promises aren't noticed. Switch it on in Accessibility."
                ) {
                    Switch(checked = status.accessibility, onCheckedChange = { on -> if (on) openSetup() else turnOff(context, refreshStatus) })
                }
            }
            PinkyCard {
                Text("Remind me with", style = MaterialTheme.typography.titleSmall)
                Choices(listOf(false to "Notification", true to "Alarm"), alarm, { alarm = it; ReminderSettings.setAlarmByDefault(context, it) })
                Hint(
                    if (alarm) "Alarms ring even on a locked phone, until you stop or snooze them (up to 10 minutes)."
                    else "For new reminders. You can change any single one by tapping it."
                )
                if (alarm && !status.fullScreenAlarms) {
                    Hint("Your phone asks separately before alarms can fill a locked screen. Without it they still ring, as a pop-up.")
                    SoftButton("Allow full-screen alarms", {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
                    })
                }
                SettingRow("Usual reminder time", "When you name a day but no time, like \"kal bhej dunga\"") {
                    SoftButton(time.format(DateTimeFormatter.ofPattern(if (time.minute == 0) "h a" else "h:mm a", Locale.getDefault())), { pickingTime = true })
                }
                SettingRow("Snooze for", "The Snooze button on reminders and alarms") {
                    SoftButton(Snooze.label(snooze), { pickingSnooze = true })
                }
            }
            PinkyCard {
                val apps = if (paymentApps.isEmpty()) "a UPI or bank app" else "${paymentApps.joinToString(", ")} or a common bank app"
                SettingRow("Switch off for payment apps", "Turns itself off when you open $apps, as some won't work next to it. A notification stays until you turn it back on.") {
                    Switch(checked = payments, onCheckedChange = { payments = it; PaymentApps.setOn(context, it) })
                }
                SettingRow("New version reminders", "About once a month") {
                    Switch(checked = updates, onCheckedChange = { updates = it; UpdateReminder.setOn(context, it) })
                }
            }
            PinkyCard {
                SettingRow("Permissions and setup", if (status.allDone) "All allowed" else "Something needs fixing", openSetup) { Forward() }
                SettingRow("What it can do", "All features, new versions and sharing", openFeatures) { Forward() }
                SettingRow("Check the privacy yourself", "The app has no internet access", { verifying = true }) { Forward() }
            }
        }
    }
    if (pickingTime) TimeDialog("Usual reminder time", "When a message has a day but no time, remind me at:", time, {
        time = it
        ReminderSettings.setDefaultTime(context, it)
        // The daily "switched off" check runs at this time too.
        AccessibilityNudge.schedule(context)
        pickingTime = false
    }, { pickingTime = false })
    if (pickingSnooze) AlertDialog(
        onDismissRequest = { pickingSnooze = false },
        title = { Text("Snooze for") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Snooze on a reminder also offers 1 hour and tomorrow. The alarm screen can pick a time too.", style = MaterialTheme.typography.bodyMedium)
                Snooze.LENGTHS.chunked(3).forEach { row ->
                    Choices(row.map { it to Snooze.label(it) }, snooze, { snooze = it; ReminderSettings.setSnoozeMinutes(context, it); pickingSnooze = false })
                }
            }
        },
        confirmButton = { TextButton(onClick = { pickingSnooze = false }) { Text("Close") } }
    )
    if (verifying) VerifyPrivacyDialog { verifying = false }
}

private fun turnOff(context: Context, refreshStatus: () -> Unit) {
    if (WhatsappAccessibilityService.turnOff()) {
        // Android updates the enabled-services setting just after the service unbinds.
        Handler(Looper.getMainLooper()).postDelayed(refreshStatus, 500)
    } else {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Forward() = Icon(PinkyIcons.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * Settings → Check the privacy yourself: two checks anyone can do. Android's Permissions screen doesn't list internet access
 * for any app, so the checks are data used (always 0 B) and the public manifest, which has no INTERNET permission.
 */
@Composable
fun VerifyPrivacyDialog(dismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Check it yourself") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Promise Keeper never asks Android for internet access, so Android itself stops it from going online. " +
                        "Your messages are read and processed only on this phone.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("1. It has never used any data", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Tap Open app info, then Mobile data (or Data usage, depending on your phone). It shows 0 B used, on mobile data and Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("2. Read the code", style = MaterialTheme.typography.titleSmall)
                Text(
                    "All of Promise Keeper's code is public. Its list of permissions (AndroidManifest.xml) has no INTERNET line. Anyone can check, or build the app from the code.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SelectionContainer {
                    Text(MANIFEST_URL, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) { Text("Open app info") }
                TextButton(onClick = { openInBrowser(context, MANIFEST_URL) }) { Text("See the code on GitHub") }
                TextButton(onClick = dismiss) { Text("OK") }
            }
        }
    )
}

private const val MANIFEST_URL = "https://github.com/PixxySynchronous/Promise-keeper/blob/main/app/src/main/AndroidManifest.xml"
