package com.satyam.whatsappbot.data

import android.content.Context
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors

class ReminderRepository(context: Context) {
    private val dao = ReminderDatabase.get(context).reminderDao()
    private val placeDao = ReminderDatabase.get(context).placeDao()
    private val executor = Executors.newSingleThreadExecutor()

    fun insertPending(
        message: String, contact: String, matchedPhrase: String, reminderAt: LocalDateTime, title: String = message, alarm: Boolean = false,
        recurrence: String = "", status: String = ReminderEntity.STATUS_PENDING_CONFIRMATION, placeId: Long = 0, leaving: Boolean = false, onComplete: (ReminderEntity) -> Unit
    ) {
        executor.execute {
            val reminder = ReminderEntity(
                message = message,
                title = title,
                contact = contact,
                matchedPhrase = matchedPhrase,
                reminderAtEpochMillis = reminderAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                alarm = alarm,
                recurrence = recurrence,
                status = status,
                placeId = placeId,
                leaving = leaving
            )
            val saved = reminder.copy(id = dao.insert(reminder))
            onComplete(saved)
        }
    }

    fun get(id: Long, onComplete: (ReminderEntity?) -> Unit) = executor.execute { onComplete(dao.findById(id)) }

    fun getAll(onComplete: (List<ReminderEntity>) -> Unit) = executor.execute { onComplete(dao.findAll()) }


    fun setAlarm(id: Long, alarm: Boolean) = executor.execute { dao.updateAlarm(id, alarm) }

    fun delete(id: Long) = executor.execute { dao.delete(id) }

    fun deleteAll(ids: List<Long>, onComplete: () -> Unit = {}) = executor.execute { dao.deleteAll(ids); onComplete() }

    fun markScheduled(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_SCHEDULED) }

    fun markIgnored(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_IGNORED) }

    fun markDone(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_DONE) }

    fun markPaused(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_PAUSED) }

    /** Saves an edit from the reminder form and marks the reminder scheduled at [timeMillis]. */
    fun updateAndSchedule(id: Long, title: String, alarm: Boolean, recurrence: String, timeMillis: Long, onComplete: () -> Unit = {}) =
        executor.execute { dao.updateAndSchedule(id, title, alarm, recurrence, timeMillis); onComplete() }

    /** Sets a reminder to ring on arriving at (or [leaving]) its place, counting from [notBeforeMillis]. */
    fun waitForPlace(id: Long, title: String, alarm: Boolean, placeId: Long, leaving: Boolean, notBeforeMillis: Long, onComplete: () -> Unit = {}) =
        executor.execute { dao.updateAndWaitForPlace(id, title, alarm, placeId, leaving, notBeforeMillis); onComplete() }

    fun getPlaces(onComplete: (List<PlaceEntity>) -> Unit) = executor.execute { onComplete(placeDao.findAll()) }

    fun savePlace(place: PlaceEntity, onComplete: () -> Unit) = executor.execute {
        if (place.id == 0L) placeDao.insert(place) else placeDao.update(place)
        onComplete()
    }

    fun deletePlace(id: Long, onComplete: () -> Unit) = executor.execute {
        dao.releaseFromPlace(id)
        placeDao.delete(id)
        onComplete()
    }

    fun markFalseAlarm(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_FALSE_ALARM) }

    /** "It was a promise after all": back to the review list. */
    fun restoreFromFalseAlarm(id: Long) = executor.execute { dao.updateStatus(id, ReminderEntity.STATUS_PENDING_CONFIRMATION) }

    /** Keeps a pasted missed promise as an example, once per message. */
    fun keepMissedPromise(message: String, contact: String) = executor.execute {
        if (dao.countMissed(message) == 0) dao.insert(
            ReminderEntity(
                title = message, message = message, contact = contact, matchedPhrase = ReminderEntity.MISSED,
                reminderAtEpochMillis = System.currentTimeMillis(), status = ReminderEntity.STATUS_MISSED_PROMISE
            )
        )
    }

    fun deleteExamples(onComplete: () -> Unit = {}) = executor.execute { dao.deleteExamples(); onComplete() }

    fun markSnoozed(id: Long, timeMillis: Long) = executor.execute {
        dao.updateTimeAndSchedule(id, timeMillis)
        dao.updateStatus(id, ReminderEntity.STATUS_SNOOZED)
    }

    fun updateTimeAndSchedule(id: Long, timeMillis: Long) = executor.execute {
        dao.updateTimeAndSchedule(id, timeMillis)
    }

    fun scheduleAll(onEach: (ReminderEntity) -> Unit) = executor.execute { dao.findPending().forEach(onEach) }
}
