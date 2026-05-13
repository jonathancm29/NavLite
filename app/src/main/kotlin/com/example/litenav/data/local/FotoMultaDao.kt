package com.example.litenav.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.litenav.data.model.FotoMulta
import kotlinx.coroutines.flow.Flow

@Dao
interface FotoMultaDao {
    @Query("SELECT * FROM fotomultas WHERE latitud BETWEEN :minLat AND :maxLat AND longitud BETWEEN :minLon AND :maxLon")
    fun getCamerasInArea(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): Flow<List<FotoMulta>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(fotomultas: List<FotoMulta>)

    @Query("SELECT COUNT(*) FROM fotomultas")
    suspend fun getCount(): Int

    @Query("DELETE FROM fotomultas")
    suspend fun deleteAll()
}
