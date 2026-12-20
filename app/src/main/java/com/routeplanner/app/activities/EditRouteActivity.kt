package com.routeplanner.app.activities

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.widget.PlaceAutocomplete
import com.google.android.libraries.places.widget.model.AutocompleteListDensity
import com.google.android.libraries.places.widget.model.AutocompleteUiCustomization
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.routeplanner.app.BuildConfig
import com.routeplanner.app.R
import com.routeplanner.app.adapters.EditRouteStopAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.entity.DestinationEntity
import com.routeplanner.app.data.database.entity.RouteStopEntity
import com.routeplanner.app.databinding.ActivityEditRouteBinding
import com.routeplanner.app.preferences.RoutePreferences
import com.routeplanner.app.repository.DestinationRepository
import com.routeplanner.app.repository.RouteRepository
import com.routeplanner.app.repository.RouteStopRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class EditRouteActivity : AppCompatActivity()
{
    private lateinit var binding: ActivityEditRouteBinding
    private lateinit var routeRepository: RouteRepository
    private lateinit var routeStopRepository: RouteStopRepository
    private lateinit var destinationRepository: DestinationRepository
    private lateinit var adapter: EditRouteStopAdapter
    private lateinit var placesClient: PlacesClient
    private var editedOriginAddress: String? = null
    private var editedOriginLatitude: Double? = null
    private var editedOriginLongitude: Double? = null
    private var routeId: Int = -1
    private var sourceRouteId: Int = -1
    private var lastCollapseState: Boolean? = null
    private val editedStops = mutableListOf<RouteStopEntity>()
    private val savedDestinationLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK)
            {
                val destinationId = result.data?.getIntExtra(
                    SelectDestinationsActivity.EXTRA_SELECTED_DESTINATION_ID,
                    -1
                ) ?: -1

                if (destinationId != -1)
                {
                    lifecycleScope.launch {
                        val destination = destinationRepository.getDestination(destinationId)
                        if (destination != null)
                        {
                            addSavedDestination(destination)
                        }
                    }
                }
            }
        }

    private val originAutocompleteLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val data = result.data

            if (result.resultCode != RESULT_OK || data == null)
            {
                return@registerForActivityResult
            }

            val prediction =
                PlaceAutocomplete.getPredictionFromIntent(data)
                    ?: return@registerForActivityResult

            val sessionToken =
                PlaceAutocomplete.getSessionTokenFromIntent(data)

            val placeFields = listOf(
                Place.Field.FORMATTED_ADDRESS,
                Place.Field.LOCATION)

            val request = FetchPlaceRequest.builder(
                prediction.placeId,
                placeFields)

                .setSessionToken(sessionToken)
                .build()

            placesClient.fetchPlace(request)
                .addOnSuccessListener { response ->

                    val place = response.place

                    val address = place.formattedAddress
                        ?: prediction.getFullText(null).toString()

                    val location = place.location

                    if (location == null)
                    {
                        Toast.makeText(
                            this,
                            getString(R.string.banner_message_google_no_coordinates),
                            Toast.LENGTH_LONG).show()

                        return@addOnSuccessListener
                    }

                    editedOriginAddress = address
                    editedOriginLatitude = location.latitude
                    editedOriginLongitude = location.longitude

                    binding.etEditRouteOrigin.setText(address)

                }
                .addOnFailureListener { exception ->
                    Toast.makeText(
                        this,
                        exception.localizedMessage ?: "Error al recuperar la dirección",
                        Toast.LENGTH_LONG).show()
                }
        }

    override fun onCreate(savedInstanceState: Bundle?)
    {
        super.onCreate(savedInstanceState)

        binding = ActivityEditRouteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (!Places.isInitialized())
        {
            Places.initializeWithNewPlacesApiEnabled(
                applicationContext,
                BuildConfig.PLACES_API_KEY)
        }

        placesClient = Places.createClient(this)

        setSupportActionBar(binding.toolbar)

        configureSaveButtonOnCollapse()

        val isReusedRoute =
            intent.getBooleanExtra(
                "open_route_result_after_save",
                false)

        supportActionBar?.title = if (isReusedRoute)
        {
            getString(R.string.title_reused_route)
        }
        else
        {
            getString(R.string.title_edit_route)
        }

        val requestedRouteId = intent.getIntExtra(
            RouteResultActivity.EXTRA_ROUTE_ID,
            -1
        )

        if (isReusedRoute)
        {
            sourceRouteId = requestedRouteId
        }
        else
        {
            routeId = requestedRouteId
        }

        if ((isReusedRoute && sourceRouteId == -1) ||
            (!isReusedRoute && routeId == -1))
        {
            Toast.makeText(
                this,
                getString(R.string.toast_invalid_route),
                Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val database = RouteDatabase.getDatabase(applicationContext)
        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database
        )
        routeStopRepository = RouteStopRepository(database.routeStopDao())
        destinationRepository = DestinationRepository(database.destinationDao())

        configureRecyclerView()

        binding.toolbar.setNavigationOnClickListener {
            handleEditBackNavigation()
        }

        binding.etEditRouteOrigin.setOnClickListener {
            launchOriginAutocomplete()
        }


        val whiteHintColor = ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.rp_surface)
        )

        binding.tilEditRouteName.defaultHintTextColor = whiteHintColor

        binding.tilEditRouteOrigin.setEndIconOnClickListener {
            launchOriginAutocomplete()
        }
        binding.tilEditRouteOrigin.defaultHintTextColor = whiteHintColor

        binding.btnSaveRoute.setOnClickListener {
            saveChanges()
        }

        binding.fabAddRouteStop.setOnClickListener {
            showSavedDestinations()
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true)
            {
                override fun handleOnBackPressed()
                {
                    handleEditBackNavigation()
                }
            }
        )

        loadRoute()
    }

    private fun configureSaveButtonOnCollapse()
    {
        binding.appBarLayout.addOnOffsetChangedListener {
                appBarLayout, verticalOffset ->

            val isCollapsed =
                verticalOffset <= -appBarLayout.totalScrollRange

            // Solo actuar cuando cambia el estado
            if (lastCollapseState == isCollapsed) {
                return@addOnOffsetChangedListener
            }

            lastCollapseState = isCollapsed

            // Botón Guardar: transparencia y escala
            binding.btnSaveRoute.animate()
                .alpha(0f)
                .scaleX(0.85f)
                .scaleY(0.85f)
                .setDuration(180)
                .withEndAction {

                    binding.btnSaveRoute.text = if (isCollapsed) {
                        ""
                    } else {
                        getString(R.string.btn_save_route_changes)
                    }

                    binding.btnSaveRoute.iconPadding = if (isCollapsed) {
                        0
                    } else {
                        resources.getDimensionPixelSize(
                            R.dimen.save_button_icon_padding
                        )
                    }

                    binding.btnSaveRoute.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(250)
                        .start()
                }
                .start()

            // Subtítulo de la Toolbar
            binding.toolbar.animate()
                .alpha(0f)
                .setDuration(180)
                .withEndAction {

                    supportActionBar?.subtitle = if (isCollapsed) {
                        binding.etEditRouteName.text?.toString()?.trim().orEmpty()
                    } else {
                        ""
                    }

                    binding.toolbar.animate()
                        .alpha(1f)
                        .setDuration(250)
                        .start()
                }
                .start()
        }

        binding.btnSaveRoute.contentDescription =
            getString(R.string.btn_save_route_changes)
    }

    private fun launchOriginAutocomplete()
    {
        try
        {
            val countryCode = RoutePreferences.getAddressCountry(this)

            val intent = PlaceAutocomplete.createIntent(this)
            {
                setCountries(listOf(countryCode))

                setAutocompleteUiCustomization(
                    AutocompleteUiCustomization.builder()
                        .listDensity(AutocompleteListDensity.MULTI_LINE)
                        .theme(R.style.Theme_RoutePlanner_PlacesAutocomplete)
                        .build())
            }

            originAutocompleteLauncher.launch(intent)

        }
        catch (e: Exception)
        {
            Toast.makeText(
                this,
                getString(
                    R.string.location_google_places_not_opened,
                    e.message
                ),Toast.LENGTH_LONG).show()
        }
    }

    private fun handleEditBackNavigation() {

        val isReusedRoute = intent.getBooleanExtra(
            "open_route_result_after_save",
            false
        )

        // La edición normal conserva su comportamiento actual
        if (!isReusedRoute) {
            finish()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.title_dialog_cancel_reused_route)
            .setMessage(R.string.message_dialog_cancel_reused_route)
            .setNegativeButton(R.string.btn_dialog_continue_editing, null)
            .setPositiveButton(R.string.btn_dialog_exit_without_saving) { _, _ ->
                finish()
            }
            .show()
    }

    private fun openRouteResult()
    {
        val resultIntent =
            Intent(
                this,
                RouteResultActivity::class.java).apply {
                putExtra(
                    RouteResultActivity.EXTRA_ROUTE_ID,
                    routeId)
            }
        startActivity(resultIntent)
        finish()
    }

    private fun configureRecyclerView()
    {
        adapter = EditRouteStopAdapter(
            onMoveUp = { stop -> moveStop(stop, -1) },
            onMoveDown = { stop -> moveStop(stop, 1) },
            onRemove = { stop -> removeStop(stop) })

        binding.rvEditRouteStops.layoutManager = LinearLayoutManager(this)
        binding.rvEditRouteStops.adapter = adapter
    }

    private fun showSavedDestinations()
    {
        val intent = Intent(
            this,
            SelectDestinationsActivity::class.java).apply {
            putExtra(
                SelectDestinationsActivity.EXTRA_PICK_SINGLE_DESTINATION,
                true)
        }

        savedDestinationLauncher.launch(intent)
    }

    private fun addSavedDestination(destination: DestinationEntity)
    {
        val alreadyAdded = editedStops.any {
            it.destinationId != null && it.destinationId == destination.id
        }

        if (alreadyAdded)
        {
            Toast.makeText(
                this,
                getString(R.string.toast_destination_already_in_route),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val latitude = destination.latitude
        val longitude = destination.longitude

        if (latitude == null || longitude == null)
        {
            Toast.makeText(
                this,
                getString(R.string.toast_missing_coordinates),
                Toast.LENGTH_SHORT).show()
            return
        }

        val newStop = RouteStopEntity(
            id = 0,
            routeId = routeId,
            destinationId = destination.id,
            addressSnapshot = destination.address,
            nameSnapshot = destination.name,
            latitude = latitude,
            longitude = longitude,
            stopOrder = editedStops.size + 1,
            isCompleted = false,
            completedAt = null)

        editedStops.add(newStop)
        updateStopOrders()

        adapter.submitList(editedStops.toList()) {
            adapter.highlightStop(newStop)

            binding.rvEditRouteStops.post {
                val layoutManager =
                    binding.rvEditRouteStops.layoutManager
                            as? LinearLayoutManager
                        ?: return@post

                layoutManager.scrollToPositionWithOffset(
                    editedStops.lastIndex,
                    0
                )
            }
        }

        Toast.makeText(
            this,
            getString(R.string.toast_stop_added_pending_save),
            Toast.LENGTH_SHORT).show()
    }

    private fun loadRoute()
    {
        lifecycleScope.launch {
            try {
                val isReusedRoute = intent.getBooleanExtra(
                    "open_route_result_after_save",
                    false
                )

                val originalRouteId = if (isReusedRoute) {
                    sourceRouteId
                } else {
                    routeId
                }

                val route = routeRepository.getRouteById(originalRouteId)

                if (
                    route == null ||
                    (isReusedRoute && route.status != "FINISHED") ||
                    (!isReusedRoute && route.status == "FINISHED")
                ) {
                    Toast.makeText(
                        this@EditRouteActivity,
                        getString(R.string.toast_route_cannot_be_modified),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@launch
                }

                binding.etEditRouteName.setText(route.name)

                binding.etEditRouteOrigin.setText(route.originAddress)

                val stops = routeStopRepository
                    .getStopsByRoute(originalRouteId)
                    .first()

                val stopsWithNames = stops.map { stop ->
                    var updatedStop = stop

                    if (
                        stop.nameSnapshot.isNullOrBlank() &&
                        stop.destinationId != null
                    ) {
                        val destination = destinationRepository
                            .getDestination(stop.destinationId)

                        if (destination != null &&
                            !destination.name.isNullOrBlank()
                        ) {
                            updatedStop = stop.copy(
                                nameSnapshot = destination.name
                            )
                        }
                    }

                    if (isReusedRoute) {
                        updatedStop.copy(
                            id = 0,
                            routeId = -1,
                            isCompleted = false,
                            completedAt = null
                        )
                    } else {
                        updatedStop
                    }
                }

                editedStops.clear()
                editedStops.addAll(stopsWithNames)

                updateStopOrders()
                adapter.submitList(editedStops.toList())
            }
            catch (e: CancellationException) {
                throw e
            }
            catch (e: Exception) {
                Toast.makeText(
                    this@EditRouteActivity,
                    getString(
                        R.string.toast_error_loading_route,
                        e.message ?: ""
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun moveStop(stop: RouteStopEntity, direction: Int)
    {
        val currentIndex = editedStops.indexOf(stop)
        if (currentIndex == -1) return

        val newIndex = currentIndex + direction
        if (newIndex !in editedStops.indices) return

        if (editedStops[currentIndex].isCompleted ||
            editedStops[newIndex].isCompleted
        ) {
            Toast.makeText(
                this,
                getString(R.string.toast_cannot_move_completed_stop),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val current = editedStops[currentIndex]

        editedStops[currentIndex] = editedStops[newIndex]
        editedStops[newIndex] = current

        updateStopOrders()

        val movedStop = editedStops[newIndex]

        adapter.submitList(editedStops.toList()) {
            binding.appBarLayout.setExpanded(false, true)
            adapter.highlightStop(movedStop)

            binding.rvEditRouteStops.post {
                val layoutManager =
                    binding.rvEditRouteStops.layoutManager
                            as? LinearLayoutManager
                        ?: return@post

                layoutManager.scrollToPositionWithOffset(newIndex, 0)
            }
        }
    }

    private fun updateStopOrders()
    {
        editedStops.indices.forEach { index ->
            editedStops[index] =
                editedStops[index].copy(stopOrder = index + 1)
        }
    }

    private fun removeStop(stop: RouteStopEntity)
    {
        if (stop.isCompleted) return

        editedStops.remove(stop)
        updateStopOrders()
        adapter.submitList(editedStops.toList())
    }

    private fun saveChanges()
    {
        lifecycleScope.launch {
            try
            {
                val isReusedRoute = intent.getBooleanExtra(
                    "open_route_result_after_save",
                    false
                )

                val routeToLoad = if (isReusedRoute) {
                    sourceRouteId
                } else {
                    routeId
                }

                val route = routeRepository.getRouteById(routeToLoad)

                if (route == null ||
                    (isReusedRoute && route.status != "FINISHED") ||
                    (!isReusedRoute && route.status == "FINISHED"))
                {
                    Toast.makeText(
                        this@EditRouteActivity,
                        getString(R.string.toast_route_cannot_be_modified),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@launch
                }

                val newRouteName = binding.etEditRouteName.text
                    ?.toString()
                    ?.trim()
                    .orEmpty()

                if (newRouteName.isBlank())
                {
                    binding.tilEditRouteName.error =
                        getString(R.string.error_edittext_route_name_required)
                    binding.etEditRouteName.requestFocus()
                    return@launch
                }

                binding.tilEditRouteName.error = null

                if (isReusedRoute)
                {
                    val newRouteId = routeRepository.createReusedRoute(
                        sourceRouteId = sourceRouteId,
                        newRouteName = newRouteName,
                        originAddress = editedOriginAddress ?: route.originAddress,
                        originLatitude = editedOriginLatitude ?: route.originLatitude,
                        originLongitude = editedOriginLongitude ?: route.originLongitude,
                        editedStops = editedStops.toList()
                    )

                    if (newRouteId == null)
                    {
                        Toast.makeText(
                            this@EditRouteActivity,
                            getString(R.string.toast_route_cannot_be_modified),
                            Toast.LENGTH_LONG
                        ).show()

                        /* El return@launch es importante:
                        * Evita que después se ejecute el código de actualización normal
                        * sobre la ruta original.*/
                        return@launch
                    }

                    // Ahora la nueva ruta ya existe en Room
                    routeId = newRouteId.toInt()

                    Toast.makeText(
                        this@EditRouteActivity,
                        getString(R.string.toast_changes_saved),
                        Toast.LENGTH_SHORT
                    ).show()

                    openRouteResult()
                    return@launch
                }

                val originalStops = routeStopRepository
                    .getStopsByRoute(routeId)
                    .first()

                val completedIds = originalStops
                    .filter { it.isCompleted }
                    .map { it.id }
                    .toSet()

                val editedCompletedIds = editedStops
                    .filter { it.isCompleted }
                    .map { it.id }
                    .toSet()

                if (completedIds != editedCompletedIds)
                {
                    Toast.makeText(
                        this@EditRouteActivity,
                        getString(R.string.toast_cannot_delete_completed_stops),
                        Toast.LENGTH_LONG).show()
                    return@launch
                }

                val editedIds = editedStops
                    .mapNotNull { if (it.id != 0) it.id else null }
                    .toSet()

                originalStops
                    .filter { it.id !in editedIds && !it.isCompleted }
                    .forEach { routeStopRepository.delete(it) }

                editedStops.forEachIndexed { index, stop ->
                    val updatedStop = stop.copy(stopOrder = index + 1)

                    if (updatedStop.id == 0)
                    {
                        routeStopRepository.insert(updatedStop)
                    }
                    else
                    {
                        routeStopRepository.update(updatedStop)
                    }
                }

                routeRepository.update(
                    route.copy(name = newRouteName,
                        originAddress = editedOriginAddress ?: route.originAddress,
                        originLatitude = editedOriginLatitude ?: route.originLatitude,
                        originLongitude = editedOriginLongitude ?: route.originLongitude,
                        updatedAt = System.currentTimeMillis()))

                Toast.makeText(
                    this@EditRouteActivity,
                    getString(R.string.toast_changes_saved),
                    Toast.LENGTH_SHORT).show()

                val openRouteResult =
                    intent.getBooleanExtra(
                        "open_route_result_after_save",
                        false)

                if (openRouteResult)
                {
                    val resultIntent = Intent(
                        this@EditRouteActivity,
                        RouteResultActivity::class.java).apply {
                        putExtra(
                            RouteResultActivity.EXTRA_ROUTE_ID,
                            routeId)
                    }
                    startActivity(resultIntent)
                }
                finish()
            }
            catch (e: Exception)
            {
                Toast.makeText(
                    this@EditRouteActivity,
                    getString(
                        R.string.toast_error_saving_changes,
                        e.message ?: ""),
                    Toast.LENGTH_LONG).show()
            }
        }
    }

}