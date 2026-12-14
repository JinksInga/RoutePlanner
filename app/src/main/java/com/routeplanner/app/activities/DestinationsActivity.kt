package com.routeplanner.app.activities

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.widget.PlaceAutocomplete
import com.routeplanner.app.BuildConfig
import com.routeplanner.app.R
import com.routeplanner.app.adapters.DestinationAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.entity.DestinationEntity
import com.routeplanner.app.databinding.ActivityDestinationsBinding
import com.routeplanner.app.preferences.RoutePreferences
import com.routeplanner.app.repository.DestinationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.core.net.toUri
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import androidx.core.view.isVisible
import com.google.android.libraries.places.widget.model.AutocompleteListDensity
import com.google.android.libraries.places.widget.model.AutocompleteUiCustomization

class DestinationsActivity : Activity() {

    companion object {
        const val EXTRA_RETURN_AFTER_ADD = "returnAfterAdd"
        const val EXTRA_CREATED_DESTINATION_ID = "createdDestinationId"
        private const val AUTOCOMPLETE_REQUEST_CODE = 1001
    }

    private lateinit var binding: ActivityDestinationsBinding
    private lateinit var repository: DestinationRepository
    private lateinit var adapter: DestinationAdapter
    private lateinit var placesClient: PlacesClient
    private var pendingDestination: DestinationEntity? = null

    private val activityScope =
        CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var allDestinations = listOf<DestinationEntity>()
    private var currentQuery: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityDestinationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (!Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(
                applicationContext,
                BuildConfig.PLACES_API_KEY
            )
        }

        placesClient = Places.createClient(this)

        val database = RouteDatabase.getDatabase(this)
        repository = DestinationRepository(database.destinationDao())

        configureToolbar()
        configureRecyclerView()
        configureButtons()
        configureSearch()
        observeDestinations()

