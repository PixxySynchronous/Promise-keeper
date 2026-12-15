package com.satyam.whatsappbot

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.satyam.whatsappbot.data.PlaceEntity
import com.satyam.whatsappbot.data.ReminderDatabase
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.data.placeEvent
import com.satyam.whatsappbot.data.placeWhen
import com.satyam.whatsappbot.domain.ArrivalRule
import java.util.concurrent.Executors

/**
 * Starts and stops [PlaceWatchService]. Location is used only while a reminder is waiting for a place; otherwise
 * nothing runs. Uses Android's own location service, so the app needs no extra library and no internet access.
 */
object PlaceWatcher {
    private const val PREFS = "place_watch"
    private const val KEY_AWAY = "seen_away"
    private const val KEY_ASK = "ask_if_there"
    private const val KEY_INSIDE = "seen_inside"
    private const val KEY_AREA = "area"
    private val executor = Executors.newSingleThreadExecutor()

    fun hasLocation(context: Context) = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    /** "Allow all the time": needed because arrivals happen while the app is closed. */
    fun hasBackgroundLocation(context: Context) = hasLocation(context) && granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Safe to call often: after any change to reminders, places or permissions, at boot, and when the app opens. */
    fun sync(context: Context, done: () -> Unit = {}) {
        val app = context.applicationContext
        executor.execute {
            try {
                val waiting = ReminderDatabase.get(app).reminderDao().findWaitingForPlace()
                forgetAllBut(app, waiting.map { it.id })
                val now = System.currentTimeMillis()
                // Nobody is asked about a reminder that only starts counting later.
                waiting.filter { it.reminderAtEpochMillis > now }.forEach { takeAsk(app, it.id) }
                // "Kal office pahunch ke": nothing to watch until tomorrow.
                scheduleStart(app, waiting.map { it.reminderAtEpochMillis }.filter { it > now }.minOrNull())
                // A running service re-reads the list and stops itself when nothing is left to watch.
                if (!PlaceWatchService.reload() && waiting.any { it.reminderAtEpochMillis <= now } && hasBackgroundLocation(app)) {
                    app.startForegroundService(Intent(app, PlaceWatchService::class.java))
                }
            } catch (e: IllegalStateException) {
                // Android refused a start from the background; the next sync (app opened, service connected) retries.
                Log.w("PlaceWatcher", "Could not start watching places", e)
            } finally {
                done()
            }
        }
    }

    private fun scheduleStart(context: Context, atMillis: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, PlaceWatchReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        when {
            atMillis == null -> alarms.cancel(intent)
            alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
        }
    }

    // Which waiting reminders have seen the user away from (or, for leaving, inside) the place, and where "here" is for
    // "when I leave". Kept on disk, so a restart doesn't miss an arrival.
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun away(context: Context) = set(context, KEY_AWAY)
    private fun set(context: Context, key: String) = prefs(context).getStringSet(key, emptySet()).orEmpty()

    // Includes the place, so changing a reminder's place starts over.
    private fun key(reminder: ReminderEntity) = "${reminder.id}:${reminder.placeId}"

    fun wasAway(context: Context, reminder: ReminderEntity) = key(reminder) in away(context)

    @Synchronized
    fun setAway(context: Context, reminder: ReminderEntity) {
        if (!wasAway(context, reminder)) prefs(context).edit().putStringSet(KEY_AWAY, away(context) + key(reminder)).apply()
    }

    fun wasInside(context: Context, reminder: ReminderEntity) = key(reminder) in set(context, KEY_INSIDE)

    @Synchronized
    fun setInside(context: Context, reminder: ReminderEntity) {
        if (!wasInside(context, reminder)) prefs(context).edit().putStringSet(KEY_INSIDE, set(context, KEY_INSIDE) + key(reminder)).apply()
    }

    /** Where "here" is for a "when I leave" reminder, once a clear location has been seen: latitude to longitude. */
    fun area(context: Context, reminderId: Long): Pair<Double, Double>? =
        set(context, KEY_AREA).firstOrNull { it.substringBefore(':') == reminderId.toString() }
            ?.split(':')?.let { it[1].toDouble() to it[2].toDouble() }

    @Synchronized
    fun setArea(context: Context, reminderId: Long, latitude: Double, longitude: Double) {
        val others = set(context, KEY_AREA).filterNot { it.substringBefore(':') == reminderId.toString() }
        prefs(context).edit().putStringSet(KEY_AREA, (others + "$reminderId:$latitude:$longitude").toSet()).apply()
    }

