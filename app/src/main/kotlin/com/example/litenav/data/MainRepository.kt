package com.example.litenav.data

import com.example.litenav.data.local.FotoMultaDao
import com.example.litenav.data.local.SavedPlaceDao
import com.example.litenav.data.model.FotoMulta
import com.example.litenav.data.model.SavedPlace
import kotlinx.coroutines.flow.Flow

class MainRepository(
    private val fotoMultaDao: FotoMultaDao,
    private val savedPlaceDao: SavedPlaceDao
) {

    // Delta aumentado para ver cámaras en el mapa desde lejos (~1.5km)
    fun getCamerasInArea(lat: Double, lon: Double, delta: Double = 0.015): Flow<List<FotoMulta>> {
        return fotoMultaDao.getCamerasInArea(
            lat - delta, lat + delta,
            lon - delta, lon + delta
        )
    }

    suspend fun getCount(): Int = fotoMultaDao.getCount()

    // Saved Places
    fun getSavedPlaces(): Flow<List<SavedPlace>> = savedPlaceDao.getAllSavedPlaces()
    suspend fun savePlace(place: SavedPlace) = savedPlaceDao.insert(place)
    suspend fun deletePlace(place: SavedPlace) = savedPlaceDao.delete(place)
}
