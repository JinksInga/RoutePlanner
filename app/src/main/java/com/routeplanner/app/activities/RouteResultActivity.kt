package com.routeplanner.app.activities

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.routeplanner.app.adapters.OptimizedRouteAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.entity.RouteStopEntity
import com.routeplanner.app.databinding.ActivityRouteResultBinding
import com.routeplanner.app.repository.DestinationRepository
import com.routeplanner.app.repository.RouteRepository
import kotlinx.coroutines.launch
import com.routeplanner.app.repository.RouteStopRepository
import kotlinx.coroutines.flow.collectLatest
import android.content.Intent
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.recyclerview.widget.ConcatAdapter
import com.routeplanner.app.R
import com.routeplanner.app.adapters.RouteHeaderAdapter
import com.routeplanner.app.data.database.entity.RouteEntity
import kotlinx.coroutines.flow.first
import androidx.core.net.toUri

class RouteResultActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_DESTINATION_IDS = "extra_destination_ids"
        const val EXTRA_ROUTE_ID = "extra_route_id"
        const val EXTRA_RETURN_TO_ROUTE_LIST = "extra_return_to_route_list"
    }

    private lateinit var binding: ActivityRouteResultBinding
    private lateinit var pendingAdapter: OptimizedRouteAdapter
    private lateinit var completedAdapter: OptimizedRouteAdapter
    private lateinit var pendingHeaderAdapter: RouteHeaderAdapter
    private lateinit var completedHeaderAdapter: RouteHeaderAdapter
    private lateinit var repository: DestinationRepository
    private lateinit var routeRepository: RouteRepository
    private lateinit var routeStopRepository: RouteStopRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityRouteResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Configurar Toolbar
        setSupportActionBar(binding.toolbar)

        supportActionBar?.setDisplayShowTitleEnabled(false)

        // Activar flecha de navegación
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        // Acción de la flecha
        binding.toolbar.setNavigationOnClickListener {
            handleBackNavigation()
        }

        // Acción del botón atrás de Android
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleBackNavigation()
                }
            }
        )

        val database = RouteDatabase.getDatabase(applicationContext)

        repository = DestinationRepository(database.destinationDao())

        routeStopRepository = RouteStopRepository(database.routeStopDao())

        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database
        )

        binding.cardReturnToOrigin.setOnClickListener {

            lifecycleScope.launch {
                try {
                    val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)
                    if (routeId == -1) return@launch

                    val route = routeRepository.getRouteById(routeId)
                        ?: return@launch

                    if (route.returnToOrigin && route.returnToOriginCompleted) {
                        showFinishRouteSuggestion()
                    } else {
                        navigateToOrigin()
                    }

                } catch (_: Exception) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_status_query_error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        binding.ivReturnToOriginStatus.setOnClickListener {

            lifecycleScope.launch {
                try {
                    val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)
                    if (routeId == -1) return@launch

                    val route = routeRepository.getRouteById(routeId)
                        ?: return@launch

                    val stops = routeRepository.getStopsForRoute(routeId)

                    val allStopsCompleted = stops.isNotEmpty() &&
                            stops.all { it.isCompleted }

                    if (route.returnToOrigin &&
                        !route.returnToOriginCompleted &&
                        allStopsCompleted
                    ) {
                        confirmReturnToOrigin()
                    } else if (route.returnToOrigin &&
                        !route.returnToOriginCompleted
                    ) {
                        Toast.makeText(
                            this@RouteResultActivity,
                            getString(R.string.toast_return_origin_pending),
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                } catch (e: Exception) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(
                            R.string.toast_error_querying_route,
                            e.message),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        configureRecyclerView()
        loadRoute()
    }

    private fun handleBackNavigation() {

        val returnToRouteList = intent.getBooleanExtra(
            EXTRA_RETURN_TO_ROUTE_LIST,
            false
        )

        if (returnToRouteList) {
            finish()
        } else {
            returnToMainActivity()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_route_result, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {

        return when (item.itemId) {

            R.id.action_edit_route -> {
                val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

                if (routeId != -1) {
                    val editIntent = Intent(
                        this,
                        EditRouteActivity::class.java
                    )
                    editIntent.putExtra(EXTRA_ROUTE_ID, routeId)
                    startActivity(editIntent)
                }

                true
            }

            R.id.action_pause_resume -> {
                togglePauseResumeRoute()
                true
            }

            R.id.action_finish_route -> {
                confirmFinishRoute()
                true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun togglePauseResumeRoute() {

        val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

        if (routeId == -1) {
            Toast.makeText(
                this,
                getString(R.string.toast_route_not_found),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        lifecycleScope.launch {
            try {
                val route = routeRepository.getRouteById(routeId)

                if (route == null) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_not_found),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                if (route.status == "ACTIVE") {
                    routeRepository.pauseRoute(routeId)

                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_paused),
                        Toast.LENGTH_SHORT
                    ).show()

                } else if (route.status == "PAUSED") {
                    routeRepository.resumeRoute(routeId)

                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_resumed),
                        Toast.LENGTH_SHORT
                    ).show()
                }

                updatePauseResumeMenuItem(
                    if (route.status == "ACTIVE") "PAUSED" else "ACTIVE"
                )

            } catch (e: Exception) {
                Toast.makeText(
                    this@RouteResultActivity,
                    getString(
                        R.string.toast_route_status_error,
                        e.localizedMessage),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun updatePauseResumeMenuItem(status: String) {

        val menuItem = binding.toolbar.menu.findItem(
            R.id.action_pause_resume
        )

        menuItem?.title = if (status == "PAUSED") {
            getString(R.string.menu_resume_route)
        } else {
            getString(R.string.menu_pause_route)
        }

        menuItem?.setIcon(
            if (status == "PAUSED") {
                R.drawable.ic_play_route_24
            } else {
                R.drawable.ic_pause_route_24
            }
        )
    }

    private fun confirmFinishRoute() {

        lifecycleScope.launch {
            try {
                val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

                if (routeId == -1) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_not_found),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val route = routeRepository.getRouteById(routeId)

                if (route == null) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_not_found),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                // Comprobar si todavía está pendiente regresar al origen.
                if (route.returnToOrigin && !route.returnToOriginCompleted) {
                    androidx.appcompat.app.AlertDialog.Builder(this@RouteResultActivity)
                        .setTitle(getString(R.string.title_dialog_return_pending))
                        .setMessage(getString(R.string.dialog_return_pending_message))
                        .setPositiveButton(getString(R.string.btn_dialog_understood), null)
                        .show()
                    return@launch
                }

                androidx.appcompat.app.AlertDialog.Builder(this@RouteResultActivity)
                    .setTitle(getString(R.string.title_dialog_finish_route))
                    .setMessage(getString(R.string.dialog_finish_route_message))
                    .setNegativeButton(getString(R.string.btn_dialog_cancel), null)
                    .setPositiveButton(R.string.btn_dialog_finish) { _, _ ->
                        lifecycleScope.launch {
                            try {
                                routeRepository.finishRoute(routeId)

                                Toast.makeText(
                                    this@RouteResultActivity,
                                    getString(R.string.toast_route_finished),
                                    Toast.LENGTH_SHORT
                                ).show()

                                returnToMainActivity()

                            } catch (e: Exception) {
                                Toast.makeText(
                                    this@RouteResultActivity,
                                    getString(
                                        R.string.toast_route_finish_error,
                                        e.message),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    .show()

            } catch (e: Exception) {
                Toast.makeText(
                    this@RouteResultActivity,
                    getString(
                        R.string.toast_route_check_error,
                        e.message),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun configureRecyclerView() {

        // Encabezado de pendientes
        pendingHeaderAdapter = RouteHeaderAdapter(getString(R.string.title_header_adapter_pending))

        // Encabezado de completadas
        completedHeaderAdapter = RouteHeaderAdapter(getString(R.string.title_header_adapter_completed))

        // Adaptador de paradas pendientes
        pendingAdapter = OptimizedRouteAdapter(
            onCompleteStop = { stop ->
                completeStop(stop)
            },
            showCompleteButton = true,
            onNavigateToStop = { stop ->
                navigateToCoordinates(stop.latitude, stop.longitude)
            }
        )

        // Adaptador de paradas completadas
        completedAdapter = OptimizedRouteAdapter(
            onCompleteStop = { stop ->
                reopenStop(stop)
            },
            showCompleteButton = false,
            onNavigateToStop = { stop ->
                navigateToCoordinates(stop.latitude, stop.longitude)
            }
        )

        // Un único RecyclerView con los cuatro adaptadores
        val concatAdapter = ConcatAdapter(
            pendingHeaderAdapter,
            pendingAdapter,
            completedHeaderAdapter,
            completedAdapter
        )

        binding.rvRouteStops.layoutManager =
            LinearLayoutManager(this)

        binding.rvRouteStops.adapter = concatAdapter
    }

    private fun navigateToOrigin() {
        val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

        if (routeId == -1) return

        lifecycleScope.launch {
            try {
                val route = routeRepository.getRouteById(routeId)

                if (route == null) {
                    Toast.makeText(
                        this@RouteResultActivity,
                        getString(R.string.toast_route_not_found),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                navigateToCoordinates(
                    route.originLatitude,
                    route.originLongitude
                )

            } catch (_: Exception) {
                Toast.makeText(
                    this@RouteResultActivity,
                    getString(R.string.toast_origin_fetch_error),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun navigateToCoordinates(latitude: Double, longitude: Double) {
        val navigationApp = getSharedPreferences(
            "route_preferences",
            MODE_PRIVATE
        ).getString("navigation_app", "GOOGLE_MAPS")

        try {
            if (navigationApp == "WAZE") {

                val wazeIntent = Intent(
                    Intent.ACTION_VIEW,
                    "waze://?ll=$latitude,$longitude&navigate=yes".toUri()
                ).apply {
                    setPackage("com.waze")
                }

                if (wazeIntent.resolveActivity(packageManager) != null) {
                    startActivity(wazeIntent)
                } else {
                    val webIntent = Intent(
                        Intent.ACTION_VIEW,
                        "https://waze.com/ul?ll=$latitude,$longitude&navigate=yes".toUri()
                    )
                    startActivity(webIntent)
                }

            } else {
                val googleIntent = Intent(
                    Intent.ACTION_VIEW,
                    "google.navigation:q=$latitude,$longitude".toUri()
                ).apply {
                    setPackage("com.google.android.apps.maps")
                }

                startActivity(googleIntent)
            }

        } catch (_: Exception) {
            Toast.makeText(
                this,
                getString(R.string.toast_navigation_error),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun reopenStop(stop: RouteStopEntity) {

        lifecycleScope.launch {
            try {
                routeStopRepository.reopenStop(stop.id)

                Toast.makeText(
                    this@RouteResultActivity,
                    getString(R.string.toast_stop_reopened),
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {

                Toast.makeText(
                    this@RouteResultActivity,getString(
                        R.string.toast_stop_reopen_error,
                        e.localizedMessage),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun completeStop(stop: RouteStopEntity) {

        lifecycleScope.launch {
            try {
                routeStopRepository.completeStop(stop.id)

                Toast.makeText(
                    this@RouteResultActivity,
                    getString(R.string.toast_stop_completed),
                    Toast.LENGTH_SHORT
                ).show()

                checkIfAllStopsCompleted()

            } catch (e: Exception) {

                Toast.makeText(
                    this@RouteResultActivity,
                    getString(R.string.toast_stop_complete_error,e.localizedMessage),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private suspend fun checkIfAllStopsCompleted() {

        val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

        if (routeId == -1) return

        val stops = routeStopRepository
            .getStopsByRoute(routeId)
            .first()

        if (stops.isNotEmpty() && stops.all { it.isCompleted }) {
            showFinishRouteSuggestion()
        }
    }

    private fun showFinishRouteSuggestion() {

        lifecycleScope.launch {
            val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)
            if (routeId == -1) return@launch

            val route = routeRepository.getRouteById(routeId) ?: return@launch

            if (route.returnToOrigin && !route.returnToOriginCompleted) {

                androidx.appcompat.app.AlertDialog.Builder(this@RouteResultActivity)
                    .setTitle(getString(R.string.title_dialog_all_deliveries))
                    .setMessage(getString(R.string.dialog_all_deliveries_return_message))
                    .setPositiveButton(getString(R.string.btn_dialog_understood), null)
                    .show()

            } else {

                androidx.appcompat.app.AlertDialog.Builder(this@RouteResultActivity)
                    .setTitle(getString(R.string.title_dialog_all_stops))
                    .setMessage(getString(R.string.dialog_all_stops_finish_message))
                    .setNegativeButton(getString(R.string.btn_dialog_later), null)
                    .setPositiveButton(getString(R.string.btn_dialog_finish_route)) { _, _ ->
                        confirmFinishRoute()
                    }
                    .show()
            }
        }
    }

    private fun loadRoute() {

        val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

        if (routeId == -1) {
            Toast.makeText(
                this,
                getString(R.string.toast_invalid_route),
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }

        lifecycleScope.launch {

            val route = routeRepository.getRouteById(routeId)

            if (route == null) {
                Toast.makeText(
                    this@RouteResultActivity,
                    getString(R.string.toast_route_not_found),
                    Toast.LENGTH_LONG
                ).show()

                finish()
                return@launch
            }

            binding.tvRouteTitle.text = route.name
            binding.tvRouteOriginAddress.text = route.originAddress
            updateReturnToOriginCard(route)
            updatePauseResumeMenuItem(route.status)

            routeStopRepository
                .getStopsByRoute(routeId)
                .collectLatest { stops ->

                    if (stops.isEmpty()) {
                        Toast.makeText(
                            this@RouteResultActivity,
                            getString(R.string.toast_stops_fetch_error),
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                        return@collectLatest
                    }

                    // Recuperar los nombres de las paradas antiguas.
                    val stopsWithNames = stops.map { stop ->

                        if (stop.nameSnapshot.isNullOrBlank() &&
                            stop.destinationId != null)
                        {
                            val destination = repository.getDestination(
                                stop.destinationId)

                            if (!destination?.name.isNullOrBlank()) {
                                stop.copy(nameSnapshot = destination.name)
                            }
                            else
                            {
                                stop
                            }
                        }
                        else
                        {
                            stop
                        }
                    }

                    val pendingStops = stopsWithNames
                        .filter { !it.isCompleted }

                    val completedStops = stopsWithNames
                        .filter { it.isCompleted }
                        .sortedBy { it.completedAt }

                    // Actualizar las dos listas.
                    pendingAdapter.submitList(pendingStops)
                    completedAdapter.submitList(completedStops)

                    // Actualizar los contadores.
                    pendingHeaderAdapter.updateCount(pendingStops.size)
                    completedHeaderAdapter.updateCount(completedStops.size)

                    val completedCount = completedStops.size

                    binding.tvRouteSummary.text = getString(
                        R.string.text_route_summary_format,
                        stopsWithNames.size,
                        completedCount)
                }
        }
    }

    private fun returnToMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        startActivity(intent)
        finish()
    }

    private fun confirmReturnToOrigin() {

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.title_dialog_confirm_return))
            .setMessage(getString(R.string.dialog_confirm_return_message))
            .setNegativeButton(getString(R.string.btn_dialog_not_yet), null)
            .setPositiveButton(getString(R.string.btn_dialog_arrived)) { _, _ ->

                lifecycleScope.launch {
                    try {
                        val routeId = intent.getIntExtra(EXTRA_ROUTE_ID, -1)

                        if (routeId == -1) return@launch

                        val route = routeRepository.getRouteById(routeId)
                            ?: return@launch

                        routeRepository.update(
                            route.copy(
                                returnToOriginCompleted = true,
                                updatedAt = System.currentTimeMillis()
                            )
                        )

                        updateReturnToOriginCard(
                            route.copy(returnToOriginCompleted = true)
                        )

                        Toast.makeText(
                            this@RouteResultActivity,
                            getString(R.string.toast_return_origin_confirmed),
                            Toast.LENGTH_SHORT
                        ).show()

                        confirmFinishRoute()

                    } catch (e: Exception) {
                        Toast.makeText(
                            this@RouteResultActivity,
                            getString(R.string.toast_return_origin_error,e.message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .show()
    }


    private fun updateReturnToOriginCard(route: RouteEntity) {

        val statusColor = when {
            !route.returnToOrigin -> R.color.rp_primary
            route.returnToOriginCompleted -> R.color.rp_success
            else -> R.color.rp_warning
        }

        val color = androidx.core.content.ContextCompat.getColor(
            this,
            statusColor
        )

        // Cambiar el color del icono de estado
        when {
            !route.returnToOrigin -> {
                binding.ivReturnToOriginStatus.setImageResource(
                    R.drawable.ic_arrow_circle_right_24
                )
                binding.ivReturnToOriginStatus.contentDescription =
                    getText(R.string.content_description_return_origin_default)
            }

            route.returnToOriginCompleted -> {
                binding.ivReturnToOriginStatus.setImageResource(
                    R.drawable.ic_check_circle_24
                )
                binding.ivReturnToOriginStatus.contentDescription =
                    getText(R.string.content_description_return_origin_complete)
            }

            else -> {
                binding.ivReturnToOriginStatus.setImageResource(
                    R.drawable.ic_warning_triangle_24
                )
                binding.ivReturnToOriginStatus.contentDescription =
                    getText(R.string.content_description_return_origin_pending)
            }
        }

        binding.ivReturnToOriginStatus.setColorFilter(color)

        // Cambiar también el color del icono de casa y del título
        binding.ivOriginIcon.setColorFilter(color)
        binding.tvOriginTitle.setTextColor(color)
    }


}