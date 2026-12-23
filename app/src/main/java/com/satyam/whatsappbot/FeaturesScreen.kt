package com.satyam.whatsappbot

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private data class Feature(val title: String, val text: String, val examples: String = "")

/** Everything the app can do: shown on the Features page (Settings → What it can do). Keep in step with the README. */
private val FEATURES = listOf(
    Feature("Notices your promises", "Promise something in WhatsApp and you're offered a reminder. English, Hinglish and Hindi.", "\"kal bhej dunga\" · \"I'll call you at 5\" · \"मैं कल भेज दूंगी\""),
    Feature("Private", "No internet permission. It reads only the WhatsApp messages you send, on this phone."),
    Feature("Understands times and dates", "However you type them.", "\"tomorrow\" · \"by EOD\" · \"in 10 mins\" · \"5 baje\" · \"1 o clock\" · \"8.30pm\" · \"28 May\""),
    Feature("Reminder on purpose", "Start with the word reminder and you always get one. In your own chat, any note with a time works.", "\"Reminder: pay rent on 1/11\" · \"wish her good morning every day at 10 am\""),
    Feature("Repeating reminders", "Say how often and it repeats.", "\"har somvar mandir jaunga\" · \"roz subah 7 baje walk karunga\""),
    Feature("Reminders at a place", "Save a place, then say you'll do something when you reach or leave it. Your location never leaves the phone.", "\"I'll do it once I reach gym\" · \"ghar pahunch ke karunga\" · \"I'll call when I leave office\" · \"nikalte hi bhejta hu\""),
    Feature("Add a promise it missed", "Paste it under False alarms → Paste a missed promise."),
    Feature("Birthdays and bills repeat by themselves", "Birthdays every year, rent and bills every month.", "\"Piyush birthday 28 May\" · \"pay rent on the 1st\""),
    Feature("Make your own reminders", "Tap New reminder. Tap any reminder to change it."),
    Feature("Notification or alarm", "An alarm rings until you stop it, even on a locked phone."),
    Feature("Default reminder time", "Used when a message names a day but no time. Change it in Settings."),
    Feature("Bank and UPI apps", "Some won't work next to Promise Keeper, so it switches off when you open one and reminds you to turn it back on."),
    Feature("Teach it", "Skip → Not a promise moves a message to False alarms. Export those to improve detection for everyone.")
)

@Composable
fun FeaturesScreen(back: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val versionCode = remember { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt() }
    var showWhatsNew by remember { mutableStateOf(false) }
    var showTour by remember { mutableStateOf(false) }
    val notes = WhatsNew.releases.filter { it.versionCode <= versionCode }.sortedByDescending { it.versionCode }

    Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        ScreenTitle("What it can do", back)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PinkyCard {
                Text("Version $versionName", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                // Shown as text too, so it can be copied if no browser opens.
                SelectionContainer {
                    Text(WhatsNew.RELEASES_URL, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { openReleasesPage(context) }) { Text("Open releases page") }
                if (notes.isNotEmpty()) OutlinedButton(onClick = { showWhatsNew = true }) { Text("What's new in this version") }
                if (WhatsNewTour.covers(notes)) OutlinedButton(onClick = { showTour = true }) { Text("Watch the 2.0 tour") }
                Text("Get notified of new versions", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "By email: on GitHub, tap Watch → Custom → Releases. Or use the feed:",
                    style = MaterialTheme.typography.bodySmall
                )
                SelectionContainer {
                    Text(WhatsNew.RELEASES_FEED_URL, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            PinkyCard {
                Text("Like Promise Keeper?", style = MaterialTheme.typography.titleMedium)
                Text(
                    "A star on GitHub works like a rating.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { openInBrowser(context, Appreciation.REPO_URL) }) { Text("Star on GitHub") }
                    OutlinedButton(onClick = { Appreciation.shareWithFriend(context) }) { Text("Share") }
                }
            }
            FEATURES.forEach { feature ->
                PinkyCard(spacing = 4) {
                    Text(feature.title, style = MaterialTheme.typography.titleMedium)
                    Text(feature.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (feature.examples.isNotEmpty()) Text(feature.examples, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    if (showTour) WhatsNewTourScreen(seeAll = { showTour = false; showWhatsNew = true }, done = { showTour = false }, withOpening = true)
    if (showWhatsNew) WhatsNewDialog(notes) { showWhatsNew = false }
}

fun openReleasesPage(context: Context) = openInBrowser(context, WhatsNew.RELEASES_URL)

/** Opens [url] in the phone's browser, only when the user taps; the app itself has no internet access. */
fun openInBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found. Open $url in a browser instead.", Toast.LENGTH_LONG).show()
    }
}
