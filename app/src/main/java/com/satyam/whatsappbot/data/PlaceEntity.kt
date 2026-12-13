package com.satyam.whatsappbot.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update

/** A place the user saved ("Gym"), used for "once I reach gym" reminders. Stored only on this phone. */
@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = DEFAULT_RADIUS
) {
    companion object {
        const val DEFAULT_RADIUS = 150
    }
}

@Dao
interface PlaceDao {
    @Insert
    fun insert(place: PlaceEntity): Long

    @Update
    fun update(place: PlaceEntity)

    @Query("SELECT * FROM places ORDER BY name COLLATE NOCASE")
    fun findAll(): List<PlaceEntity>

    @Query("DELETE FROM places WHERE id = :id")
    fun delete(id: Long)
}
