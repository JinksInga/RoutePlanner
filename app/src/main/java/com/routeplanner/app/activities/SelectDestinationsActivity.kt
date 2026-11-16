package com.routeplanner.app.activities

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.routeplanner.app.R
import com.routeplanner.app.RouteOptimizer
import com.routeplanner.app.adapters.RouteDestinationAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.entity.RouteEntity
import com.routeplanner.app.data.database.entity.RouteStopEntity
import com.routeplanner.app.databinding.ActivitySelectDestinationsBinding
import com.routeplanner.app.repository.DestinationRepository
import com.routeplanner.app.repository.RouteRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SelectDestinationsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PICK_SINGLE_DESTINATION =
            "extra_pick_single_destination"

        const val EXTRA_SELECTED_DESTINATION_ID =
            "extra_selected_destination_id"
    }

    private lateinit var binding: ActivitySelectDestinationsBinding
    private lateinit var adapter: RouteDestinationAdapter
    private lateinit var repository: DestinationRepository
    private lateinit var routeRepository: RouteRepository

    private val preferences by lazy {
        getSharedPreferences("route_preferences", MODE_PRIVATE)
    }

    // Datos recibidos desde NewRouteActivity.
    private var routeName: String = ""
    private var originLatitude: Double = 0.0
    private var originLongitude: Double = 0.0
    private var originAddress: String = ""
    private var optimizationType: String = "NEAREST"
    private var returnToOrigin: Boolean = false
    private var singleSelectionMode: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivitySelectDestinationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, 0, insets.right, insets.bottom)
            windowInsets
        }

        singleSelectionMode = intent.getBooleanExtra(
            EXTRA_PICK_SINGLE_DESTINATION,
            false
        )

        // Recuperar los datos de la primera pantalla
        // solamente cuando se está creando una ruta nueva.
        if (!singleSelectionMode && !receiveRouteData()) {
            finish()
            return
        }

        configureToolbar()
        configureRepositories()
        configureRecyclerView()
        observeDestinations()
        configureButtons()
    }

    private fun receiveRouteData(): Boolean {

        routeName = intent.getStringExtra(
            NewRouteActivity.EXTRA_ROUTE_NAME
        ) ?: ""

        originAddress = intent.getStringExtra(
            NewRouteActivity.EXTRA_ORIGIN_ADDRESS
        ) ?: ""

        originLatitude = intent.getDoubleExtra(
            NewRouteActivity.EXTRA_ORIGIN_LATITUDE,
            Double.NaN
        )

        originLongitude = intent.getDoubleExtra(
            NewRouteActivity.EXTRA_ORIGIN_LONGITUDE,
            Double.NaN
        )

        optimizationType = intent.getStringExtra(
            NewRouteActivity.EXTRA_OPTIMIZATION_TYPE
        ) ?: "NEAREST"

        returnToOrigin = intent.getBooleanExtra(
            NewRouteActivity.EXTRA_RETURN_TO_ORIGIN,
            false
        )

        if (routeName.isBlank() ||
            originAddress.isBlank() ||
            !originLatitude.isFinite() ||
            !originLongitude.isFinite()
        ) {
            // Se mantiene Toast porque la actividad se cierra de inmediato.
            Toast.makeText(
                this,
                getString(R.string.error_missing_route_data),
                Toast.LENGTH_LONG
            ).show()

            return false
        }

        return true
    }


    private fun configureToolbar() {

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        // Inflar el menú de búsqueda.
        binding.toolbar.inflateMenu(R.menu.menu_select_destinations)

        // Obtener el elemento de búsqueda.
        val searchItem = binding.toolbar.menu.findItem(
            R.id.action_search_destinations
        )

        val searchView = searchItem.actionView as SearchView

        // Configurar el texto de ayuda.
        searchView.queryHint = getString(R.string.search_destinations_hint)

        // Escuchar los cambios en el texto de búsqueda.
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {

            override fun onQueryTextSubmit(query: String?): Boolean {
                return false
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                adapter.filterDestinations(newText.orEmpty())
                return true
            }
        })

        // Restaurar todos los destinos al cerrar la búsqueda.
        searchItem.setOnActionExpandListener(
            object : android.view.MenuItem.OnActionExpandListener {

                override fun onMenuItemActionExpand(item: android.view.MenuItem): Boolean {
                    return true
                }

                override fun onMenuItemActionCollapse(item: android.view.MenuItem): Boolean {
                    adapter.filterDestinations("")
                    return true
                }
            }
        )
    }

    private fun configureRepositories() {

        val database = RouteDatabase.getDatabase(applicationContext)

        repository = DestinationRepository(
            database.destinationDao()
        )

        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database
        )
    }

    private fun configureRecyclerView() {

        adapter = RouteDestinationAdapter(
            onSelectionChanged = { selectedDestinations ->

                // Modo de selección individual: devolver el destino elegido.
                if (singleSelectionMode) {

                    selectedDestinations.lastOrNull()?.let { destination ->

                        val resultIntent = Intent().apply {
                            putExtra(
                                EXTRA_SELECTED_DESTINATION_ID,
                                destination.id
                            )
                        }

                        setResult(RESULT_OK, resultIntent)
                        finish()
                    }

                } else {
                    // Modo normal: selección múltiple para crear una ruta.
                    val selectedIds = selectedDestinations.map {
                        it.id
                    }.toSet()

                    saveSelectedDestinations(selectedIds)
                    renderDestinationCount(count = selectedDestinations.size)
                }
            },
            singleSelectionMode = singleSelectionMode
        )
        binding.rvRouteDestinations.layoutManager =
            LinearLayoutManager(this)

        binding.rvRouteDestinations.adapter = adapter
    }

    private fun renderDestinationCount(count: Int, errorMessage: String? = null) {
        if (errorMessage != null) {
            binding.cardDestinationCount.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.md_theme_error)
            )
            binding.tvDestinationCount.apply {
                text = errorMessage
                setTextColor(
                    ContextCompat.getColor(
                        this@SelectDestinationsActivity,
                        R.color.md_theme_onError
                    )
                )
                setTypeface(null, Typeface.NORMAL)
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_error_24,
                    0,0,0
                )
                TextViewCompat.setCompoundDrawableTintList(
                    this,
                    ContextCompat.getColorStateList(
                        this@SelectDestinationsActivity,
                        R.color.md_theme_onError
                    )
                )
            }
        } else {
            binding.cardDestinationCount.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.rp_icon_background)
            )
            binding.tvDestinationCount.apply {
                text = resources.getQuantityString(
                    R.plurals.text_selected_destinations_plural,
                    count,
                    count
                )
                setTextColor(
                    ContextCompat.getColor(
                        this@SelectDestinationsActivity,
                        R.color.rp_text_primary
                    )
                )
                setTypeface(null, Typeface.BOLD)
                setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
                TextViewCompat.setCompoundDrawableTintList(this, null)
            }
        }
    }

    private fun observeDestinations() {

        lifecycleScope.launch {

            repository.getAllDestinations().collectLatest { destinations ->

                adapter.updateDestinations(destinations)

                if (!singleSelectionMode) {
                    val savedSelection = getSelectedDestinations()
                    adapter.restoreSelection(savedSelection)
                }

                if (destinations.isEmpty()) {

                    binding.tvNoDestinations.visibility = View.VISIBLE
                    binding.rvRouteDestinations.visibility = View.GONE

                } else {

                    binding.tvNoDestinations.visibility = View.GONE
                    binding.rvRouteDestinations.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun configureButtons() {

        if (singleSelectionMode) {
            binding.toolbar.title = getString(R.string.title_select_single_address)
            binding.fabCalculateRoute.visibility = View.GONE
            binding.btnAddDestination.visibility = View.VISIBLE
        } else {
            binding.fabCalculateRoute.setOnClickListener {
                calculateRoute()
            }
        }

        binding.btnAddDestination.setOnClickListener {

            val intent = Intent(
                this,
                DestinationsActivity::class.java
            ).apply {
                putExtra(
                    DestinationsActivity.EXTRA_RETURN_AFTER_ADD,
                    true
                )
            }

            addDestinationLauncher.launch(intent)
        }
    }

    private fun saveSelectedDestinations(ids: Set<Int>) {

        preferences.edit {
            putStringSet(
                "selected_destination_ids",
                ids.map { it.toString() }.toSet()
            )
        }
    }

    private fun getSelectedDestinations(): Set<Int> {

        return preferences.getStringSet(
            "selected_destination_ids",
            emptySet()
        )?.mapNotNull {
            it.toIntOrNull()
        }?.toSet() ?: emptySet()
    }

    private fun calculateRoute() {

        val selectedIds = getSelectedDestinations()

        if (selectedIds.size < 2) {
            renderDestinationCount(
                count = selectedIds.size,
                errorMessage = getString(R.string.error_text_min_two_destinations)
            )
            return
        }

        // La optimización global todavía no está implementada.
        if (optimizationType == "GLOBAL") {
            showMessageSnackbar(
                message = getString(R.string.warning_global_optimization_unavailable),
                backgroundColorRes = R.color.rp_warning,
                textColorRes = R.color.md_theme_onError,
                iconRes = R.drawable.ic_error_24
            )
            return
        }

        lifecycleScope.launch {

            binding.fabCalculateRoute.isEnabled = false

            try {

                // Recuperar las direcciones seleccionadas.
                val allDestinations =
                    repository.getAllDestinations().first()

                val selectedDestinations =
                    allDestinations.filter {
                        selectedIds.contains(it.id)
                    }

                if (selectedDestinations.isEmpty()) {
                    showMessageSnackbar(
                        message = getString(R.string.error_selected_destinations_not_found),
                        backgroundColorRes = R.color.md_theme_error,
                        textColorRes = R.color.md_theme_onError,
                        iconRes = R.drawable.ic_error_24
                    )
                    return@launch
                }

                // Comprobar que todas las direcciones tienen coordenadas.
                val missingCoordinates =
                    selectedDestinations.any {
                        it.latitude == null || it.longitude == null
                    }

                if (missingCoordinates) {
                    showMessageSnackbar(
                        message = getString(R.string.warning_destinations_missing_coordinates),
                        backgroundColorRes = R.color.rp_warning,
                        textColorRes = R.color.md_theme_onError,
                        iconRes = R.drawable.ic_error_24
                    )
                    return@launch
                }

                // Calcular el orden de visita.
                val optimizedRoute =
                    RouteOptimizer.optimizeNearestNeighbor(
                        originLatitude,
                        originLongitude,
                        selectedDestinations
                    )

                if (optimizedRoute.size != selectedDestinations.size) {
                    showMessageSnackbar(
                        message = getString(R.string.error_sorting_destinations),
                        backgroundColorRes = R.color.md_theme_error,
                        textColorRes = R.color.md_theme_onError,
                        iconRes = R.drawable.ic_error_24
                    )
                    return@launch
                }

                // Crear la ruta.
                val route = RouteEntity(
                    name = routeName,
                    originAddress = originAddress,
                    originLatitude = originLatitude,
                    originLongitude = originLongitude,
                    optimizationType = "NEAREST",
                    returnToOrigin = returnToOrigin
                )

                // Crear las paradas según el orden optimizado.
                val stops = optimizedRoute.mapIndexed { index, destination ->

                    RouteStopEntity(
                        routeId = 0,
                        destinationId = destination.id,
                        addressSnapshot = destination.address,
                        nameSnapshot = destination.name,
                        latitude = destination.latitude!!,
                        longitude = destination.longitude!!,
                        stopOrder = index + 1
                    )
                }

                // Guardar la ruta y sus paradas.
                val routeId = routeRepository.createRouteWithStops(
                    route = route,
                    stops = stops
                )

                // Se mantiene Toast breve porque se abre RouteResultActivity y se cierra esta pantalla.
                Toast.makeText(
                    this@SelectDestinationsActivity,
                    getString(R.string.toast_route_saved),
                    Toast.LENGTH_SHORT
                ).show()

                // Abrir los resultados.
                val resultIntent = Intent(
                    this@SelectDestinationsActivity,
                    RouteResultActivity::class.java
                )

                resultIntent.putExtra(
                    RouteResultActivity.EXTRA_DESTINATION_IDS,
                    optimizedRoute.map { it.id }.toIntArray()
                )

                resultIntent.putExtra(
                    RouteResultActivity.EXTRA_ROUTE_ID,
                    routeId.toInt()
                )

                startActivity(resultIntent)
                finish()

            } catch (e: Exception) {
                showMessageSnackbar(
                    message = getString(
                        R.string.error_calculating_route,
                        e.localizedMessage ?: ""
                    ),
                    backgroundColorRes = R.color.md_theme_error,
                    textColorRes = R.color.md_theme_onError,
                    iconRes = R.drawable.ic_error_24,
                    actionLabel = getString(R.string.fab_calculate_route),
                    onActionClick = { calculateRoute() }
                )
            } finally {
                binding.fabCalculateRoute.isEnabled = true
            }
        }
    }

    private fun showMessageSnackbar(
        message: String,
        @ColorRes backgroundColorRes: Int,
        @ColorRes textColorRes: Int = R.color.md_theme_onError,
        @DrawableRes iconRes: Int? = null,
        actionLabel: String? = null,
        onActionClick: (() -> Unit)? = null
    ) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
        val context = snackbar.context
        val textColor = ContextCompat.getColor(context, textColorRes)

        snackbar.setBackgroundTint(ContextCompat.getColor(context, backgroundColorRes))
        snackbar.setTextColor(textColor)

        val textView = snackbar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        textView.maxLines = 3

        if (iconRes != null) {
            val parent = textView.parent as? ViewGroup
            if (parent != null) {
                val iconView = ImageView(context).apply {
                    setImageResource(iconRes)
                    val sizePx = (24 * resources.displayMetrics.density).toInt()
                    val marginEndPx = (8 * resources.displayMetrics.density).toInt()

                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                        marginEnd = marginEndPx
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    imageTintList = ColorStateList.valueOf(textColor)
                }

                val textIndex = parent.indexOfChild(textView)
                if (textIndex >= 0) {
                    parent.addView(iconView, textIndex)
                } else {
                    parent.addView(iconView, 0)
                }
            }
        }

        if (actionLabel != null && onActionClick != null) {
            snackbar.setAction(actionLabel) { onActionClick() }
            snackbar.setActionTextColor(textColor)
        }

        snackbar.show()
    }

    private val addDestinationLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK) {

                val destinationId = result.data?.getIntExtra(
                    DestinationsActivity.EXTRA_CREATED_DESTINATION_ID,
                    -1
                ) ?: -1

                if (destinationId != -1) {

                    if (singleSelectionMode) {

                        val resultIntent = Intent().apply {
                            putExtra(
                                EXTRA_SELECTED_DESTINATION_ID,
                                destinationId
                            )
                        }

                        setResult(RESULT_OK, resultIntent)
                        finish()

                    } else {

                        val selectedIds = getSelectedDestinations().toMutableSet()
                        selectedIds.add(destinationId)

                        saveSelectedDestinations(selectedIds)

                        lifecycleScope.launch {
                            val destinations = repository
                                .getAllDestinations()
                                .first()

                            adapter.updateDestinations(destinations)
                            adapter.restoreSelection(selectedIds)
                        }
                    }
                }
            }
        }
}