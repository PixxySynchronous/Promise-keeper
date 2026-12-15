package com.satyam.whatsappbot

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.satyam.whatsappbot.data.ReminderDatabase
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.data.placeWhen
import com.satyam.whatsappbot.domain.ManualReminder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReminderNotifications {
    const val ACTION_SET = "com.satyam.whatsappbot.action.SET"
    const val ACTION_EDIT = "com.satyam.whatsappbot.action.EDIT"
    const val ACTION_IGNORE = "com.satyam.whatsappbot.action.IGNORE"
    const val ACTION_NOT_PROMISE = "com.satyam.whatsappbot.action.NOT_PROMISE"
    const val ACTION_SKIP = "com.satyam.whatsappbot.action.SKIP"
    const val ACTION_BACK = "com.satyam.whatsappbot.action.BACK"
    const val ACTION_FIRE = "com.satyam.whatsappbot.action.FIRE"
    const val ACTION_DONE = "com.satyam.whatsappbot.action.DONE"
    const val ACTION_SNOOZE = "com.satyam.whatsappbot.action.SNOOZE"
    const val ACTION_IN_AN_HOUR = "com.satyam.whatsappbot.action.IN_AN_HOUR"
    const val ACTION_NEXT_VISIT = "com.satyam.whatsappbot.action.NEXT_VISIT"
    const val EXTRA_REMINDER_ID = "reminder_id"
    /** What set the alarm off, if a place did: "You're at Gym", "You left". */
    const val EXTRA_PLACE_EVENT = "place_event"
    const val CHANNEL_CONFIRMATION = "commitment_confirmation"
    const val CHANNEL_REMINDER = "reminder"
    // Channel sound can't change after creation, hence a separate channel for alarms.
    const val CHANNEL_ALARM = "alarm_v1"
    const val ACTION_SNOOZE_SHORT = "com.satyam.whatsappbot.action.SNOOZE_SHORT"
    /** Snooze for [EXTRA_MINUTES]: the usual length, as it was when the notification was shown. */
    const val ACTION_SNOOZE_USUAL = "com.satyam.whatsappbot.action.SNOOZE_USUAL"
    const val ACTION_SNOOZE_TOMORROW = "com.satyam.whatsappbot.action.SNOOZE_TOMORROW"
    /** Snooze until [EXTRA_UNTIL], from the alarm screen and the snooze menu. */
    const val ACTION_SNOOZE_UNTIL = "com.satyam.whatsappbot.action.SNOOZE_UNTIL"
    const val EXTRA_MINUTES = "minutes"
    /** Turns a ringing reminder's notification into its snooze choices. */
    const val ACTION_SNOOZE_MENU = "com.satyam.whatsappbot.action.SNOOZE_MENU"
    const val EXTRA_UNTIL = "until"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_CONFIRMATION, "Commitment confirmations", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_REMINDER, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders set to ring as an alarm"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 400, 800, 400, 800)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    /**
     * The suggestion notification. Android shows at most three buttons, so a detected suggestion offers Set / Edit time /
     * Skip; with [askWhy] the same notification instead asks why it was skipped, because only "Not a promise" should
     * count as a false alarm ("No reminder needed" means it was a promise the user doesn't want reminding about).
     * Reminders asked for with the "reminder" keyword look the same, but their Skip dismisses straight away: the user
     * asked for them, so there is no false alarm to learn from.
     */
    fun showConfirmation(context: Context, reminder: ReminderEntity, askWhy: Boolean = false) {
        createChannels(context)
        val manual = reminder.matchedPhrase == ManualReminder.MATCHED_PHRASE
        // The title is the message itself, or for keyword reminders the text after "reminder".
        // "Remind you at Gym?" for arriving, "Remind you when you leave Gym?" for leaving.
        val name = placeName(context, reminder)
        val place = reminder.placeWhen(name)?.let { if (reminder.leaving) it else "at $name" }
        val whenText = place?.let {
            // "Kal office pahunch ke": arrivals count from that day.
            val start = Instant.ofEpochMilli(reminder.reminderAtEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            val from = when {
                !start.isAfter(LocalDate.now()) -> ""
                start == LocalDate.now().plusDays(1) -> " from tomorrow"
                else -> " from " + DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(start)
            }
            "$it$from"
        } ?: reminder.repeat?.describe()?.replaceFirstChar { it.lowercase() } ?: shortTime(reminder.reminderAtEpochMillis)
        val text = reminder.title + reminder.toContact
        val builder = NotificationCompat.Builder(context, CHANNEL_CONFIRMATION)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
        if (askWhy) {
            val why = "\"${reminder.message}\"\nWas this a promise? Your answer helps Promise Keeper learn."
            builder.setContentTitle("Why skip it?")
                .setContentText(why)
                .setStyle(NotificationCompat.BigTextStyle().bigText(why))
                .addAction(action(context, ACTION_NOT_PROMISE, reminder.id, "Not a promise"))
                .addAction(action(context, ACTION_IGNORE, reminder.id, "No reminder needed"))
                .addAction(action(context, ACTION_BACK, reminder.id, "Back"))
        } else {
            builder.setContentTitle("Remind you $whenText?")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .addAction(action(context, ACTION_SET, reminder.id, "Set"))
                .addAction(editAction(context, reminder.id))
                .addAction(action(context, if (manual) ACTION_IGNORE else ACTION_SKIP, reminder.id, "Skip"))
        }
        NotificationManagerCompat.from(context).notify(confirmationNotificationId(reminder.id), builder.build())
    }

    /** The heading of a reminder going off: "call after class", "You're at Gym: send the video". */
    private fun heading(reminder: ReminderEntity, placeEvent: String?) =
        (if (placeEvent == null) "" else "$placeEvent: ") + reminder.title

    /**
     * Under the heading, who it's for ("To Riya"), or nothing for a reminder made in the app. A heading only shows
     * one line, so a long one is written out in full when expanded.
     */
    private fun NotificationCompat.Builder.headingAndContact(heading: String, reminder: ReminderEntity) = apply {
        val to = if (reminder.contact.isBlank()) null else "To ${reminder.contact}"
        setContentTitle(heading)
        setContentText(to)
        if (heading.length > 38) setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(heading, to).joinToString("\n")))
    }

    /** "today at 5 PM", "tomorrow at 10:30 AM", "Mon 21 Dec, 10 AM": short enough for the heading of a closed notification. */
    private fun shortTime(epochMillis: Long): String {
        val time = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val today = LocalDate.now()
        val clock = DateTimeFormatter.ofPattern(if (time.minute == 0) "h a" else "h:mm a", Locale.getDefault()).format(time)
        return when {
            time.toLocalDate() == today -> "today at $clock"
            time.toLocalDate() == today.plusDays(1) -> "tomorrow at $clock"
            else -> DateTimeFormatter.ofPattern(if (time.year == today.year) "EEE d MMM" else "d MMM yyyy", Locale.getDefault()).format(time) + ", $clock"
        }
    }

    /** Right after setting "once I reach home" while already home: wait for the next visit, or use a time instead? */
    fun askAlreadyThere(context: Context, reminder: ReminderEntity, place: String) {
        createChannels(context)
        val text = "${reminder.title}${reminder.toContact}\nRemind you in an hour, or on your next visit? Skip removes the reminder."
        val notification = NotificationCompat.Builder(context, CHANNEL_CONFIRMATION)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .setContentTitle("You're already at $place")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(action(context, ACTION_IN_AN_HOUR, reminder.id, "In 1 hour"))
            .addAction(action(context, ACTION_NEXT_VISIT, reminder.id, "Next visit"))
            .addAction(action(context, ACTION_IGNORE, reminder.id, "Skip"))
            .build()
        NotificationManagerCompat.from(context).notify(confirmationNotificationId(reminder.id), notification)
    }

    /** Reads the database, so call off the main thread, like everything that shows a suggestion. */
    private fun placeName(context: Context, reminder: ReminderEntity): String? =
        if (reminder.placeId == 0L) null else ReminderDatabase.get(context).placeDao().findAll().firstOrNull { it.id == reminder.placeId }?.name

    /** [placeEvent]: "You're at Gym" or "You left", when a place is what set it off. */
    /**
     * Done and Snooze. [snoozing] shows the same notification with the snooze choices instead, after Snooze is tapped:
     * 1 hour, the usual length from Settings, or tomorrow at the usual reminder time.
     */
    fun showReminder(context: Context, reminder: ReminderEntity, placeEvent: String? = null, snoozing: Boolean = false) {
        createChannels(context)
        if (reminder.alarm) return showAlarm(context, reminder, placeEvent, snoozing)
        val heading = heading(reminder, placeEvent)
        val done = action(context, ACTION_DONE, reminder.id, "Done")
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .headingAndContact(heading, reminder)
            .setAutoCancel(false)
            // Showing the snooze choices isn't a new reminder, so it doesn't ring again.
            .setOnlyAlertOnce(snoozing)
            // Swiping it away is the same as Done, so it doesn't stay behind in the app.
            .setDeleteIntent(done.actionIntent)
            .apply { reminderActions(context, reminder.id, placeEvent, done, snoozing).forEach(::addAction) }
            .build()
        NotificationManagerCompat.from(context).notify(reminderNotificationId(reminder.id), notification)
    }

    /**
     * Rings like an alarm clock: alarm sound at alarm volume, repeating (FLAG_INSISTENT) until Stop or Snooze, for at
     * most 10 minutes. On a locked phone the full-screen intent opens [AlarmActivity]; otherwise it shows as a heads-up.
     */
    private fun showAlarm(context: Context, reminder: ReminderEntity, placeEvent: String?, snoozing: Boolean) {
        val fullScreen = PendingIntent.getActivity(
            context,
            alarmRequestCode(reminder.id) + 1,
            Intent(context, AlarmActivity::class.java).putExtra(EXTRA_REMINDER_ID, reminder.id).putExtra(EXTRA_PLACE_EVENT, placeEvent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            pendingFlags()
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .headingAndContact(heading(reminder, placeEvent), reminder)
            .setOnlyAlertOnce(snoozing)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(10 * 60 * 1000L)
            .apply { reminderActions(context, reminder.id, placeEvent, action(context, ACTION_DONE, reminder.id, "Stop"), snoozing).forEach(::addAction) }
            .build()
            .apply { flags = flags or Notification.FLAG_INSISTENT }
        NotificationManagerCompat.from(context).notify(reminderNotificationId(reminder.id), notification)
    }

    /** Android 14+ asks the user separately for full-screen alarms; without it the alarm still rings as a heads-up. */
    fun canShowFullScreenAlarms(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun schedule(context: Context, reminder: ReminderEntity): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            // Android blocks activity starts from receivers; the health banner covers that case.
            if (context is Activity) {
                context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
            return false
        }
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(context, alarmRequestCode(reminder.id), intent, pendingFlags())
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.reminderAtEpochMillis, pendingIntent)
        return true
    }

    /**
     * A repeating reminder's next occurrence after now, or after its current time if that is later, so an alarm that
     * fires a moment early is not booked for the same occurrence again. Null for one-time reminders.
     */
    fun nextOccurrence(reminder: ReminderEntity, nowMillis: Long = System.currentTimeMillis()): Long? {
        val repeat = reminder.repeat ?: return null
        val zone = ZoneId.systemDefault()
        val after = Instant.ofEpochMilli(maxOf(nowMillis, reminder.reminderAtEpochMillis)).atZone(zone).toLocalDateTime()
        return repeat.next(after).atZone(zone).toInstant().toEpochMilli()
    }

    fun cancel(context: Context, reminderId: Long) {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        context.getSystemService(AlarmManager::class.java).cancel(
            PendingIntent.getBroadcast(context, alarmRequestCode(reminderId), intent, pendingFlags())
        )
    }

    fun confirmationNotificationId(id: Long) = (id xor (id ushr 32)).toInt()
    fun reminderNotificationId(id: Long) = confirmationNotificationId(id) + 100000
    private fun alarmRequestCode(id: Long) = confirmationNotificationId(id)

    private fun action(context: Context, action: String, id: Long, title: String): NotificationCompat.Action {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_REMINDER_ID, id)
        }
        return NotificationCompat.Action.Builder(0, title, PendingIntent.getBroadcast(context, (id + action.hashCode()).toInt(), intent, pendingFlags())).build()
    }

    // Opens MainActivity directly: Android 12+ blocks starting activities from a notification's receiver.
    private fun editAction(context: Context, id: Long): NotificationCompat.Action {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_EDIT
            putExtra(EXTRA_REMINDER_ID, id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return NotificationCompat.Action.Builder(0, "Edit time", PendingIntent.getActivity(context, (id + ACTION_EDIT.hashCode()).toInt(), intent, pendingFlags())).build()
    }

    /**
     * [done] and Snooze; after Snooze, "1 hour", the usual length ("10 min") unless that's an hour too, and "Tomorrow".
     * Android allows 3 buttons.
     */
    private fun reminderActions(context: Context, id: Long, placeEvent: String?, done: NotificationCompat.Action, snoozing: Boolean): List<NotificationCompat.Action> {
        fun broadcast(action: String, title: String, extras: Intent.() -> Unit) = NotificationCompat.Action.Builder(
            0, title, PendingIntent.getBroadcast(
                context, (id + action.hashCode()).toInt(),
                Intent(context, ReminderActionReceiver::class.java).setAction(action).putExtra(EXTRA_REMINDER_ID, id).apply(extras), pendingFlags()
            )
        ).build()
        // The place stays in the heading when the snooze choices are shown.
        if (!snoozing) return listOf(done, broadcast(ACTION_SNOOZE_MENU, "Snooze") { putExtra(EXTRA_PLACE_EVENT, placeEvent) })
        val minutes = ReminderSettings.snoozeMinutes(context)
        return listOfNotNull(
            action(context, ACTION_SNOOZE, id, "1 hour"),
            if (minutes == 60) null else broadcast(ACTION_SNOOZE_USUAL, Snooze.label(minutes)) { putExtra(EXTRA_MINUTES, minutes) },
            action(context, ACTION_SNOOZE_TOMORROW, id, "Tomorrow")
        )
    }

    private fun pendingFlags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

}
