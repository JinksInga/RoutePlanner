package com.routeplanner.app.repository

import androidx.room.withTransaction
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.data.database.dao.RouteDao
import com.routeplanner.app.data.database.dao.RouteStopDao
import com.routeplanner.app.data.database.entity.RouteEntity
import com.routeplanner.app.data.database.entity.RouteStopEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class RouteRepository(
    private val routeDao: RouteDao,
    private val routeStopDao: RouteStopDao,
    private val database: RouteDatabase
) {

    // Guardar una nueva ruta
    suspend fun insert(route: RouteEntity): Long {
        return database.withTransaction {
            routeDao.insert(route)
        }
    }

    // Modificar una ruta
    suspend fun update(route: RouteEntity) {
        routeDao.update(route)
    }

    // Eliminar una ruta
    suspend fun delete(route: RouteEntity) {
        routeDao.delete(route)
    }

    // Obtener una ruta concreta
    suspend fun getRouteById(routeId: Int): RouteEntity? {
        return routeDao.getById(routeId)
    }

    // Obtener todas las rutas activas o pausadas
    fun getCurrentRoutes(): Flow<List<RouteEntity>> {
        return routeDao.getCurrentRoutes()
    }

    // Obtener el historial de rutas finalizadas
    fun getFinishedRoutes(): Flow<List<RouteEntity>> {
        return routeDao.getFinishedRoutes()
    }

    // Pausar una ruta
    suspend fun pauseRoute(routeId: Int) {
        routeDao.updateStatus(
            routeId = routeId,
            newStatus = "PAUSED"
        )
    }

    // Reanudar una ruta
    suspend fun resumeRoute(routeId: Int) {
        database.withTransaction {
            routeDao.pauseAllActiveRoutes()
            routeDao.updateStatus(routeId, "ACTIVE")
        }
    }

    // Finalizar una ruta
    suspend fun finishRoute(routeId: Int) {
        val finishedAt = System.currentTimeMillis()

        routeDao.updateStatus(
            routeId = routeId,
            newStatus = "FINISHED",
            updatedAt = finishedAt,
            completedAt = finishedAt
        )
    }

    suspend fun createRouteWithStops(
        route: RouteEntity,
        stops: List<RouteStopEntity>
    ): Long {
        return database.withTransaction {

            routeDao.pauseAllActiveRoutes()

            val routeId = routeDao.insert(route)
            val routeStops = stops.map { stop ->
                stop.copy(
                    id = 0,
                    routeId = routeId.toInt()
                )
            }
            routeStopDao.insertAll(routeStops)
            routeId
        }
    }

    suspend fun createReusedRoute(
        sourceRouteId: Int,
        newRouteName: String,
        originAddress: String,
        originLatitude: Double,
        originLongitude: Double,
        editedStops: List<RouteStopEntity>
    ): Long? {

        return database.withTransaction {

            // Recuperar la ruta original
            val originalRoute = routeDao.getById(sourceRouteId)
                ?: return@withTransaction null

            // Solo permitir reutilizar rutas finalizadas
            if (originalRoute.status != "FINISHED") {
                return@withTransaction null
            }

            val currentTime = System.currentTimeMillis()

            // Preparar la nueva ruta
            val newRoute = originalRoute.copy(
                id = 0,
                name = newRouteName,
                originAddress = originAddress,
                originLatitude = originLatitude,
                originLongitude = originLongitude,
                status = "ACTIVE",
                returnToOriginCompleted = false,
                createdAt = currentTime,
                updatedAt = currentTime,
                completedAt = null
            )

            // Pausar cualquier otra ruta activa
            routeDao.pauseAllActiveRoutes()

            // Insertar la nueva ruta
            val newRouteId = routeDao.insert(newRoute).toInt()

            // Preparar las paradas para la nueva ruta
            val newStops = editedStops.mapIndexed { index, stop ->
                stop.copy(
                    id = 0,
                    routeId = newRouteId,
                    stopOrder = index + 1,
                    isCompleted = false,
                    completedAt = null
                )
            }

            // Insertar todas las paradas
            routeStopDao.insertAll(newStops)

            newRouteId.toLong()
        }
    }

    // Obtener todas las paradas de una ruta
    suspend fun getStopsForRoute(routeId: Int): List<RouteStopEntity> {
        return routeStopDao.getStopsByRoute(routeId).first()
    }

}