    /**
     * Call when the user sets a place reminder. "Here" becomes wherever they are now, and leaving starts over. For an
     * arrival: if the first clear location shows they're already there, they're asked whether to use a time instead.
     * Only then, so a reminder for tomorrow doesn't ask at midnight.
     */
    @Synchronized
    fun startedWaiting(context: Context, reminderId: Long) {
        val id = reminderId.toString()
        prefs(context).edit()
            .putStringSet(KEY_ASK, asking(context) + id)
            .putStringSet(KEY_AREA, set(context, KEY_AREA).filterNot { it.substringBefore(':') == id }.toSet())
            .putStringSet(KEY_INSIDE, set(context, KEY_INSIDE).filterNot { it.substringBefore(':') == id }.toSet())
            .apply()
    }

    /** Whether to ask about this reminder, once. */
    @Synchronized
    fun takeAsk(context: Context, reminderId: Long): Boolean {
        val ids = asking(context)
        if (reminderId.toString() !in ids) return false
        prefs(context).edit().putStringSet(KEY_ASK, ids - reminderId.toString()).apply()
        return true
    }

    private fun asking(context: Context) = prefs(context).getStringSet(KEY_ASK, emptySet()).orEmpty()

    @Synchronized
    private fun forgetAllBut(context: Context, ids: List<Long>) {
        val edit = prefs(context).edit()
        for (key in listOf(KEY_AWAY, KEY_INSIDE, KEY_AREA)) {
            val keep = set(context, key).filter { it.substringBefore(':').toLong() in ids }.toSet()
            if (keep != set(context, key)) edit.putStringSet(key, keep)
        }
        edit.apply()
    }
}

class PlaceWatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        PlaceWatcher.sync(context) { pending.finish() }
    }
}

