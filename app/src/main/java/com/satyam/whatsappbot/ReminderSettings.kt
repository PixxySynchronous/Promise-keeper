package com.satyam.whatsappbot

import android.content.Context
import java.time.LocalTime

/** User preferences, stored in app-private SharedPreferences. */
object ReminderSettings {
    private const val PREFS = "settings"
    private const val KEY_DEFAULT_MINUTE_OF_DAY = "default_minute_of_day"
    private const val KEY_ALARM_BY_DEFAULT = "alarm_by_default"
    private const val KEY_SNOOZE_MINUTES = "snooze_minutes"
    private const val KEY_NEW_DAY_HOUR = "new_day_hour"
    /** The hours offered for "New day starts at"; 0 (midnight) switches it off. */
    val NEW_DAY_HOURS = listOf(0, 3, 4, 5, 6, 7)
    val DEFAULT_TIME: LocalTime = LocalTime.of(10, 0)

    /** Time used when a message names a day but no time ("kal bhej dunga", "by fri"). */
    fun defaultTime(context: Context): LocalTime {
        val minuteOfDay = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_DEFAULT_MINUTE_OF_DAY, DEFAULT_TIME.hour * 60 + DEFAULT_TIME.minute)
        return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    }

    /** Whether new reminders ring as an alarm rather than a normal notification. */
    fun alarmByDefault(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ALARM_BY_DEFAULT, false)

    fun setAlarmByDefault(context: Context, alarm: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALARM_BY_DEFAULT, alarm).apply()
    }

    /** How long Snooze waits, on notifications and alarms. */
    fun snoozeMinutes(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SNOOZE_MINUTES, 10)

    fun setSnoozeMinutes(context: Context, minutes: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SNOOZE_MINUTES, minutes).apply()
    }

    /** Until this time, "tomorrow" means the day that just started. See [com.satyam.whatsappbot.domain.DefaultTimes.newDayAt]. */
    fun newDayAt(context: Context): LocalTime =
        LocalTime.of(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_NEW_DAY_HOUR, 6), 0)

    fun setNewDayHour(context: Context, hour: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_NEW_DAY_HOUR, hour).apply()
    }

    fun setDefaultTime(context: Context, time: LocalTime) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_DEFAULT_MINUTE_OF_DAY, time.hour * 60 + time.minute)
            .apply()
    }
}
