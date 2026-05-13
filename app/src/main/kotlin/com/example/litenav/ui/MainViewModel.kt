package com.example.litenav.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.*
import com.example.litenav.data.MainRepository
import com.example.litenav.data.local.AppDatabase
import com.example.litenav.data.local.CsvDataImporter
import com.example.litenav.data.model.FotoMulta
import com.example.litenav.data.model.SavedPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = MainRepository(db.fotoMultaDao(), db.savedPlaceDao())
    
    private val _currentSpeed = MutableLiveData<Double>(0.0)
    val currentSpeed: LiveData<Double> = _currentSpeed

    private val _currentLocation = MutableLiveData<Pair<Double, Double>>()
    val currentLocation: LiveData<Pair<Double, Double>> = _currentLocation

    private val _currentBearing = MutableLiveData<Float>(0f)
    val currentBearing: LiveData<Float> = _currentBearing

    private val locationFlow = MutableStateFlow<Pair<Double, Double>?>(null)
    
    val camerasInArea: LiveData<List<FotoMulta>> = locationFlow.flatMapLatest { coords ->
        if (coords != null) {
            repository.getCamerasInArea(coords.first, coords.second)
        } else {
            MutableStateFlow(emptyList())
        }
    }.asLiveData()

    val savedPlaces: LiveData<List<SavedPlace>> = repository.getSavedPlaces().asLiveData()

    fun savePlace(name: String, address: String?, lat: Double, lon: Double) {
        viewModelScope.launch {
            repository.savePlace(SavedPlace(name = name, address = address, latitud = lat, longitud = lon))
        }
    }

    fun deletePlace(place: SavedPlace) {
        viewModelScope.launch {
            repository.deletePlace(place)
        }
    }

    private val locationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.let {
                val lat = it.getDoubleExtra("lat", 0.0)
                val lon = it.getDoubleExtra("lon", 0.0)
                val speed = it.getDoubleExtra("speed", 0.0)
                val bearing = it.getFloatExtra("bearing", 0f)
                
                _currentSpeed.value = speed
                _currentLocation.value = Pair(lat, lon)
                _currentBearing.value = bearing
                locationFlow.value = Pair(lat, lon)
            }
        }
    }

    init {
        // Importar CSV si es necesario
        viewModelScope.launch {
            CsvDataImporter(application, db).importCsvIfNeeded()
        }

        val filter = IntentFilter("LocationUpdate")
        application.registerReceiver(locationReceiver, filter)
    }

    override fun onCleared() {
        super.onCleared()
        getApplication<Application>().unregisterReceiver(locationReceiver)
    }
}
