package com.satyam.whatsappbot

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Snoozing: the user's usual snooze length, 1 hour, tomorrow at the usual reminder time, or a time they pick. */
object Snooze {
    /** The units of the snooze length in Settings, in minutes, with the largest number each goes up to. */
    enum class Unit(val minutes: Int, val max: Int, val singular: String, val plural: String) {
        MINUTES(1, 59, "minute", "minutes"), HOURS(60, 23, "hour", "hours"), DAYS(24 * 60, 30, "day", "days")
    }

    /** [minutes] as a number of its largest whole unit: 90 is 90 minutes, 120 is 2 hours, 2880 is 2 days. */
    fun split(minutes: Int): Pair<Int, Unit> {
        val unit = Unit.entries.last { minutes % it.minutes == 0 && minutes / it.minutes >= 1 }
        return minutes / unit.minutes to unit
    }

    /** "10 min", "1 hour", "2 hours", "3 days". */
    fun label(minutes: Int): String {
        val (count, unit) = split(minutes)
        return when {
            unit == Unit.MINUTES -> "$count min"
            count == 1 -> "1 ${unit.singular}"
            else -> "$count ${unit.plural}"
        }
    }

    fun inMinutes(minutes: Int): Long = System.currentTimeMillis() + minutes * 60_000L

    /** Tomorrow at the usual reminder time. */
    fun tomorrow(context: Context): Long = at(LocalDate.now().plusDays(1).atTime(ReminderSettings.defaultTime(context)))

    /** The next [time]: today if it's still ahead, otherwise tomorrow. */
    fun next(time: LocalTime): Long {
        val today = LocalDate.now().atTime(time)
        return at(if (today.isAfter(LocalDateTime.now())) today else today.plusDays(1))
    }

    private fun at(time: LocalDateTime) = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun clock(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern(if (time.minute == 0) "h a" else "h:mm a", Locale.getDefault()))

    /** Snoozes [id] until [untilMillis], through the same receiver as the notification buttons. */
    fun send(context: Context, id: Long, untilMillis: Long) = context.sendBroadcast(
        Intent(context, ReminderActionReceiver::class.java).setAction(ReminderNotifications.ACTION_SNOOZE_UNTIL)
            .putExtra(ReminderNotifications.EXTRA_REMINDER_ID, id).putExtra(ReminderNotifications.EXTRA_UNTIL, untilMillis)
    )
}

/**
 * The snooze buttons, two to a row: the usual length and 1 hour, then tomorrow and a picked time. [snooze] gets the
 * moment to ring again.
 */
@Composable
fun SnoozeChoices(snooze: (Long) -> Unit, color: Color = Pinky.Petal, hint: Color = Pinky.Plum) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val usual = remember { ReminderSettings.snoozeMinutes(context) }
    var picking by remember { mutableStateOf(false) }
    val button = Modifier.heightIn(min = 56.dp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SoftButton("In ${Snooze.label(usual)}", { snooze(Snooze.inMinutes(usual)) }, button.weight(1f), color = color)
            if (usual != 60) SoftButton("In 1 hour", { snooze(Snooze.inMinutes(60)) }, button.weight(1f), color = color)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SoftButton("Tomorrow", { snooze(Snooze.tomorrow(context)) }, button.weight(1f), color = color)
            SoftButton("Pick a time", { picking = true }, button.weight(1f), color = color)
        }
        Text(
            "Tomorrow is at your usual reminder time, ${Snooze.clock(ReminderSettings.defaultTime(context))}.",
            style = MaterialTheme.typography.bodySmall, color = hint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
    if (picking) TimeDialog("Snooze until", "If that time has passed today, it rings tomorrow.", LocalTime.now().plusHours(2).withMinute(0), {
        picking = false
        snooze(Snooze.next(it))
    }, { picking = false })
}
