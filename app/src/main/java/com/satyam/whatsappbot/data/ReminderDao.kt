package com.satyam.whatsappbot.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface ReminderDao {
    @Insert
    fun insert(reminder: ReminderEntity): Long

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    fun findById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders ORDER BY reminderAtEpochMillis")
    fun findAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE status IN ('SCHEDULED', 'SNOOZED') ORDER BY reminderAtEpochMillis")
    fun findPending(): List<ReminderEntity>

    @Query("UPDATE reminders SET status = :status WHERE id = :id")
    fun updateStatus(id: Long, status: String)

    @Query("UPDATE reminders SET reminderAtEpochMillis = :timeMillis, status = 'SCHEDULED' WHERE id = :id")
    fun updateTimeAndSchedule(id: Long, timeMillis: Long)

    @Query("UPDATE reminders SET alarm = :alarm WHERE id = :id")
    fun updateAlarm(id: Long, alarm: Boolean)

    @Query("UPDATE reminders SET title = :title, alarm = :alarm, recurrence = :recurrence, reminderAtEpochMillis = :timeMillis, placeId = 0, leaving = 0, status = 'SCHEDULED' WHERE id = :id")
    fun updateAndSchedule(id: Long, title: String, alarm: Boolean, recurrence: String, timeMillis: Long)

    @Query("SELECT * FROM reminders WHERE status = 'WAITING_FOR_PLACE'")
    fun findWaitingForPlace(): List<ReminderEntity>

    @Query("UPDATE reminders SET title = :title, alarm = :alarm, recurrence = '', reminderAtEpochMillis = :notBeforeMillis, placeId = :placeId, leaving = :leaving, status = 'WAITING_FOR_PLACE' WHERE id = :id")
    fun updateAndWaitForPlace(id: Long, title: String, alarm: Boolean, placeId: Long, leaving: Boolean, notBeforeMillis: Long)

    /** When a place is deleted: its waiting reminders go back to review, to be given a time. */
    @Query("UPDATE reminders SET placeId = 0, leaving = 0, status = CASE WHEN status = 'WAITING_FOR_PLACE' THEN 'PENDING_CONFIRMATION' ELSE status END WHERE placeId = :placeId")
    fun releaseFromPlace(placeId: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    fun delete(id: Long)

    @Query("DELETE FROM reminders WHERE id IN (:ids)")
    fun deleteAll(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM reminders WHERE status = 'MISSED_PROMISE' AND message = :message")
    fun countMissed(message: String): Int

    /** Both kinds of example: false alarms and missed promises. The reminders made from missed promises stay. */
    @Query("DELETE FROM reminders WHERE status IN ('FALSE_ALARM', 'MISSED_PROMISE')")
    fun deleteExamples()
}
