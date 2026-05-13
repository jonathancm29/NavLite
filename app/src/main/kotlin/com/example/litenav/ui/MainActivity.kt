package com.example.litenav.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.ViewModelProvider
import com.example.litenav.R
import com.example.litenav.service.NavigationService
import com.mapbox.mapboxsdk.Mapbox
import java.util.Properties
import com.mapbox.mapboxsdk.camera.CameraUpdateFactory
import com.mapbox.mapboxsdk.geometry.LatLng
import com.mapbox.mapboxsdk.geometry.LatLngBounds
import com.mapbox.mapboxsdk.maps.MapboxMap
import com.mapbox.mapboxsdk.maps.OnMapReadyCallback
import com.mapbox.mapboxsdk.maps.Style
import com.mapbox.mapboxsdk.plugins.annotation.Symbol
import com.mapbox.mapboxsdk.plugins.annotation.SymbolManager
import com.mapbox.mapboxsdk.plugins.annotation.SymbolOptions
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.media.AudioManager
import android.media.ToneGenerator
import com.mapbox.api.directions.v5.DirectionsCriteria
import com.mapbox.api.directions.v5.MapboxDirections
import com.mapbox.api.directions.v5.models.DirectionsResponse
import com.mapbox.api.directions.v5.models.DirectionsRoute
import com.mapbox.api.geocoding.v5.MapboxGeocoding
import com.mapbox.api.geocoding.v5.models.CarmenFeature
import com.mapbox.api.geocoding.v5.models.GeocodingResponse
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.mapboxsdk.maps.MapView
import com.mapbox.mapboxsdk.plugins.annotation.LineManager
import com.mapbox.mapboxsdk.plugins.annotation.LineOptions
import com.mapbox.mapboxsdk.utils.ColorUtils
import com.mapbox.turf.TurfMeasurement
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private fun getMapboxToken(): String {
        return try {
            val localProperties = Properties()
            val projectRoot = System.getProperty("user.dir") ?: ""
            val file = java.io.File(projectRoot, "local.properties")
            if (file.exists()) {
                localProperties.load(file.inputStream())
                localProperties.getProperty("MAPBOX_ACCESS_TOKEN")?.takeIf { it != "YOUR_TOKEN" }
                    ?: getString(R.string.mapbox_access_token)
            } else {
                getString(R.string.mapbox_access_token)
            }
        } catch (e: Exception) {
            getString(R.string.mapbox_access_token)
        }
    }

    private val mapboxToken: String by lazy { getMapboxToken() }

    private lateinit var viewModel: MainViewModel
    private var mapboxMap: MapboxMap? = null
    private var cameraSymbolManager: SymbolManager? = null
    private var userSymbolManager: SymbolManager? = null
    private var lineManager: LineManager? = null
    private var userSymbol: Symbol? = null
    
    private lateinit var mapView: MapView
    private lateinit var tvSpeed: TextView
    private lateinit var speedCard: CardView
    private lateinit var alertCard: CardView
    private lateinit var searchView: SearchView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var btnStartNavigation: Button
    private lateinit var navigationInfoCard: CardView
    private lateinit var tvEta: TextView
    private lateinit var tvDistance: TextView
    private lateinit var btnStopNavigation: Button
    private lateinit var btnOverview: ImageButton
    private lateinit var fabMyLocation: View
    private lateinit var btnShowSaved: View
    private lateinit var btnSavePlace: View
    private lateinit var destinationActions: View
    
    private var currentRoute: DirectionsRoute? = null
    private var destinationPoint: Point? = null
    private var destinationSymbol: Symbol? = null
    private var selectedFeatureName: String? = null
    private var isNavigating = false
    private var isTrackingUser = true
    private var isFirstLocationUpdate = true
    private var navigationZoom = 17.0
    
    private var isNearCamera = false
    private val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
    private val alertHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val alertRunnable = object : Runnable {
        override fun run() {
            val speed = viewModel.currentSpeed.value ?: 0.0
            if (isNearCamera && speed > 5.0) { // Solo pita si hay cámara cerca Y se mueve a más de 5 km/h
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
                alertHandler.postDelayed(this, 1000) // Pitar cada segundo
            } else if (isNearCamera) {
                // Si está cerca pero detenido, reintentar en 1s sin pitar
                alertHandler.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Configuración del token desde local.properties
        val token = getMapboxToken()
        Mapbox.getInstance(this, token)
        
        setContentView(R.layout.activity_main)
        
        mapView = findViewById(R.id.mapView)
        tvSpeed = findViewById(R.id.tvSpeed)
        speedCard = findViewById(R.id.speedCard)
        alertCard = findViewById(R.id.alertCard)
        searchView = findViewById(R.id.searchView)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        btnStartNavigation = findViewById(R.id.btnStartNavigation)
        navigationInfoCard = findViewById(R.id.navigationInfoCard)
        tvEta = findViewById(R.id.tvEta)
        tvDistance = findViewById(R.id.tvDistance)
        btnStopNavigation = findViewById(R.id.btnStopNavigation)
        btnOverview = findViewById(R.id.btnOverview)
        fabMyLocation = findViewById(R.id.fabMyLocation)
        btnShowSaved = findViewById(R.id.btnShowSaved)
        btnSavePlace = findViewById(R.id.btnSavePlace)
        destinationActions = findViewById(R.id.destinationActions)
        
        viewModel = ViewModelProvider(this).get(MainViewModel::class.java)
        
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)
        
        setupSearch()
        checkPermissions()
        observeViewModel()
        
        // Cargar sitios guardados inicialmente
        viewModel.savedPlaces.observe(this) { /* Solo para activar el flujo */ }
        
        // Evitar teclado al inicio
        searchView.clearFocus()
    }

    private fun setupSearch() {
        rvSearchResults.layoutManager = LinearLayoutManager(this)
        
        searchView.setOnQueryTextFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                speedCard.visibility = View.GONE
            } else if (searchView.query.isEmpty()) {
                speedCard.visibility = View.VISIBLE
            }
        }

        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                if (!query.isNullOrEmpty()) searchDestination(query)
                return true
            }
            override fun onQueryTextChange(newText: String?): Boolean {
                if (!newText.isNullOrEmpty() && newText.length > 2 && searchView.hasFocus()) {
                    searchDestination(newText)
                    speedCard.visibility = View.GONE
                } else if (newText.isNullOrEmpty() || !searchView.hasFocus()) {
                    rvSearchResults.visibility = View.GONE
                    if (!searchView.hasFocus() && (newText.isNullOrEmpty())) speedCard.visibility = View.VISIBLE
                }
                return true
            }
        })

        btnStartNavigation.setOnClickListener {
            startNavigation()
        }

        btnStopNavigation.setOnClickListener {
            stopNavigation()
        }

        btnOverview.setOnClickListener {
            showRouteOverview()
        }

        fabMyLocation.setOnClickListener {
            isTrackingUser = true
            navigationZoom = 17.0 // Reset zoom a nivel recomendado al recentrar
            centerMapOnUser()
        }

        btnShowSaved.setOnClickListener {
            showSavedPlaces()
        }

        btnSavePlace.setOnClickListener {
            promptSavePlace()
        }

        findViewById<View>(R.id.fabZoomIn).setOnClickListener {
            navigationZoom += 0.5
            if (isNavigating && isTrackingUser) {
                updateCameraNow()
            } else {
                mapboxMap?.animateCamera(CameraUpdateFactory.zoomIn())
            }
        }

        findViewById<View>(R.id.fabZoomOut).setOnClickListener {
            navigationZoom -= 0.5
            if (isNavigating && isTrackingUser) {
                updateCameraNow()
            } else {
                mapboxMap?.animateCamera(CameraUpdateFactory.zoomOut())
            }
        }
    }

    private fun updateCameraNow() {
        val location = viewModel.currentLocation.value ?: return
        val cameraPosition = com.mapbox.mapboxsdk.camera.CameraPosition.Builder()
            .target(LatLng(location.first, location.second))
            .tilt(60.0)
            .zoom(navigationZoom)
            .bearing(viewModel.currentBearing.value?.toDouble() ?: 0.0)
            .build()
        mapboxMap?.animateCamera(CameraUpdateFactory.newCameraPosition(cameraPosition), 300)
    }

    private fun showRouteOverview() {
        val userLoc = viewModel.currentLocation.value ?: return
        val dest = destinationPoint ?: return
        
        isTrackingUser = false // Pausar el seguimiento automático

        val bounds = LatLngBounds.Builder()
            .include(LatLng(userLoc.first, userLoc.second))
            .include(LatLng(dest.latitude(), dest.longitude()))
            .build()

        // Ajustar cámara: plano cenital (tilt 0) y orientación Norte (bearing 0)
        val cameraUpdate = CameraUpdateFactory.newLatLngBounds(bounds, 150)
        mapboxMap?.animateCamera(cameraUpdate, 1500)
        
        // Asegurar que el usuario pueda interactuar después del movimiento
        mapboxMap?.getStyle { style ->
            mapboxMap?.uiSettings?.isScrollGesturesEnabled = true
            mapboxMap?.uiSettings?.isZoomGesturesEnabled = true
            mapboxMap?.uiSettings?.isTiltGesturesEnabled = true
            mapboxMap?.uiSettings?.isRotateGesturesEnabled = true
        }
    }

    private fun centerMapOnUser() {
        viewModel.currentLocation.value?.let { location ->
            val latLng = LatLng(location.first, location.second)
            val cameraPosition = com.mapbox.mapboxsdk.camera.CameraPosition.Builder()
                .target(latLng)
                .zoom(15.0)
                .tilt(0.0)
                .bearing(0.0)
                .build()
            mapboxMap?.animateCamera(CameraUpdateFactory.newCameraPosition(cameraPosition), 1000)
        }
    }

    private fun searchDestination(query: String) {
        val builder = MapboxGeocoding.builder()
            .accessToken(mapboxToken)
            .query(query)
            .geocodingTypes(
                com.mapbox.api.geocoding.v5.GeocodingCriteria.TYPE_PLACE,
                com.mapbox.api.geocoding.v5.GeocodingCriteria.TYPE_ADDRESS,
                com.mapbox.api.geocoding.v5.GeocodingCriteria.TYPE_POI,
                com.mapbox.api.geocoding.v5.GeocodingCriteria.TYPE_NEIGHBORHOOD
            )
            .autocomplete(true)
        
        viewModel.currentLocation.value?.let { 
            builder.proximity(Point.fromLngLat(it.second, it.first)) 
        }

        builder.build()
            .enqueueCall(object : Callback<GeocodingResponse> {
                override fun onResponse(call: Call<GeocodingResponse>, response: Response<GeocodingResponse>) {
                    val results = response.body()?.features()
                    if (!results.isNullOrEmpty()) {
                        showSearchResults(results)
                    }
                }
                override fun onFailure(call: Call<GeocodingResponse>, t: Throwable) {}
            })
    }

    private fun showSearchResults(features: List<CarmenFeature>) {
        if (!searchView.hasFocus()) return // No mostrar si ya no estamos buscando
        
        rvSearchResults.visibility = View.VISIBLE
        rvSearchResults.adapter = SearchAdapter(features) { feature ->
            searchView.clearFocus() // Quitar foco antes de cambiar texto
            rvSearchResults.visibility = View.GONE
            searchView.setQuery(feature.text(), false)
            onDestinationSelected(feature)
        }
    }

    private fun onDestinationSelected(feature: CarmenFeature) {
        rvSearchResults.visibility = View.GONE
        val point = feature.center() ?: return
        destinationPoint = point
        selectedFeatureName = feature.text()
        val latLng = LatLng(point.latitude(), point.longitude())
        
        speedCard.visibility = View.VISIBLE
        // Mostrar marcador de destino (Pin rojo)
        destinationSymbol?.let { userSymbolManager?.delete(it) }
        destinationSymbol = userSymbolManager?.create(
            SymbolOptions()
                .withLatLng(latLng)
                .withIconImage("destination-pin")
                .withIconSize(1.2f)
                .withTextField(feature.text() ?: "Destino")
                .withTextOffset(arrayOf(0f, 1.5f))
        )
        
        mapboxMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 14.0))
        destinationActions.visibility = View.VISIBLE
    }

    private fun onMapLongClick(latLng: LatLng) {
        if (isNavigating) return

        destinationPoint = Point.fromLngLat(latLng.longitude, latLng.latitude)
        selectedFeatureName = "Marcador manual"
        
        // Mostrar marcador de destino (Pin rojo)
        destinationSymbol?.let { userSymbolManager?.delete(it) }
        destinationSymbol = userSymbolManager?.create(
            SymbolOptions()
                .withLatLng(latLng)
                .withIconImage("destination-pin")
                .withIconSize(1.2f)
                .withTextField("Destino marcado")
                .withTextOffset(arrayOf(0f, 1.5f))
        )

        destinationActions.visibility = View.VISIBLE
    }

    private fun promptSavePlace() {
        val point = destinationPoint ?: return
        val defaultName = selectedFeatureName ?: "Mi sitio"
        
        val builder = androidx.appcompat.app.AlertDialog.Builder(this)
        builder.setTitle("Guardar sitio")
        
        val input = android.widget.EditText(this)
        input.setText(defaultName)
        builder.setView(input)

        builder.setPositiveButton("Guardar") { _, _ ->
            val name = input.text.toString()
            if (name.isNotEmpty()) {
                viewModel.savePlace(name, null, point.latitude(), point.longitude())
                android.widget.Toast.makeText(this, "Sitio guardado: $name", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton("Cancelar", null)
        builder.show()
    }

    private fun showSavedPlaces() {
        if (rvSearchResults.visibility == View.VISIBLE && rvSearchResults.adapter is SavedPlacesAdapter) {
            rvSearchResults.visibility = View.GONE
            return
        }

        val places = viewModel.savedPlaces.value ?: emptyList()
        if (places.isEmpty()) {
            android.widget.Toast.makeText(this, "No tienes sitios guardados", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        rvSearchResults.visibility = View.VISIBLE
        rvSearchResults.adapter = SavedPlacesAdapter(places, 
            onSelect = { place ->
                selectSavedPlace(place)
            },
            onDelete = { place ->
                viewModel.deletePlace(place)
            }
        )
    }

    private fun selectSavedPlace(place: com.example.litenav.data.model.SavedPlace) {
        rvSearchResults.visibility = View.GONE
        searchView.clearFocus()
        // Ocultar teclado
        val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(searchView.windowToken, 0)

        searchView.setQuery(place.name, false)
        
        val point = Point.fromLngLat(place.longitud, place.latitud)
        destinationPoint = point
        selectedFeatureName = place.name
        
        val latLng = LatLng(place.latitud, place.longitud)
        destinationSymbol?.let { userSymbolManager?.delete(it) }
        destinationSymbol = userSymbolManager?.create(
            SymbolOptions()
                .withLatLng(latLng)
                .withIconImage("destination-pin")
                .withIconSize(1.2f)
                .withTextField(place.name)
                .withTextOffset(arrayOf(0f, 1.5f))
        )
        mapboxMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 14.0))
        destinationActions.visibility = View.VISIBLE
        speedCard.visibility = View.VISIBLE
    }

    private fun startNavigation() {
        isNavigating = true
        isTrackingUser = true
        speedCard.visibility = View.VISIBLE
        destinationActions.visibility = View.GONE
        findViewById<CardView>(R.id.searchCard).visibility = View.GONE
        navigationInfoCard.visibility = View.VISIBLE
        
        val origin = viewModel.currentLocation.value?.let { Point.fromLngLat(it.second, it.first) }
        val dest = destinationPoint
        if (origin != null && dest != null) {
            getRoute(origin, dest)
        }
    }

    private fun stopNavigation() {
        isNavigating = false
        isTrackingUser = true
        currentRoute = null
        destinationPoint = null
        lineManager?.deleteAll()
        destinationSymbol?.let { userSymbolManager?.delete(it) }
        destinationSymbol = null
        
        navigationInfoCard.visibility = View.GONE
        findViewById<CardView>(R.id.searchCard).visibility = View.VISIBLE
        searchView.setQuery("", false)
        
        // Reset camera tilt
        mapboxMap?.animateCamera(CameraUpdateFactory.newCameraPosition(
            com.mapbox.mapboxsdk.camera.CameraPosition.Builder()
                .tilt(0.0)
                .zoom(15.0)
                .build()
        ))
    }

    private fun getRoute(origin: Point, destination: Point) {
        MapboxDirections.builder()
            .origin(origin)
            .destination(destination)
            .overview(DirectionsCriteria.OVERVIEW_FULL)
            .profile(DirectionsCriteria.PROFILE_DRIVING)
            .accessToken(mapboxToken)
            .build()
            .enqueueCall(object : Callback<DirectionsResponse> {
                override fun onResponse(call: Call<DirectionsResponse>, response: Response<DirectionsResponse>) {
                    val routes = response.body()?.routes()
                    if (!routes.isNullOrEmpty()) {
                        currentRoute = routes[0]
                        drawRoute(currentRoute!!)
                    }
                }
                override fun onFailure(call: Call<DirectionsResponse>, t: Throwable) {}
            })
    }

    private fun drawRoute(route: DirectionsRoute) {
        lineManager?.deleteAll()
        val lineString = LineString.fromPolyline(route.geometry()!!, 6)
        val points = lineString.coordinates().map { LatLng(it.latitude(), it.longitude()) }
        
        lineManager?.create(
            LineOptions()
                .withLatLngs(points)
                .withLineColor(ColorUtils.colorToRgbaString(ContextCompat.getColor(this, R.color.teal_700)))
                .withLineWidth(6f)
        )
        updateRouteInfo(route)
    }

    private fun updateRouteInfo(route: DirectionsRoute) {
        val distanceKm = route.distance() / 1000.0
        val durationSeconds = route.duration()
        
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.SECOND, durationSeconds.toInt())
        val etaTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.time)
        
        tvEta.text = "Llegada: $etaTime"
        tvDistance.text = String.format("Distancia: %.1f km", distanceKm)
    }

    private fun checkPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1001)
        } else {
            startNavigationService()
        }
    }

    private fun startNavigationService() {
        val intent = Intent(this, NavigationService::class.java)
        startForegroundService(intent)
    }

    private fun observeViewModel() {
        viewModel.currentSpeed.observe(this) { speed ->
            tvSpeed.text = String.format("%.0f", speed)
        }

        // Observar sitios guardados para refrescar la lista si está abierta
        viewModel.savedPlaces.observe(this) { places ->
            if (rvSearchResults.visibility == View.VISIBLE && rvSearchResults.adapter is SavedPlacesAdapter) {
                if (places.isEmpty()) {
                    rvSearchResults.visibility = View.GONE
                } else {
                    rvSearchResults.adapter = SavedPlacesAdapter(places, 
                        onSelect = { selectSavedPlace(it) }, 
                        onDelete = { viewModel.deletePlace(it) }
                    )
                }
            }
        }

        viewModel.currentLocation.observe(this) { location ->
            val latLng = LatLng(location.first, location.second)
            
            if (isNavigating && isTrackingUser) {
                // Recalcular si se sale de la ruta
                checkOffRoute(location)

                // Efecto de navegación en primera persona usando el zoom personalizado
                val cameraPosition = com.mapbox.mapboxsdk.camera.CameraPosition.Builder()
                    .target(latLng)
                    .tilt(60.0)      // Inclinación para efecto 3D
                    .zoom(navigationZoom) // Zoom ajustable por el usuario
                    .bearing(viewModel.currentBearing.value?.toDouble() ?: 0.0)
                    .build()

                mapboxMap?.animateCamera(CameraUpdateFactory.newCameraPosition(cameraPosition), 1000)
            } else if (isFirstLocationUpdate) {
                isFirstLocationUpdate = false
                centerMapOnUser()
            }
            updateUserMarker(latLng)
        }

        viewModel.camerasInArea.observe(this) { cameras ->
            val userLoc = viewModel.currentLocation.value
            
            // Lógica de alerta: solo si hay alguna cámara a menos de 250 metros
            val wasNear = isNearCamera
            isNearCamera = if (userLoc != null) {
                cameras.any { camera ->
                    val distance = TurfMeasurement.distance(
                        Point.fromLngLat(userLoc.second, userLoc.first),
                        Point.fromLngLat(camera.longitud, camera.latitud),
                        "meters"
                    )
                    distance < 250
                }
            } else false

            if (isNearCamera && !wasNear) {
                // Empezar ciclo de pitidos intermitentes
                alertHandler.removeCallbacks(alertRunnable)
                alertHandler.post(alertRunnable)
            } else if (!isNearCamera) {
                alertHandler.removeCallbacks(alertRunnable)
            }

            alertCard.visibility = if (isNearCamera) View.VISIBLE else View.GONE
            updateCameraMarkers(cameras)
        }
    }

    private fun checkOffRoute(location: Pair<Double, Double>) {
        val route = currentRoute ?: return
        val dest = destinationPoint ?: return
        
        val userPoint = Point.fromLngLat(location.second, location.first)
        val lineString = LineString.fromPolyline(route.geometry()!!, 6)
        
        // Distancia a la ruta en metros
        val distanceToRoute = TurfMeasurement.distance(userPoint, 
            com.mapbox.turf.TurfMisc.nearestPointOnLine(userPoint, lineString.coordinates()).geometry() as Point,
            "meters")
            
        if (distanceToRoute > 50) { // Si se aleja más de 50 metros, recalcular
            getRoute(userPoint, dest)
        }
    }

    private fun updateUserMarker(latLng: LatLng) {
        val manager = userSymbolManager ?: return
        
        userSymbol?.let {
            it.latLng = latLng
            manager.update(it)
        } ?: run {
            userSymbol = manager.create(
                SymbolOptions()
                    .withLatLng(latLng)
                    .withIconImage("user-icon")
                    .withIconSize(1.5f)
                    .withIconRotate(0f) // Siempre adelante
            )
        }
    }

    private fun updateCameraMarkers(cameras: List<com.example.litenav.data.model.FotoMulta>) {
        val manager = cameraSymbolManager ?: return
        manager.deleteAll()
        
        cameras.forEach { camera ->
            manager.create(
                SymbolOptions()
                    .withLatLng(LatLng(camera.latitud, camera.longitud))
                    .withIconImage("camera-icon")
                    .withIconSize(1.3f) // Iconos más grandes
                    .withTextField(camera.municipio)
                    .withTextSize(10f)
                    .withTextOffset(arrayOf(0f, 1.2f))
            )
        }
    }

    // Adapter para sitios guardados
    inner class SavedPlacesAdapter(
        private val places: List<com.example.litenav.data.model.SavedPlace>,
        private val onSelect: (com.example.litenav.data.model.SavedPlace) -> Unit,
        private val onDelete: (com.example.litenav.data.model.SavedPlace) -> Unit
    ) : RecyclerView.Adapter<SavedPlacesAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvPlaceName: TextView = view.findViewById(R.id.tvPlaceName)
            val tvPlaceAddress: TextView = view.findViewById(R.id.tvPlaceAddress)
            val btnDelete: View = view.findViewById(R.id.btnDelete)
            init {
                view.setOnClickListener { onSelect(places[adapterPosition]) }
                btnDelete.setOnClickListener { onDelete(places[adapterPosition]) }
                btnDelete.visibility = View.VISIBLE
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_search_result, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val place = places[position]
            holder.tvPlaceName.text = place.name
            holder.tvPlaceAddress.text = place.address ?: "Ubicación guardada"
        }

        override fun getItemCount(): Int = places.size
    }

    // Adapter para resultados de búsqueda
    inner class SearchAdapter(
        private val features: List<CarmenFeature>,
        private val onClick: (CarmenFeature) -> Unit
    ) : RecyclerView.Adapter<SearchAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvPlaceName: TextView = view.findViewById(R.id.tvPlaceName)
            val tvPlaceAddress: TextView = view.findViewById(R.id.tvPlaceAddress)
            init {
                view.setOnClickListener { onClick(features[adapterPosition]) }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_search_result, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val feature = features[position]
            holder.tvPlaceName.text = feature.text()
            holder.tvPlaceAddress.text = feature.placeName()?.substringAfter("${feature.text()}, ")
        }

        override fun getItemCount(): Int = features.size
    }

    override fun onMapReady(mapboxMap: MapboxMap) {
        this.mapboxMap = mapboxMap
        
        // Mover la brújula para que no la tape el buscador
        mapboxMap.uiSettings.setCompassMargins(0, 200, 30, 0)
        
        // Detectar gestos de zoom manual para guardarlos
        mapboxMap.addOnCameraMoveListener {
            if (isNavigating && isTrackingUser) {
                // Si el usuario está pellizcando o haciendo zoom manual, guardamos ese nivel
                navigationZoom = mapboxMap.cameraPosition.zoom
            }
        }
        
        mapboxMap.addOnMapClickListener {
            searchView.clearFocus()
            false
        }
        
        mapboxMap.addOnMapLongClickListener { latLng ->
            onMapLongClick(latLng)
            true
        }

        mapboxMap.setStyle(Style.MAPBOX_STREETS) { style ->
            // Cargar el icono de la cámara
            ContextCompat.getDrawable(this, R.drawable.ic_camera)?.let { drawable ->
                style.addImage("camera-icon", drawable)
            }
            // Cargar el icono del usuario
            ContextCompat.getDrawable(this, R.drawable.ic_user_location)?.let { drawable ->
                style.addImage("user-icon", drawable)
            }
            // Cargar el icono de destino
            ContextCompat.getDrawable(this, R.drawable.ic_destination_pin)?.let { drawable ->
                style.addImage("destination-pin", drawable)
            }
            
            cameraSymbolManager = SymbolManager(mapView, mapboxMap, style)
            cameraSymbolManager?.iconAllowOverlap = true
            cameraSymbolManager?.textAllowOverlap = true

            userSymbolManager = SymbolManager(mapView, mapboxMap, style)
            userSymbolManager?.iconAllowOverlap = true
            // Importante: La flecha siempre apunta hacia arriba en la pantalla
            userSymbolManager?.iconRotationAlignment = com.mapbox.mapboxsdk.style.layers.Property.ICON_ROTATION_ALIGNMENT_VIEWPORT

            lineManager = LineManager(mapView, mapboxMap, style)
        }
    }

    // Ciclo de vida de MapView
    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { super.onPause(); mapView.onPause() }
    override fun onStop() { super.onStop(); mapView.onStop() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState) }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onDestroy() { super.onDestroy(); mapView.onDestroy() }
}
