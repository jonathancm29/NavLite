package com.example.litenav.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.example.litenav.data.model.SavedPlace
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY timestamp DESC")
    fun getAllSavedPlaces(): Flow<List<SavedPlace>>

    @Insert
    suspend fun insert(place: SavedPlace)

    @Delete
    suspend fun delete(place: SavedPlace)
}
