package com.satyam.whatsappbot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * What's new, shown once after an update. Add an entry for every release users should hear about; versionCode
 * must match app/build.gradle.kts.
 */
object WhatsNew {
    data class Release(val versionCode: Int, val versionName: String, val changes: List<String>)

    /** Opened in the phone's browser; the app itself still has no internet access. */
    const val RELEASES_URL = "https://github.com/PixxySynchronous/Promise-keeper/releases"

    /** Atom feed of new releases, for feed readers; no account needed. */
    const val RELEASES_FEED_URL = "https://github.com/PixxySynchronous/Promise-keeper/releases.atom"

    /** The "Share false alarms" form, .github/ISSUE_TEMPLATE/false-alarms.yml. */
    const val FALSE_ALARMS_FORM_URL = "https://github.com/PixxySynchronous/Promise-keeper/issues/new?template=false-alarms.yml"

    val releases = listOf(
        Release(
            14, "2.0.0", listOf(
                "A new look, a new icon and an opening animation: two hands make a pinky promise. Tap the animation to skip it.",
                "Simpler screens: tap an active reminder to see its details, change it or delete it, and swipe between the tabs. There's less to read, settings are on one page, and the feature list and privacy check moved there.",
                "A short tour of what's new plays once after updating. Watch it again in Settings → What it can do.",
                "Reminders at a place: save Gym, Home or Office with the pin button at the top, then write \"I'll do it once I reach gym\" or \"ghar pahunch ke karunga\". You're reminded when you get there.",
                "Leaving works too: \"I'll call when I leave office\" or \"ghar se nikal ke karunga\" reminds you as you leave. \"When I leave\" on its own means wherever you are when you say it.",
                "New reminder and Edit can use a place instead of a time too, for arriving or leaving.",
                "Up late? Until 6 AM, \"tomorrow\" means the day that just started: at 3 AM, \"tomorrow 5 pm\" is 5 PM today. Change the hour in Settings → New day starts at.",
                "Swiping a reminder away now counts as Done, so it no longer stays in the app.",
                "Snooze your way: tap Snooze on a reminder for 1 hour, your own length (set it in Settings → Snooze for) or tomorrow. The alarm screen can also pick a time.",
                "Missed a promise? On False alarms, tap Paste a missed promise and paste the message. It's read like one Promise Keeper caught and goes to To review. It also stays under Missed promises, and Export shares those and your false alarms in separate lists.",
                "Places need location set to Allow all the time. It's checked only while a reminder is waiting for a place, and it never leaves your phone.",
                "Payment apps: when you open a UPI or bank app, Promise Keeper now switches itself off, and a notification reminds you to turn it back on, then once a day until you do. If your payment apps never complain, turn this off in Settings → Switch off for payment apps. Bank app not found? Tick it in Settings → Payment apps.",
                "No \"I\" needed: \"will finish it by friday\" and \"gonna call her at 6\" are promises too.",
                "Fewer false alarms: \"6 baje uth ja\", \"ab utha hu\", \"fadd dunga\" and \"cuz ill\" are no longer taken as promises. \"ill\" meaning sick is told apart from \"I'll\"."
            )
        ),
        Release(
            13, "1.4.3", listOf(
                "About once a month, a quiet notification suggests checking for a new version, so you don't miss fixes and features. Turn it off in Settings → New version reminders.",
                "More ways to hear about new versions are on the Features page: email from GitHub (Watch → Releases) or the releases feed."
            )
        ),
        Release(
            12, "1.4.2", listOf(
                "📋 Repeating to-dos are caught: \"Need to do leetcode daily\", \"daily leetcode karna hai\", \"har sunday ghar call karna hai\".",
                "🔔 If Promise Keeper gets switched off, you're reminded a couple of minutes later, then once a day until it's back on."
            )
        ),
        Release(
            11, "1.4.1", listOf(
                "📝 Notes to yourself: in your own chat (Message yourself), any note with a time or repeat becomes a reminder, like \"wish her good morning every day at 10 am\".",
                "🗣️ More English promises caught: \"I'll …\", \"I'm going to …\" or \"we'll …\" with a time, like \"I'll wish her good morning every day at 10 am\".",
                "Fewer false alarms: \"I'll think about it\" is no longer taken as a promise."
            )
        ),
        Release(
            10, "1.4.0", listOf(
                "🔁 Repeating reminders: every day, every week (pick the days), every month or every year. Each has an on/off switch on its card.",
                "From WhatsApp too: \"har somvar mandir jaunga\", \"roz subah 7 baje walk karunga\", \"Reminder: pay rent on the 1st of every month\".",
                "🎂 Birthdays and anniversaries repeat every year on their own, and rent, EMI or bills \"on the 1st\" every month.",
                "📅 Dates like \"28 May\", \"May 28th\" and \"28 May 2027\" are understood.",
                "➕ New reminder button: make a reminder yourself, once or repeating. Edit on any reminder can make it repeat too.",
                "🔔 If Promise Keeper is switched off in Accessibility, for example for a bank app, you get a reminder once a day to turn it back on.",
                "🕙 Times are understood however you type them: \"1 o clock\", \"1oclock\", \"8.30pm\", \"8:30 P.M.\", \"5 bje\".",
                "Fewer false alarms: \"k lemme play\", \"I completed…\" and \"K I'm in\" style messages are no longer flagged.",
                "✨ The home screen shows what the app can do. Tap it for all features and the version.",
                "🛡️ Tap Verify under the title to check for yourself that nothing leaves your phone.",
                "📤 Sharing false alarms is now one tap: Export → Copy & open GitHub form."
            )
        )
    )

    /** Releases newer than [lastSeenCode], newest first. */
    fun since(lastSeenCode: Int) = releases.filter { it.versionCode > lastSeenCode }.sortedByDescending { it.versionCode }
}

@Composable
fun WhatsNewDialog(releases: List<WhatsNew.Release>, dismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("What's new in ${releases.first().versionName}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                releases.forEachIndexed { index, release ->
                    if (index > 0) Text(release.versionName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    release.changes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
                // Shown as text too, so it can be copied if no browser opens.
                SelectionContainer {
                    Text("Full notes: ${WhatsNew.RELEASES_URL}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("OK") } },
        dismissButton = {
            TextButton(onClick = { openReleasesPage(context) }) { Text("Read more") }
        }
    )
}
