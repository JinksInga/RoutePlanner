package com.routeplanner.app.activities

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.routeplanner.app.adapters.HistoryRouteStopAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.databinding.ActivityHistoryRouteBinding
import com.routeplanner.app.repository.DestinationRepository
import com.routeplanner.app.repository.RouteRepository
import com.routeplanner.app.repository.RouteStopRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import com.google.android.material.appbar.AppBarLayout
import kotlinx.coroutines.CancellationException

class HistoryRouteActivity : AppCompatActivity()
{
    private lateinit var binding: ActivityHistoryRouteBinding
    private lateinit var routeRepository: RouteRepository
    private lateinit var routeStopRepository: RouteStopRepository
    private lateinit var adapter: HistoryRouteStopAdapter
    private lateinit var destinationRepository: DestinationRepository
    private var currentRouteName: String = ""
    private var isToolbarTitleShown: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?)
    {
        super.onCreate(savedInstanceState)

        binding = ActivityHistoryRouteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configureToolbar()
        configureRepositories()
        configureRecyclerView()
        loadRoute()
    }

    private fun configureToolbar()
    {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = ""

        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.appBarLayout.addOnOffsetChangedListener { appBarLayout, verticalOffset ->
            val totalScrollRange = appBarLayout.totalScrollRange
            if (totalScrollRange <= 0) return@addOnOffsetChangedListener

            val isCollapsed = kotlin.math.abs(verticalOffset) >= totalScrollRange

            if (isCollapsed && !isToolbarTitleShown)
            {
                isToolbarTitleShown = true
                supportActionBar?.title = currentRouteName
            }
            else if (!isCollapsed && isToolbarTitleShown)
            {
                isToolbarTitleShown = false
                supportActionBar?.title = ""
            }
        }
    }

    private fun configureRepositories()
    {
        val database = RouteDatabase.getDatabase(applicationContext)

        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database)

        routeStopRepository = RouteStopRepository(
            database.routeStopDao())

        destinationRepository = DestinationRepository(
            database.destinationDao())
    }

    private fun configureRecyclerView()
    {
        adapter = HistoryRouteStopAdapter()

        binding.rvHistoryRouteStops.layoutManager = LinearLayoutManager(this)

        binding.rvHistoryRouteStops.adapter = adapter
    }

    private fun loadRoute()
    {
        val routeId = intent.getIntExtra(
            RouteResultActivity.EXTRA_ROUTE_ID,
            -1)

        if (routeId == -1)
        {
            Toast.makeText(this,
                "No se ha encontrado la ruta",
                Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        lifecycleScope.launch {
            try
            {
                val route = routeRepository.getRouteById(routeId)

                if (route == null)
                {
                    Toast.makeText(
                        this@HistoryRouteActivity,
                        "No se ha encontrado la ruta",
                        Toast.LENGTH_SHORT).show()
                    finish()
                    return@launch
                }

                currentRouteName = route.name
                binding.tvHistoryRouteName.text = route.name
                binding.tvHistoryRouteOrigin.text = route.originAddress

                routeStopRepository.getStopsByRoute(routeId)
                    .collectLatest { stops ->

                        val stopsWithNames = stops.map { stop ->

                            if (stop.nameSnapshot.isNullOrBlank() &&
                                stop.destinationId != null)
                            {
                                val destination =
                                    destinationRepository.getDestination(stop.destinationId)

                                if (!destination?.name.isNullOrBlank())
                                {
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

                        adapter.updateStops(stopsWithNames)

                        binding.rvHistoryRouteStops.post { updateAppBarScrollBehavior() }
                    }
            }
            catch (e: CancellationException)
            {
                throw e
            }
            catch (e: Exception)
            {
                Toast.makeText(
                    this@HistoryRouteActivity,
                    "Error al cargar el historial: ${e.message}",
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateAppBarScrollBehavior()
    {
        binding.rvHistoryRouteStops.post {

            val canScroll =
                binding.rvHistoryRouteStops.canScrollVertically(1) ||
                        binding.rvHistoryRouteStops.canScrollVertically(-1)

            val params = binding.collapsingToolbarLayout.layoutParams as
                    AppBarLayout.LayoutParams

            val flags =
                if (canScroll)
                {
                    AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
                            AppBarLayout.LayoutParams.SCROLL_FLAG_EXIT_UNTIL_COLLAPSED
                }
                else
                {
                    0
                }

            if (params.scrollFlags != flags)
            {
                params.scrollFlags = flags
                binding.collapsingToolbarLayout.layoutParams = params
            }

            if (!canScroll)
            {
                binding.appBarLayout.setExpanded(true, true)
            }
        }
    }

}