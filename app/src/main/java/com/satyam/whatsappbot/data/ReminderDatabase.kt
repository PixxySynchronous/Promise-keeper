package com.satyam.whatsappbot.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ReminderEntity::class, PlaceEntity::class], version = 7, exportSchema = false)
abstract class ReminderDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun placeDao(): PlaceDao

    companion object {
        @Volatile private var instance: ReminderDatabase? = null

        fun get(context: Context): ReminderDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                ReminderDatabase::class.java,
                "reminders.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { instance = it }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                database.execSQL("UPDATE reminders SET title = message WHERE title = ''")
            }
        }

        // 1.3: alarm-or-notification per reminder; existing reminders stay notifications.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN alarm INTEGER NOT NULL DEFAULT 0")
            }
        }

        // Repeating reminders; existing reminders stay one-time.
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN recurrence TEXT NOT NULL DEFAULT ''")
            }
        }

        // 2.0: saved places and reminders that wait for one; existing reminders stay time-based.
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN placeId INTEGER NOT NULL DEFAULT 0")
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS places (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                        "latitude REAL NOT NULL, longitude REAL NOT NULL, radiusMeters INTEGER NOT NULL)"
                )
            }
        }

        // 2.0: reminders on leaving a place; existing place reminders stay arrivals.
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE reminders ADD COLUMN leaving INTEGER NOT NULL DEFAULT 0")
            }
        }

        // 2.0: missed promises are kept as examples too. The tables don't change; ones pasted in before this get a copy.
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "INSERT INTO reminders (title, message, contact, matchedPhrase, reminderAtEpochMillis, status, createdAtEpochMillis) " +
                        "SELECT message, message, contact, matchedPhrase, createdAtEpochMillis, 'MISSED_PROMISE', createdAtEpochMillis " +
                        "FROM reminders WHERE matchedPhrase = 'missed, added by you' GROUP BY message"
                )
            }
        }
    }
}
