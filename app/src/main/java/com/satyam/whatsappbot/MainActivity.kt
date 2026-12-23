package com.satyam.whatsappbot

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.satyam.whatsappbot.data.PlaceEntity
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.data.ReminderRepository
import com.satyam.whatsappbot.domain.FeedbackExport
import com.satyam.whatsappbot.domain.Recurrence
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val repository by lazy { ReminderRepository(this) }
    private var reminders by mutableStateOf<List<ReminderEntity>>(emptyList())
    private var timeEditing by mutableStateOf<ReminderEntity?>(null)
    private val setupPrefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    private var setupStatus by mutableStateOf(SetupStatus(notifications = true, accessibility = true, exactAlarms = true, battery = true))
    private var showSetup by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var showFeatures by mutableStateOf(false)
    private var showPlaces by mutableStateOf(false)
    private var places by mutableStateOf<List<PlaceEntity>>(emptyList())
    private var locationStatus by mutableStateOf(LocationStatus(allowed = true, allTheTime = true, switchedOn = true))
    private var whatsNew by mutableStateOf<List<WhatsNew.Release>>(emptyList())
    private var whatsNewTour by mutableStateOf(false)
    private var askAppreciation by mutableStateOf(false)
    private var appreciationChecked = false
    private var opening by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Transparent system bars, so the pink reaches the screen edges. The app is always light, also on a dark phone.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        // Rotating the phone or changing its settings recreates the activity; that isn't opening the app.
        opening = savedInstanceState == null
        ReminderNotifications.createChannels(this)
        AccessibilityNudge.schedule(this)
        UpdateReminder.schedule(this)
        setupStatus = readSetupStatus(this)
        showSetup = !setupPrefs.getBoolean(KEY_SETUP_FINISHED, false)
        whatsNew = unseenReleases()
        whatsNewTour = WhatsNewTour.covers(whatsNew)
        setContent {
            PromiseKeeperTheme {
                Box {
                    Screens()
                    // Covers everything, also pop-ups: those wait until it has finished.
                    if (opening) OpeningAnimation { opening = false }
                }
                // White status bar icons on the pink opening, dark ones on the light screens.
                LaunchedEffect(opening) {
                    WindowCompat.getInsetsController(window, window.decorView).run {
                        isAppearanceLightStatusBars = !opening
                        isAppearanceLightNavigationBars = !opening
                    }
                }
            }
        }
        handleIntent(intent)
        refreshReminders()
    }

    @Composable
    private fun Screens() = Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        when {
            showFeatures -> {
                BackHandler { showFeatures = false }
                FeaturesScreen(back = { showFeatures = false })
            }
            showPlaces -> {
                BackHandler { showPlaces = false }
                PlacesScreen(
                    places, reminders.filter { it.status == ReminderEntity.STATUS_WAITING_FOR_PLACE }.groupingBy { it.placeId }.eachCount(), locationStatus,
                    // Newly allowed location may let a waiting reminder start being watched.
                    refreshStatus = { locationStatus = readLocationStatus(this); PlaceWatcher.sync(this) },
                    save = { repository.savePlace(it, ::placesChanged) },
                    delete = { repository.deletePlace(it.id, ::placesChanged) },
                    back = { showPlaces = false }
                )
            }
            showSetup -> {
                // Back returns to where the guide was opened from; on first run it leaves the app.
                val finishedBefore = setupPrefs.getBoolean(KEY_SETUP_FINISHED, false)
                BackHandler(enabled = finishedBefore) { showSetup = false }
                SetupGuide(setupStatus, onFinish = ::finishSetup, back = if (finishedBefore) ({ showSetup = false }) else null)
            }
            showSettings -> {
                BackHandler { showSettings = false }
                SettingsScreen(
                    setupStatus, refreshStatus = { setupStatus = readSetupStatus(this) },
                    openSetup = { showSetup = true }, openFeatures = { showFeatures = true }, back = { showSettings = false }
                )
            }
            else -> {
                HomeScreen(
                    reminders, setupStatus, timeEditing,
                    openSetup = { showSetup = true },
                    openSettings = { showSettings = true },
                    editTime = { timeEditing = it },
                    cancelTimeEdit = { timeEditing = null },
                    delete = ::deleteReminder,
                    confirm = ::confirmReminder,
                    notPromise = ::markNotPromise,
                    noReminderNeeded = ::markNoReminderNeeded,
                    toggleAlarm = ::setAlarm,
                    restoreFalseAlarm = ::restoreFalseAlarm,
                    deleteAllExamples = ::deleteAllExamples,
                    deleteReminders = ::deleteReminders,
                    exportExamples = ::exportExamples,
                    contributeExamples = ::contributeExamples,
                    saveReminder = ::saveReminder,
                    switchRepeating = ::switchRepeating,
                    addMissed = ::addMissedPromise,
                    places = places,
                    locationReady = locationStatus.ready,
                    openPlaces = { showPlaces = true }
                )
                if (!opening) {
                    // The tour comes first; See everything new swaps it for the full list.
                    if (whatsNew.isNotEmpty() && whatsNewTour) WhatsNewTourScreen(seeAll = { whatsNewTour = false }, done = { whatsNewTour = false; whatsNew = emptyList() })
                    else if (whatsNew.isNotEmpty()) WhatsNewDialog(whatsNew) { whatsNew = emptyList() }
                    else if (askAppreciation) Appreciation.Dialog { askAppreciation = false }
                }
            }
        }
    }

    // The opening animation plays every time the app is opened, also from recents. Coming back from a screen the app
    // itself sent the user to (a permission, the browser, the share sheet) isn't opening it.
    override fun onRestart() {
        super.onRestart()
        if (!sentAway) opening = true
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        sentAway = true
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onResume() {
        super.onResume()
        sentAway = false
        onScreen = true
        setupStatus = readSetupStatus(this)
        locationStatus = readLocationStatus(this)
        WhatsappAccessibilityService.refreshWatchedApps()
        refreshReminders()
    }

    override fun onStop() {
        super.onStop()
        onScreen = false
    }

    private fun finishSetup() {
        setupPrefs.edit().putBoolean(KEY_SETUP_FINISHED, true).apply()
        showSetup = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /**
     * Release notes the user hasn't seen, marked seen straight away so they show once. A fresh install sees the setup
     * guide instead. Users updating from before this existed (setup finished, nothing stored) see this version's notes.
     */
    private fun unseenReleases(): List<WhatsNew.Release> {
        val current = packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
        val setupFinished = setupPrefs.getBoolean(KEY_SETUP_FINISHED, false)
        val lastSeen = setupPrefs.getInt(KEY_LAST_SEEN_VERSION, if (setupFinished) current - 1 else current)
        setupPrefs.edit().putInt(KEY_LAST_SEEN_VERSION, current).apply()
        return WhatsNew.since(lastSeen).filter { it.versionCode <= current }
    }

    private fun handleIntent(intent: Intent?) {
        // From the daily "switched off" notification.
        if (intent?.action == AccessibilityNudge.ACTION_OPEN_SETUP) {
            showSetup = true
            return
        }
        if (intent?.action != ReminderNotifications.ACTION_EDIT) return
        val id = intent.getLongExtra(ReminderNotifications.EXTRA_REMINDER_ID, 0L)
        if (id == 0L) return
        repository.get(id) { reminder ->
            if (reminder != null) runOnUiThread { timeEditing = reminder }
        }
    }

    private fun placesChanged() = refreshReminders()

    private fun refreshReminders() {
        repository.getPlaces { runOnUiThread { places = it } }
        // After any change: starts, updates or stops watching for a place.
        repository.getAll { PlaceWatcher.sync(this); showReminders(it) }
    }

    private fun showReminders(all: List<ReminderEntity>) {
        runOnUiThread {
            reminders = all
            // The "Enjoying Promise Keeper?" prompt: decided once per launch, never during setup or over What's new.
            if (!appreciationChecked) {
                appreciationChecked = true
                askAppreciation = !showSetup && whatsNew.isEmpty() && Appreciation.shouldAsk(this, all)
            }
        }
    }

    private fun markNotPromise(reminder: ReminderEntity) {
        ReminderNotifications.cancel(this, reminder.id)
        NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(reminder.id))
        repository.markFalseAlarm(reminder.id)
        refreshReminders()
    }

    // The alarm flag is read when the reminder fires, so nothing needs rescheduling.
    private fun setAlarm(reminder: ReminderEntity, alarm: Boolean) {
        repository.setAlarm(reminder.id, alarm)
        if (alarm && !ReminderNotifications.canShowFullScreenAlarms(this)) {
            Toast.makeText(this, "It will ring as a pop-up. Allow full-screen alarms in Settings to take over the lock screen.", Toast.LENGTH_LONG).show()
        }
        refreshReminders()
    }

    // A real promise the user doesn't want a reminder for: dismissed, not counted as a false alarm.
    private fun markNoReminderNeeded(reminder: ReminderEntity) {
        ReminderNotifications.cancel(this, reminder.id)
        NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(reminder.id))
        repository.markIgnored(reminder.id)
        refreshReminders()
    }

    private fun restoreFalseAlarm(reminder: ReminderEntity) {
        repository.restoreFromFalseAlarm(reminder.id)
        refreshReminders()
    }

    /** Delete all reminders in a tab: cancels their alarms and notifications, then removes them. */
    private fun deleteReminders(reminders: List<ReminderEntity>) {
        val notifications = NotificationManagerCompat.from(this)
        reminders.forEach {
            ReminderNotifications.cancel(this, it.id)
            notifications.cancel(ReminderNotifications.confirmationNotificationId(it.id))
            notifications.cancel(ReminderNotifications.reminderNotificationId(it.id))
        }
        repository.deleteAll(reminders.map { it.id }) { runOnUiThread { refreshReminders() } }
    }

    private fun deleteAllExamples() = repository.deleteExamples { runOnUiThread { refreshReminders() } }

    /** False alarms and missed promises as JSON, in separate lists. Message text only, never contact names. */
    private fun examplesJson(items: List<ReminderEntity>): String {
        val zone = ZoneId.systemDefault()
        val format = DateTimeFormatter.ISO_LOCAL_DATE_TIME
        fun created(item: ReminderEntity) = Instant.ofEpochMilli(item.createdAtEpochMillis).atZone(zone).toLocalDateTime().withNano(0).format(format)
        val (missed, falseAlarms) = items.partition { it.status == ReminderEntity.STATUS_MISSED_PROMISE }
        return FeedbackExport.toJson(
            falseAlarms.map { FeedbackExport.FalseAlarm(it.message, it.matchedPhrase, created(it)) },
            missed.map { FeedbackExport.Missed(it.message, created(it)) },
            appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
            exportedAt = LocalDateTime.now().withNano(0).format(format)
        )
    }

    /**
     * The easiest way to contribute: copies the export to the clipboard and opens the "Share false alarms" GitHub
     * form in the browser, where the user pastes it and submits. Nothing is sent by the app itself.
     */
    private fun contributeExamples(items: List<ReminderEntity>) {
        getSystemService(android.content.ClipboardManager::class.java)
            .setPrimaryClip(android.content.ClipData.newPlainText("Promise Keeper examples", examplesJson(items)))
        Toast.makeText(this, "Copied. In the form, long-press the box and tap Paste, then Submit.", Toast.LENGTH_LONG).show()
        openInBrowser(this, WhatsNew.FALSE_ALARMS_FORM_URL)
    }

    private fun exportExamples(items: List<ReminderEntity>) {
        val json = examplesJson(items)
        val directory = File(cacheDir, "exports").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(directory, "promise-keeper-examples-${LocalDate.now()}.json").apply { writeText(json) }
        val uri = FileProvider.getUriForFile(this, "$packageName.exports", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Promise Keeper examples")
            putExtra(
                Intent.EXTRA_TEXT,
                "${items.size} messages Promise Keeper got wrong: false alarms and missed promises. To help improve it, attach this file " +
                    "to the form at ${WhatsNew.FALSE_ALARMS_FORM_URL}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share examples"))
    }

    // Same as the notification's "Set". If the suggested time has already passed, a repeating reminder starts from its
    // next occurrence; a one-time one asks for a new time.
    private fun confirmReminder(suggested: ReminderEntity) {
        if (suggested.placeId != 0L) {
            PlaceWatcher.startedWaiting(this, suggested.id)
            repository.waitForPlace(suggested.id, suggested.title, suggested.alarm, suggested.placeId, suggested.leaving, suggested.reminderAtEpochMillis)
            NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(suggested.id))
            return refreshReminders()
        }
        var reminder = suggested
        if (reminder.reminderAtEpochMillis <= System.currentTimeMillis()) {
            val next = ReminderNotifications.nextOccurrence(reminder) ?: run { timeEditing = reminder; return }
            reminder = reminder.copy(reminderAtEpochMillis = next)
        }
        if (ReminderNotifications.schedule(this, reminder)) {
            repository.updateTimeAndSchedule(reminder.id, reminder.reminderAtEpochMillis)
            NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(reminder.id))
            refreshReminders()
        }
    }

    /** From the reminder form: a new reminder made in the app ([existing] null), or an edit of any reminder. */
    private fun saveReminder(existing: ReminderEntity?, title: String, first: LocalDateTime, repeat: Recurrence?, alarm: Boolean, place: PlaceChoice?) {
        timeEditing = null
        if (place != null) return saveAtPlace(existing, title, alarm, place.placeId, place.leaving)
        val millis = first.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val encoded = repeat?.encode().orEmpty()
        if (existing == null) {
            repository.insertPending(
                title, contact = "", ReminderEntity.MADE_IN_APP, first, title = title, alarm = alarm,
                recurrence = encoded, status = ReminderEntity.STATUS_SCHEDULED
            ) { saved ->
                runOnUiThread {
                    // Without exact alarms it would never ring; schedule() has opened that setting.
                    if (!ReminderNotifications.schedule(this, saved)) {
                        repository.delete(saved.id)
                        Toast.makeText(this, "Allow alarms & reminders, then save the reminder again.", Toast.LENGTH_LONG).show()
                    }
                    refreshReminders()
                }
            }
            return
        }
        val updated = existing.copy(title = title, alarm = alarm, recurrence = encoded, reminderAtEpochMillis = millis)
        if (ReminderNotifications.schedule(this, updated)) {
            repository.updateAndSchedule(existing.id, title, alarm, encoded, millis) { runOnUiThread { refreshReminders() } }
            NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(existing.id))
        }
    }

    private fun saveAtPlace(existing: ReminderEntity?, title: String, alarm: Boolean, placeId: Long, leaving: Boolean) {
        if (existing == null) {
            repository.insertPending(
                title, contact = "", ReminderEntity.MADE_IN_APP, LocalDateTime.now(), title = title, alarm = alarm,
                status = ReminderEntity.STATUS_WAITING_FOR_PLACE, placeId = placeId, leaving = leaving
            ) { saved ->
                PlaceWatcher.startedWaiting(this, saved.id)
                runOnUiThread { refreshReminders() }
            }
            return
        }
        ReminderNotifications.cancel(this, existing.id)
        NotificationManagerCompat.from(this).apply {
            cancel(ReminderNotifications.confirmationNotificationId(existing.id))
            cancel(ReminderNotifications.reminderNotificationId(existing.id))
        }
        // "Kal office pahunch ke" keeps waiting for tomorrow; anything else counts from now.
        val same = existing.status == ReminderEntity.STATUS_WAITING_FOR_PLACE && existing.placeId == placeId && existing.leaving == leaving
        if (!same) PlaceWatcher.startedWaiting(this, existing.id)
        val now = System.currentTimeMillis()
        val notBefore = if (existing.placeId == placeId) maxOf(existing.reminderAtEpochMillis, now) else now
        repository.waitForPlace(existing.id, title, alarm, placeId, leaving, notBefore) { runOnUiThread { refreshReminders() } }
    }

    /**
     * A promise the app didn't catch, pasted in by the user: read like a sent message into To review. A copy
     * stays on the False alarms tab as an example to export.
     */
    private fun addMissedPromise(message: String, contact: String) = thread {
        repository.keepMissedPromise(message, contact)
        val plan = MessageReminder.plan(this, message, MessageReminder.placeIn(this, message, MessageReminder.timeParser(this).parse(message, LocalDateTime.now()) != null))
        repository.insertPending(
            message, contact, ReminderEntity.MISSED, plan.time, alarm = ReminderSettings.alarmByDefault(this), recurrence = plan.repeat,
            placeId = plan.place?.placeId ?: 0L, leaving = plan.place?.leaving ?: false
        ) { runOnUiThread { refreshReminders() } }
    }

    // Off keeps the repeating reminder but cancels its alarm; on books the next occurrence from now.
    private fun switchRepeating(reminder: ReminderEntity, on: Boolean) {
        if (on) {
            val next = ReminderNotifications.nextOccurrence(reminder.copy(reminderAtEpochMillis = 0)) ?: return
            if (ReminderNotifications.schedule(this, reminder.copy(reminderAtEpochMillis = next))) repository.updateTimeAndSchedule(reminder.id, next)
        } else {
            ReminderNotifications.cancel(this, reminder.id)
            NotificationManagerCompat.from(this).cancel(ReminderNotifications.reminderNotificationId(reminder.id))
            repository.markPaused(reminder.id)
        }
        refreshReminders()
    }

    // Removes the reminder and its message from the database, its alarm, and any notification still showing it.
    private fun deleteReminder(reminder: ReminderEntity) {
        ReminderNotifications.cancel(this, reminder.id)
        NotificationManagerCompat.from(this).apply {
            cancel(ReminderNotifications.confirmationNotificationId(reminder.id))
            cancel(ReminderNotifications.reminderNotificationId(reminder.id))
        }
        repository.delete(reminder.id)
        refreshReminders()
    }

    companion object {
        /** True while the user is on a screen the app opened over itself, so coming back doesn't replay the animation. */
        private var sentAway = false
        private var onScreen = false

        /** An alarm is about to cover the app, if it's open. */
        fun alarmOpened() {
            if (onScreen) sentAway = true
        }

        private const val KEY_SETUP_FINISHED = "finished"
        private const val KEY_LAST_SEEN_VERSION = "last_seen_version"
    }
}