        if (intent.getBooleanExtra(EXTRA_RETURN_AFTER_ADD, false)) {
            launchNewDestinationAutocomplete()
        }

    }

    private fun configureToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun launchNewDestinationAutocomplete() {
        launchAutocomplete(null)
    }

    private fun configureRecyclerView() {
        adapter = DestinationAdapter(
            onEdit = { destination ->
                launchAutocomplete(destination)
            },
            onDelete = { destination ->
                confirmDelete(destination)
            },
            onOpenInNavigation = { destination ->
                openDestinationInNavigation(destination)
            }
        )

        binding.rvDestinations.layoutManager = LinearLayoutManager(this)
        binding.rvDestinations.adapter = adapter
    }

    private fun configureButtons()
    {
        binding.fabAddAddress.setOnClickListener {
            launchAutocomplete(null)
        }
    }

    private fun openDestinationInNavigation(destination: DestinationEntity) {
        val navigationApp = getSharedPreferences(
            "route_preferences",
            MODE_PRIVATE
        ).getString("navigation_app", "GOOGLE_MAPS")

        val label = Uri.encode(
            destination.name?.takeIf { it.isNotBlank() } ?: destination.address
        )

        val uri = when (navigationApp) {
            "WAZE" -> "https://waze.com/ul?ll=${destination.latitude},${destination.longitude}&q=$label&navigate=yes".toUri()
            else -> "https://www.google.com/maps/dir/?api=1&destination=${destination.latitude},${destination.longitude}&travelmode=driving".toUri()
        }

        val intent = Intent(Intent.ACTION_VIEW, uri)

        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                this,
                getString(R.string.toast_no_navigation_app),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun launchAutocomplete(destination: DestinationEntity?) {
        pendingDestination = destination

        try {
            val countryCode = RoutePreferences.getAddressCountry(this)
            val intent = PlaceAutocomplete.createIntent(this) {
                setCountries(listOf(countryCode))

                setAutocompleteUiCustomization(
                    AutocompleteUiCustomization.builder()
                        .listDensity(AutocompleteListDensity.MULTI_LINE)
                        .theme(R.style.Theme_RoutePlanner_PlacesAutocomplete)
                        .build())
                setInitialQuery(destination?.address ?: "")
            }

            startActivityForResult(intent, AUTOCOMPLETE_REQUEST_CODE)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.toast_error_open_places, e.message ?: ""),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun observeDestinations() {
        activityScope.launch {
            repository.getAllDestinations().collect { destinations ->
                allDestinations = destinations
                filterDestinations(currentQuery)
            }
        }
    }

    private fun configureSearch() {
        binding.searchViewAddress.setOnQueryTextListener(
            object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean {
                    currentQuery = query.orEmpty()
                    filterDestinations(currentQuery)
                    binding.searchViewAddress.clearFocus()
                    return true
                }

                override fun onQueryTextChange(newText: String?): Boolean {
                    currentQuery = newText.orEmpty()
                    filterDestinations(currentQuery)
                    return true
                }
            }
        )
    }

    private fun filterDestinations(query: String) {
        val filtered = allDestinations.filter { destination ->
            destination.address.contains(query, ignoreCase = true) ||
                    destination.name.orEmpty().contains(query, ignoreCase = true)
        }

        adapter.submitList(filtered)

        binding.tvEmpty.visibility =
            if (filtered.isEmpty()) android.view.View.VISIBLE
            else android.view.View.GONE

        binding.rvDestinations.visibility =
            if (filtered.isEmpty()) android.view.View.GONE
            else android.view.View.VISIBLE

        binding.tvEmpty.text =
            if (allDestinations.isEmpty()) {
                getString(R.string.text_empty_saved_destinations)
            } else {
                getString(R.string.text_empty_search_destinations)
            }

        binding.rvDestinations.post {
            updateAppBarScrollBehavior()
        }
    }

    private fun updateAppBarScrollBehavior() {
        val canScroll =
            binding.rvDestinations.isVisible &&
                    (binding.rvDestinations.canScrollVertically(1) ||
                            binding.rvDestinations.canScrollVertically(-1))

        val flags = if (canScroll) {
            com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
                    com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
        } else {
            0
        }

        listOf(binding.toolbar, binding.tvScreenSubtitle).forEach { view ->
            val params = view.layoutParams as? com.google.android.material.appbar.AppBarLayout.LayoutParams
            if (params != null && params.scrollFlags != flags) {
                params.scrollFlags = flags
                view.layoutParams = params
            }
        }

        if (!canScroll) {
            binding.appBarLayout.setExpanded(true, true)
        }
    }

    private fun confirmDelete(destination: DestinationEntity) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.title_dialog_delete_destination))
            .setMessage(
                getString(R.string.dialog_delete_destination_message, destination.address)
            )
            .setNegativeButton(getString(R.string.btn_action_dialog_cancel), null)
            .setPositiveButton(getString(R.string.btn_action_dialog_delete)) { _, _ ->
                activityScope.launch {
                    repository.delete(destination)
                    Toast.makeText(
                        this@DestinationsActivity,
                        getString(R.string.toast_destination_deleted),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        activityScope.cancel()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != AUTOCOMPLETE_REQUEST_CODE) {
            return
        }

        if (resultCode != RESULT_OK || data == null) {
            if (intent.getBooleanExtra(EXTRA_RETURN_AFTER_ADD, false)) {
                setResult(RESULT_CANCELED)
                finish()
            }
            return
        }

        val prediction = PlaceAutocomplete.getPredictionFromIntent(data)

        if (prediction == null) {
            Toast.makeText(
                this,
                getString(R.string.toast_place_not_identified),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val sessionToken = PlaceAutocomplete.getSessionTokenFromIntent(data)

        val placeFields = listOf(
            Place.Field.FORMATTED_ADDRESS,
            Place.Field.LOCATION
        )

        val request = FetchPlaceRequest.builder(
            prediction.placeId,
            placeFields
        )
            .setSessionToken(sessionToken)
            .build()

        placesClient.fetchPlace(request)
            .addOnSuccessListener { response ->
                val place = response.place
                val address = place.formattedAddress
                    ?: prediction.getFullText(null).toString()

                val location = place.location

                if (location == null) {
                    Toast.makeText(
                        this,
                        getString(R.string.toast_missing_coordinates),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addOnSuccessListener
                }

                saveSelectedDestination(
                    address,
                    location.latitude,
                    location.longitude
                )
            }
            .addOnFailureListener { exception ->
                Toast.makeText(
                    this,
                    getString(R.string.toast_error_fetch_place, exception.message ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun saveSelectedDestination(
        address: String,
        latitude: Double,
        longitude: Double
    ) {
        val destination = pendingDestination
        val returnAfterAdd = intent.getBooleanExtra(EXTRA_RETURN_AFTER_ADD, false)

        val inputLayout = TextInputLayout(this).apply {
            hint = getString(R.string.hint_destination_name_optional)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            setPadding(
                resources.getDimensionPixelSize(R.dimen.dialog_horizontal_padding),
                0,
                resources.getDimensionPixelSize(R.dimen.dialog_horizontal_padding),
                0
            )
        }

        val input = TextInputEditText(inputLayout.context).apply {
            setSingleLine(true)
            setText(destination?.name.orEmpty())
        }

        inputLayout.addView(input)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(
                if (destination == null) {
                    getString(R.string.title_dialog_new_destination)
                } else {
                    getString(R.string.title_dialog_edit_destination)
                }
            )
            .setMessage(getString(
                R.string.dialog_selected_address_message,
                address))
            .setView(inputLayout)
            .setNegativeButton(
                getString(R.string.btn_action_dialog_cancel))
            { dialogInterface, _ ->
                dismissOrReturnAfterCancel(dialogInterface as
                        androidx.appcompat.app.AlertDialog, returnAfterAdd)
            }
            .setPositiveButton(getString(
                R.string.btn_action_dialog_save),
                null)
            .create()

        dialog.setOnCancelListener { dialogInterface ->
            dismissOrReturnAfterCancel(dialogInterface as androidx.appcompat.app.AlertDialog, returnAfterAdd)
        }

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { button ->
                val name = input.text.toString()
                    .trim()
                    .takeIf { it.isNotEmpty() }

                val duplicate = isDuplicateDestination(
                    address = address,
                    latitude = latitude,
                    longitude = longitude,
                    excludeId = destination?.id
                )

                if (duplicate) {
                    Toast.makeText(
                        this@DestinationsActivity,
                        getString(R.string.toast_duplicate_destination),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                button.isEnabled = false
                
                activityScope.launch {
                    try {
                        if (destination == null) {
                            val newDestinationId = repository.insert(
                                DestinationEntity(
                                    address = address,
                                    name = name,
                                    latitude = latitude,
                                    longitude = longitude
                                )
                            )

                            Toast.makeText(
                                this@DestinationsActivity,
                                getString(R.string.toast_destination_saved),
                                Toast.LENGTH_SHORT
                            ).show()

                            if (intent.getBooleanExtra(EXTRA_RETURN_AFTER_ADD, false)) {
                                val resultIntent = Intent().apply {
                                    putExtra(EXTRA_CREATED_DESTINATION_ID, newDestinationId.toInt())
                                }
                                setResult(RESULT_OK, resultIntent)
                                finish()
                                return@launch
                            }
                        } else {
                            repository.update(
                                destination.copy(
                                    address = address,
                                    name = name,
                                    latitude = latitude,
                                    longitude = longitude
                                )
                            )

                            Toast.makeText(
                                this@DestinationsActivity,
                                getString(R.string.toast_destination_updated),
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        pendingDestination = null
                        if (dialog.isShowing) {
                            dialog.dismiss()
                        }
                    } catch (e: Exception) {
                        button.isEnabled = true
                        Toast.makeText(
                            this@DestinationsActivity,
                            getString(R.string.toast_error_saving_changes, e.message ?: ""),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun isDuplicateDestination(
        address: String,
        latitude: Double,
        longitude: Double,
        excludeId: Int? = null
    ): Boolean {
        val normalizedAddress = address.trim()
        val coordinateThreshold = 0.0001

        return allDestinations.any { existing ->
            if (excludeId != null && existing.id == excludeId) {
                return@any false
            }

            val sameAddress = existing.address.trim().equals(normalizedAddress, ignoreCase = true)
            val existingLat = existing.latitude
            val existingLng = existing.longitude

            val sameCoordinates = existingLat != null &&
                    existingLng != null &&
                    kotlin.math.abs(existingLat - latitude) < coordinateThreshold &&
                    kotlin.math.abs(existingLng - longitude) < coordinateThreshold

            sameAddress || sameCoordinates
        }
    }

    private fun dismissOrReturnAfterCancel(
        dialog: androidx.appcompat.app.AlertDialog,
        returnAfterAdd: Boolean
    ) {
        pendingDestination = null
        if (dialog.isShowing) {
            dialog.dismiss()
        }
        if (returnAfterAdd) {
            finish()
        }
    }

}