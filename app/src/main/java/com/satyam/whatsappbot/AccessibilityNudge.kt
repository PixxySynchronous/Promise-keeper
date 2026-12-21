package com.satyam.whatsappbot

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Once a day, if Promise Keeper's accessibility service is off (turned off for a bank app, by Android, or never
 * turned on), a notification asks the user to switch it back on. One inexact, non-waking alarm a day at the default
 * reminder time, so it costs almost no battery; when the service is on, the check does nothing.
 */
object AccessibilityNudge {
    private const val CHANNEL = "status"
    private const val NOTIFICATION_ID = -7 // Negative: reminders use their own positive ids.
    private const val KEY_FOR_PAYMENT = "off_for_payment"
    private const val KEY_SHOWN_AT = "shown_at"
    const val ACTION_OPEN_SETUP = "com.satyam.whatsappbot.action.OPEN_SETUP"

    /** Safe to call often: it replaces the same daily alarm. */
    fun schedule(context: Context) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate().atTime(ReminderSettings.defaultTime(context))
        val first = if (today.isAfter(now)) today else today.plusDays(1)
        context.getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.RTC, first.atZone(zone).toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY,
            PendingIntent.getBroadcast(context, 0, Intent(context, AccessibilityNudgeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
    }

    /**
     * Called when the service stops. Checks once, about 2 minutes later, and notifies if it's still off: an app update
     * also stops the service briefly before Android restarts it, and that shouldn't cause a "switched off" alert.
     * A separate request code keeps it from replacing the daily alarm.
     */
    fun checkSoon(context: Context) {
        context.getSystemService(AlarmManager::class.java).set(
            AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 2 * 60 * 1000L,
            PendingIntent.getBroadcast(context, 1, Intent(context, AccessibilityNudgeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
    }

    fun check(context: Context) {
        if (isAccessibilityOn(context)) return
        val shownAt = prefs(context).getLong(KEY_SHOWN_AT, 0L).takeIf { it > 0 }
            ?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
        if (!isDue(shownAt, LocalDateTime.now())) return
        show(context, forPayment = prefs(context).getBoolean(KEY_FOR_PAYMENT, false))
    }

    /**
     * At most once a day while it's off, so swiping it away works until tomorrow. The hours keep the check right after
     * switching off from repeating it when midnight falls in between.
     */
    fun isDue(shownAt: LocalDateTime?, now: LocalDateTime): Boolean =
        shownAt == null || (shownAt.toLocalDate() != now.toLocalDate() && Duration.between(shownAt, now).abs() >= Duration.ofHours(1))

    /** A payment app just opened and Promise Keeper is switching itself off. */
    fun showOffForPayment(context: Context) {
        prefs(context).edit().putBoolean(KEY_FOR_PAYMENT, true).apply()
        show(context, forPayment = true)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("status", Context.MODE_PRIVATE)

    private fun show(context: Context, forPayment: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Promise Keeper switched off", NotificationManager.IMPORTANCE_DEFAULT))
        // Tapping opens setup step 2, which also explains the greyed-out "Restricted setting" fix.
        val openSetup = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_SETUP).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openAccessibility = PendingIntent.getActivity(
            context, 2, accessibilitySettings(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (forPayment) "It switched itself off so your payment app works. When you've paid, tap Turn on. Until then it can't notice your promises in WhatsApp. Your reminders still ring."
            else "It can't notice your promises in WhatsApp until you turn it back on in Accessibility. Your reminders still ring."
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .setContentTitle(if (forPayment) "Promise Keeper is off, please turn it back on" else "Promise Keeper is switched off")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openSetup)
            .setAutoCancel(true)
            .addAction(NotificationCompat.Action.Builder(0, "Turn on", openAccessibility).build())
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs(context).edit().putLong(KEY_SHOWN_AT, System.currentTimeMillis()).apply()
    }

    /** Called when the service connects, so a nudge from earlier doesn't linger and the next switch-off notifies again. */
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_FOR_PAYMENT).remove(KEY_SHOWN_AT).apply()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** Accessibility settings; on phones that support it, the list scrolls to Promise Keeper and highlights it. */
    private fun accessibilitySettings(context: Context): Intent {
        val service = ComponentName(context, WhatsappAccessibilityService::class.java).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(":settings:fragment_args_key", service)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", service) })
    }
}

class AccessibilityNudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = AccessibilityNudge.check(context)
}
