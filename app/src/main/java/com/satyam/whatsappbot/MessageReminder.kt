package com.satyam.whatsappbot

import android.content.Context
import com.satyam.whatsappbot.data.ReminderDatabase
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.domain.DefaultTimes
import com.satyam.whatsappbot.domain.PlaceMatcher
import com.satyam.whatsappbot.domain.TimeParser
import java.time.LocalDateTime

/**
 * When a message's reminder rings: its time and repeat, or the place to reach or leave. Used for messages sent on
 * WhatsApp and for missed promises pasted into the app, so both read the same. Reads the database, so call it off
 * the main thread.
 */
object MessageReminder {
    /** [time] is when it rings, or for a place, when arriving or leaving starts to count. */
    data class Plan(val time: LocalDateTime, val repeat: String, val place: PlaceChoice?)

    // Built per message so a changed default time applies immediately.
    fun timeParser(context: Context) = TimeParser(DefaultTimes(day = ReminderSettings.defaultTime(context), newDayAt = ReminderSettings.newDayAt(context)))

    /**
     * The saved place the message says the user will reach or leave, or leaving "here". A message that repeats ("roz
     * gym pahunch ke") keeps its time instead: place reminders ring once. "When I leave" needs location all the time,
     * or it would never ring; without it, it's a reminder at a time.
     */
    fun placeIn(context: Context, message: String, hasTime: Boolean): PlaceChoice? {
        if (timeParser(context).parseRecurrence(message, LocalDateTime.now()) != null) return null
        val places = ReminderDatabase.get(context).placeDao().findAll()
        val trigger = PlaceMatcher.trigger(message, places.map { it.name }, hasTime) ?: return null
        if (trigger.index == PlaceMatcher.HERE) return if (PlaceWatcher.hasBackgroundLocation(context)) PlaceChoice(ReminderEntity.HERE, leaving = true) else null
        return PlaceChoice(places[trigger.index].id, trigger.leaving)
    }

    /**
     * The first reminder time, and the encoded repeat ("every monday", "roz subah") or empty for a one-time reminder.
     * With a place, the time is when arriving or leaving starts to count: now, or the start of a later day the message
     * names.
     */
    fun plan(context: Context, text: String, place: PlaceChoice?): Plan {
        val now = LocalDateTime.now()
        val parser = timeParser(context)
        if (place != null) {
            val day = parser.parse(text, now)?.dateTime?.toLocalDate()
            return Plan(if (day != null && day.isAfter(now.toLocalDate())) day.atStartOfDay() else now, "", place)
        }
        val repeat = parser.parseRecurrence(text, now)
        return Plan(repeat?.next(now) ?: parser.parseOrDefault(text, now).dateTime, repeat?.encode().orEmpty(), null)
    }
}
