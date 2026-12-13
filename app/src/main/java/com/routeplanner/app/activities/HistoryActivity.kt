package com.routeplanner.app.activities

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.routeplanner.app.adapters.HistoryAdapter
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.entity.RouteEntity
import com.routeplanner.app.databinding.ActivityHistoryBinding
import com.routeplanner.app.repository.RouteRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class HistoryActivity : AppCompatActivity()
{
    private lateinit var binding: ActivityHistoryBinding
    private lateinit var adapter: HistoryAdapter
    private lateinit var routeRepository: RouteRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configureToolbar()
        configureRepository()
        configureRecyclerView()
        observeFinishedRoutes()
    }

    private fun configureToolbar() {
        setSupportActionBar(binding.toolbar)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun configureRepository() {
        val database = RouteDatabase.getDatabase(applicationContext)

        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database
        )
    }

    private fun configureRecyclerView()
    {
        adapter = HistoryAdapter(
            onViewRoute = { route ->
                val intent = Intent(this, HistoryRouteActivity::class.java)
                intent.putExtra(RouteResultActivity.EXTRA_ROUTE_ID, route.id)
                startActivity(intent)
            },
            onReuseRoute = { route ->
                reuseRoute(route)
            },
            onDeleteRoute = { route ->
                confirmDeleteHistoryRoute(route)
            }
        )

        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = adapter
    }

    private fun confirmDeleteHistoryRoute(route: RouteEntity) {

        AlertDialog.Builder(this)
            .setTitle("Eliminar ruta")
            .setMessage("¿Estás seguro de que quieres eliminar la ruta \"${route.name}\" del historial? Esta acción no se puede deshacer.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->

                lifecycleScope.launch {
                    try {
                        routeRepository.delete(route)

                        Toast.makeText(
                            this@HistoryActivity,
                            "Ruta eliminada correctamente",
                            Toast.LENGTH_SHORT
                        ).show()

                    } catch (_: Exception) {

                        Toast.makeText(
                            this@HistoryActivity,
                            "Error al eliminar la ruta",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .show()
    }

    private fun observeFinishedRoutes() {
        lifecycleScope.launch {
            routeRepository.getFinishedRoutes()
                .collectLatest { routes ->

                    adapter.submitList(routes)

                    val isEmpty = routes.isEmpty()

                    binding.tvEmptyHistory.visibility =
                        if (isEmpty) View.VISIBLE else View.GONE

                    binding.rvHistory.visibility =
                        if (isEmpty) View.GONE else View.VISIBLE
                }
        }
    }

    private fun reuseRoute(route: RouteEntity) {
        lifecycleScope.launch {
            try {
                val newRouteId = routeRepository.reuseFinishedRoute(route.id)

                if (newRouteId == null) {
                    Toast.makeText(
                        this@HistoryActivity,
                        "No se ha podido reutilizar la ruta",
                        Toast.LENGTH_LONG
                    ).show()

                    return@launch
                }

                Toast.makeText(
                    this@HistoryActivity,
                    "Ruta reutilizada correctamente",
                    Toast.LENGTH_SHORT
                ).show()

                val intent = Intent(
                    this@HistoryActivity,
                    EditRouteActivity::class.java
                ).apply {
                    putExtra(
                        RouteResultActivity.EXTRA_ROUTE_ID,
                        newRouteId.toInt()
                    )
                    putExtra("open_route_result_after_save", true)
                }

                startActivity(intent)

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    this@HistoryActivity,
                    "Error al reutilizar la ruta: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

}