/** Runs only while a reminder is waiting for a place, with the notification Android requires for that. */
class PlaceWatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val manager by lazy { getSystemService(LocationManager::class.java) }
    private val listener = LocationListener(::onLocation)
    // A "when I leave" reminder has no place until the first clear location says where "here" is.
    private var targets: List<Pair<ReminderEntity, PlaceEntity?>> = emptyList()
    private var currentRequest: Pair<Long, Int>? = null
    // Where the user has been staying and since when, to look less often while they aren't moving.
    private var anchor: Location? = null
    // What the notification says now.
    private var shown: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, notification("Waiting for a place"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: RuntimeException) {
            // Location permission was taken away, or Android refused; the Places screen shows what's missing.
            Log.w("PlaceWatcher", "Could not watch places", e)
            stopSelf()
            return START_NOT_STICKY
        }
        running = this
        load()
        return START_STICKY
    }

    private fun load() = executor.execute {
        val database = ReminderDatabase.get(this)
        val places = database.placeDao().findAll().associateBy { it.id }
        val now = System.currentTimeMillis()
        val found = database.reminderDao().findWaitingForPlace().filter { it.reminderAtEpochMillis <= now }.mapNotNull { reminder ->
            if (reminder.placeId == ReminderEntity.HERE) reminder to PlaceWatcher.area(this, reminder.id)?.let { here(it.first, it.second) }
            else places[reminder.placeId]?.let { reminder to it }
        }
        handler.post {
            targets = found
            if (found.isEmpty()) return@post stopSelf()
            // "Will remind you when you reach Gym and when you leave here"; with more, just how many, to fit one line.
            val waits = found.map { (reminder, place) -> reminder.placeWhen(place?.name) ?: "when you leave here" }.distinct()
            val title = if (waits.size <= 2) "Will remind you " + waits.joinToString(" and ") else "Waiting for ${waits.size} places"
            // Posted again only when it changes, so it never shows up as new.
            if (shown != title) {
                shown = title
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(title))
            }
            // Look straight away, then as often as the distance calls for.
            currentRequest = null
            request(60_000L, LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
        }
    }

    private fun request(everyMs: Long, quality: Int) {
        if (currentRequest == everyMs to quality) return
        val available = manager.allProviders
        // "Fused" combines GPS, Wi-Fi and mobile towers; phones without it get GPS and network separately.
        val providers = if (LocationManager.FUSED_PROVIDER in available) listOf(LocationManager.FUSED_PROVIDER)
            else listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { it in available }
        val request = LocationRequest.Builder(everyMs).setQuality(quality).setMinUpdateIntervalMillis(everyMs / 2).build()
        try {
            manager.removeUpdates(listener)
            providers.forEach { manager.requestLocationUpdates(it, request, mainExecutor, listener) }
            currentRequest = everyMs to quality
        } catch (e: SecurityException) {
            stopSelf()
        }
    }

    private fun onLocation(location: Location) {
        val accuracy = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE
        var nearest = Float.MAX_VALUE
        val arrived = mutableListOf<Pair<ReminderEntity, PlaceEntity>>()
        targets = targets.map { (reminder, place) ->
            // The first clear location after "when I leave" is where "here" is.
            if (place == null && accuracy <= ArrivalRule.AREA_ACCURACY) {
                PlaceWatcher.setArea(this, reminder.id, location.latitude, location.longitude)
                reminder to here(location.latitude, location.longitude)
            } else reminder to place
        }
        for ((reminder, place) in targets) {
            if (place == null) continue
            val result = FloatArray(1)
            Location.distanceBetween(location.latitude, location.longitude, place.latitude, place.longitude, result)
            nearest = minOf(nearest, result[0])
            if (reminder.leaving) {
                when (ArrivalRule.leaving(result[0], accuracy, place.radiusMeters, PlaceWatcher.wasInside(this, reminder))) {
                    // Being there is expected for leaving, so nobody is asked "You're already at…".
                    ArrivalRule.Leaving.INSIDE -> { PlaceWatcher.setInside(this, reminder); PlaceWatcher.takeAsk(this, reminder.id) }
                    ArrivalRule.Leaving.LEFT -> arrived += reminder to place
                    ArrivalRule.Leaving.NOT_YET -> Unit
                }
                continue
            }
            when (ArrivalRule.check(result[0], accuracy, place.radiusMeters, PlaceWatcher.wasAway(this, reminder))) {
                ArrivalRule.Result.ARRIVED -> arrived += reminder to place
                ArrivalRule.Result.AWAY -> {
                    PlaceWatcher.setAway(this, reminder)
                    PlaceWatcher.takeAsk(this, reminder.id)
                }
                ArrivalRule.Result.ALREADY_THERE -> if (PlaceWatcher.takeAsk(this, reminder.id)) ReminderNotifications.askAlreadyThere(this, reminder, place.name)
                ArrivalRule.Result.UNSURE -> Unit
            }
        }
        if (arrived.isNotEmpty()) {
            val done = arrived.map { it.first.id }.toSet()
            targets = targets.filterNot { it.first.id in done }
            remind(arrived)
        }
        val start = anchor
        if (start == null || location.distanceTo(start) > maxOf(100f, accuracy)) anchor = location
        val staying = location.elapsedRealtimeNanos - (anchor ?: location).elapsedRealtimeNanos > STAYING_NANOS
        // GPS only when close, moving, and Wi-Fi/towers are too vague to tell.
        val needsGps = !staying && nearest < 2_000 && accuracy > ArrivalRule.USABLE_ACCURACY
        request(ArrivalRule.checkEveryMs(nearest, staying), if (needsGps) LocationRequest.QUALITY_HIGH_ACCURACY else LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
    }

    private fun remind(arrived: List<Pair<ReminderEntity, PlaceEntity>>) = executor.execute {
        val dao = ReminderDatabase.get(this).reminderDao()
        for ((seen, place) in arrived) {
            // Read again: it may have been edited or deleted since the watch started.
            val reminder = dao.findById(seen.id) ?: continue
            if (reminder.status != ReminderEntity.STATUS_WAITING_FOR_PLACE || reminder.placeId != place.id) continue
            dao.updateTimeAndSchedule(reminder.id, System.currentTimeMillis())
            // In case "You're already at…" is still showing from when it was set.
            NotificationManagerCompat.from(this).cancel(ReminderNotifications.confirmationNotificationId(reminder.id))
            ReminderNotifications.showReminder(this, reminder, placeEvent(place.name.takeIf { place.id != ReminderEntity.HERE }, reminder.leaving))
        }
        PlaceWatcher.sync(this)
    }

    private fun here(latitude: Double, longitude: Double) = PlaceEntity(ReminderEntity.HERE, "", latitude, longitude, ArrivalRule.AREA_RADIUS)

    /**
     * Android requires a notification while location is used in the background. This is the quietest kind: no sound,
     * vibration, pop-up, badge or status bar icon, folded away with the silent notifications. Only this one; the
     * reminders themselves keep their own channels.
     */
    private fun notification(text: String) = run {
        getSystemService(NotificationManager::class.java).apply {
            // Earlier 2.0 builds used a louder channel, and an app can't lower one the user may have changed.
            deleteNotificationChannel(OLD_CHANNEL)
            createNotificationChannel(
                NotificationChannel(CHANNEL, "Waiting for a place", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Shown while a reminder is waiting for you to reach or leave a place. Never makes a sound."
                    setShowBadge(false)
                }
            )
        }
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pk)
            .setColor(0xFFD61C74.toInt())
            .setContentTitle(text)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        running = null
        manager.removeUpdates(listener)
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "place_watch_quiet"
        private const val OLD_CHANNEL = "place_watch"
        private const val NOTIFICATION_ID = -9 // Negative: reminders use their own positive ids.
        private const val STAYING_NANOS = 10 * 60 * 1_000_000_000L

        @Volatile private var running: PlaceWatchService? = null

        /** False if the service isn't running. */
        fun reload(): Boolean {
            val service = running ?: return false
            service.handler.post { if (running === service) service.load() }
            return true
        }
    }
}
