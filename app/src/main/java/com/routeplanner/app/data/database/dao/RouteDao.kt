package com.routeplanner.app.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.routeplanner.app.data.database.entity.RouteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {

    // Crear una ruta
    @Insert
    suspend fun insert(route: RouteEntity): Long

    // Modificar una ruta
    @Update
    suspend fun update(route: RouteEntity)

    // Eliminar una ruta
    @Delete
    suspend fun delete(route: RouteEntity)

    // Obtener todas las rutas
    @Query("SELECT * FROM routes ORDER BY createdAt DESC")
    fun getAll(): Flow<List<RouteEntity>>

    // Obtener una ruta por su identificador
    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun getById(id: Int): RouteEntity?

    // Obtener la ruta activa o pausada
    @Query("""
        SELECT * FROM routes
        WHERE status IN ('ACTIVE', 'PAUSED')
        LIMIT 1
    """)
    suspend fun getCurrentRoute(): RouteEntity?

    // Obtener rutas finalizadas
    @Query("""
        SELECT * FROM routes
        WHERE status = 'FINISHED'
        ORDER BY updatedAt DESC
    """)
    fun getFinishedRoutes(): Flow<List<RouteEntity>>

    // Cambiar el estado de una ruta
    @Query("""
        UPDATE routes
        SET status = :newStatus,
            updatedAt = :updatedAt,
            completedAt = :completedAt
        WHERE id = :routeId""")
    suspend fun updateStatus(
        routeId: Int,
        newStatus: String,
        updatedAt: Long = System.currentTimeMillis(),
        completedAt: Long? = null
    )

    // Comprobar si existe una ruta activa o pausada
    @Query("""
        SELECT COUNT(*) FROM routes
        WHERE status IN ('ACTIVE', 'PAUSED')
    """)
    suspend fun countCurrentRoutes(): Int

    @Query("""
    SELECT * FROM routes
    WHERE status IN ('ACTIVE', 'PAUSED')
    ORDER BY updatedAt DESC
""")
    fun getCurrentRoutes(): Flow<List<RouteEntity>>

    @Query("""
    UPDATE routes
    SET status = 'PAUSED', updatedAt = :updatedAt
    WHERE status = 'ACTIVE'
""")
    suspend fun pauseAllActiveRoutes(
        updatedAt: Long = System.currentTimeMillis()
    )
}