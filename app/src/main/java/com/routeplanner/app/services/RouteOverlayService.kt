package com.routeplanner.app.services

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.routeplanner.app.R
import com.routeplanner.app.data.database.RouteDatabase
import com.routeplanner.app.repository.RouteStopRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.core.net.toUri
import com.routeplanner.app.activities.RouteResultActivity
import com.routeplanner.app.repository.RouteRepository

class RouteOverlayService : Service()
{
    companion object
    {
        private const val CHANNEL_ID = "route_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val OVERLAY_MARGIN_DP = 16
    }

    private lateinit var windowManager: WindowManager
    private lateinit var routeRepository: RouteRepository
    private lateinit var routeStopRepository: RouteStopRepository
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var currentRouteId: Int = -1
    private var currentStopId: Int = -1
    private var isReturnToOrigin: Boolean = false
    private var currentLatitude: Double = 0.0
    private var currentLongitude: Double = 0.0
    private var initialWindowX = 0
    private var initialWindowY = 0
    private var overlayMarginPx = 0
    private val skippedStopIds = mutableSetOf<Int>()
    private val overlayHandler = Handler(Looper.getMainLooper())
    private val collapseOverlayRunnable = Runnable {
        setOverlayCollapsed(true)
    }
    private val serviceScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main
    )

    override fun onCreate()
    {
        super.onCreate()
        createNotificationChannel()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val database = RouteDatabase.getDatabase(applicationContext)

        routeStopRepository = RouteStopRepository(
            database.routeStopDao()
        )

        routeRepository = RouteRepository(
            routeDao = database.routeDao(),
            routeStopDao = database.routeStopDao(),
            database = database
        )
    }

    override fun onDestroy() {
        overlayHandler.removeCallbacks(collapseOverlayRunnable)
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        val notification = createNotification()

        currentRouteId = intent?.getIntExtra("route_id", -1) ?: -1
        currentStopId = intent?.getIntExtra("stop_id", -1) ?: -1
        isReturnToOrigin =
            intent?.getBooleanExtra("is_return_to_origin", false) ?: false

        startForeground(NOTIFICATION_ID, notification)
        startOverlay()

        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        removeOverlay()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    @SuppressLint("InflateParams")
    private fun showOverlay() {
        if (overlayView != null) return

        val themedContext = ContextThemeWrapper(this, R.style.Theme_RoutePlanner)
        val inflatedView = LayoutInflater.from(themedContext)
            .inflate(R.layout.view_route_overlay, null)

        overlayMarginPx = (OVERLAY_MARGIN_DP * resources.displayMetrics.density).toInt()

        val params = WindowManager.LayoutParams(
            getExpandedOverlayWidthPx(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = overlayMarginPx
            y = 120
        }

        overlayView = inflatedView
        overlayParams = params

        windowManager.addView(inflatedView, params)

        val draggableView = inflatedView as DraggableOverlayLayout

        draggableView.onDragStart = {
            initialWindowX = params.x
            initialWindowY = params.y
        }

        draggableView.onDrag = { deltaX, deltaY ->
            val metrics = resources.displayMetrics
            val isCollapsed = inflatedView.findViewById<View>(R.id.overlayExpandedContent)?.visibility == View.GONE

            if (isCollapsed) {
                params.x = (initialWindowX - deltaX.toInt()).coerceIn(
                    0,
                    (metrics.widthPixels - draggableView.width).coerceAtLeast(0)
                )
            } else {
                params.x = overlayMarginPx
            }

            params.y = (initialWindowY + deltaY.toInt()).coerceIn(
                0,
                (metrics.heightPixels - draggableView.height).coerceAtLeast(0)
            )

            windowManager.updateViewLayout(draggableView, params)
        }

        inflatedView.findViewById<View>(R.id.btnOverlaySkip)?.setOnClickListener {
            skipCurrentStop()
        }
        inflatedView.findViewById<View>(R.id.btnOverlaySkip
        )?.visibility = if (isReturnToOrigin) View.GONE else View.VISIBLE

        inflatedView.findViewById<View>(R.id.btnOverlayArrived
        )?.visibility = if (isReturnToOrigin) View.GONE else View.VISIBLE

        inflatedView.findViewById<View>(R.id.btnOverlayNavigate
        )?.visibility = View.VISIBLE



        inflatedView.findViewById<View>(R.id.btnOverlayArrived)?.setOnClickListener {
            completeCurrentStop()
        }

        inflatedView.findViewById<View>(R.id.btnOverlayNavigate)?.setOnClickListener {

            // Cancelar el temporizador automático anterior
            overlayHandler.removeCallbacks(collapseOverlayRunnable)

            // Esperar 1 segundo antes de contraer la tarjeta
            overlayHandler.postDelayed({
                setOverlayCollapsed(true)
            }, 1500)

            // Abrir la aplicación de navegación
            navigateToCurrentStop()
        }

        inflatedView.findViewById<View>(R.id.overlayCollapsedContainer)?.setOnClickListener {
            setOverlayCollapsed(false)
        }

        inflatedView.findViewById<View>(R.id.ivOverlayCollapse)?.setOnClickListener {
            setOverlayCollapsed(true)
        }

        inflatedView.findViewById<View>(R.id.btnOverlayReturnApp)?.setOnClickListener {

                val returnIntent = Intent(
                    this,
                    RouteResultActivity::class.java
                ).apply {
                    putExtra(
                        RouteResultActivity.EXTRA_ROUTE_ID,
                        currentRouteId
                    )

                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                }

                startActivity(returnIntent)
                stopSelf()
            }

        setOverlayCollapsed(false)

        overlayHandler.removeCallbacks(collapseOverlayRunnable)
        overlayHandler.postDelayed(collapseOverlayRunnable, 3000)
    }

    private fun setOverlayCollapsed(collapsed: Boolean) {
        val view = overlayView ?: return
        val params = overlayParams ?: return

        val expandedContent = view.findViewById<View>(R.id.overlayExpandedContent) ?: return
        val collapsedButton = view.findViewById<View>(R.id.overlayCollapsedContainer) ?: return

        if (collapsed) {
            expandedContent.visibility = View.GONE
            collapsedButton.visibility = View.VISIBLE

            val sizePx = (48 * resources.displayMetrics.density).toInt()
            params.width = sizePx
            params.height = sizePx
            params.gravity = Gravity.TOP or Gravity.END
            params.x = overlayMarginPx
        } else {
            expandedContent.visibility = View.VISIBLE
            collapsedButton.visibility = View.GONE

            params.width = getExpandedOverlayWidthPx()
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.START
            params.x = overlayMarginPx
        }

        if (view.isAttachedToWindow) {
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun navigateToCurrentStop() {

        if (currentStopId == -1 && !isReturnToOrigin) return

        val navigationApp = getSharedPreferences(
            "route_preferences",
            MODE_PRIVATE
        ).getString("navigation_app", "google_maps")

        val navigationIntent = when (navigationApp) {

            "waze" -> {
                Intent(
                    Intent.ACTION_VIEW,
                    "waze://?ll=$currentLatitude,$currentLongitude&navigate=yes".toUri()
                ).apply {
                    setPackage("com.waze")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

            else -> {
                Intent(
                    Intent.ACTION_VIEW,
                    "google.navigation:q=$currentLatitude,$currentLongitude".toUri()
                ).apply {
                    setPackage("com.google.android.apps.maps")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        try {
            startActivity(navigationIntent)
        } catch (e: Exception) {
            Toast.makeText(this,
                "Error al iniciar navegación:\n$e",
                Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel()
    {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Panel de navegación",
            NotificationManager.IMPORTANCE_LOW)

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification
    {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Route Planner")
            .setContentText("Panel de navegación activo")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder?
    {
        return null
    }

    private fun hasOverlayPermission(): Boolean
    {
        return android.provider.Settings.canDrawOverlays(this)
    }

    private fun startOverlay() {

        if (!hasOverlayPermission()) {
            stopSelf()
            return
        }

        if (!isReturnToOrigin && currentStopId == -1) {
            stopSelf()
            return
        }

        serviceScope.launch {
            try {

                if (isReturnToOrigin) {

                    val route = routeRepository.getRouteById(currentRouteId)

                    if (route == null) {
                        stopSelf()
                        return@launch
                    }

                    currentLatitude = route.originLatitude
                    currentLongitude = route.originLongitude

                    showOverlay()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopNumber
                    )?.text = "R"

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopBadge
                    )?.text = "R"

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayName
                    )?.text = getString(R.string.title_starting_point)

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayAddress
                    )?.text = route.originAddress

                } else {

                    val stop = routeStopRepository.getStop(currentStopId)

                    if (stop == null) {
                        stopSelf()
                        return@launch
                    }

                    currentLatitude = stop.latitude
                    currentLongitude = stop.longitude

                    showOverlay()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopNumber
                    )?.text = stop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopBadge
                    )?.text = stop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayName
                    )?.text = stop.nameSnapshot
                        ?.takeIf { it.isNotBlank() }
                        ?: getString(R.string.text_no_name_assigned)

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayAddress
                    )?.text = stop.addressSnapshot
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@RouteOverlayService,
                    "Error al cargar los datos: $e",
                    Toast.LENGTH_SHORT
                ).show()

                stopSelf()
            }
        }
    }

    private fun removeOverlay() {
        overlayView?.let { view ->
            if (view.isAttachedToWindow) {
                windowManager.removeView(view)
            }
        }
        overlayView = null
        overlayParams = null
        overlayMarginPx = 0
    }

    private fun completeCurrentStop() {

        if (currentStopId == -1 || currentRouteId == -1) return

        serviceScope.launch {
            try {
                // Completar la parada actual
                routeStopRepository.completeStop(currentStopId)

                // Obtener las paradas pendientes en orden
                val pendingStops = routeStopRepository
                    .getPendingStops(currentRouteId)
                    .first()

                // Seleccionar la siguiente parada
                val nextStop = pendingStops.firstOrNull { it.id !in skippedStopIds }

                if (nextStop != null) {

                    currentStopId = nextStop.id
                    currentLatitude = nextStop.latitude
                    currentLongitude = nextStop.longitude

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopNumber)?.text =
                        nextStop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopBadge)?.text =
                        nextStop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayName
                    )?.apply {
                        text = nextStop.nameSnapshot
                            ?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.text_no_name_assigned)
                    }

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayAddress
                    )?.text = nextStop.addressSnapshot

                } else {

                    currentStopId = -1

                    val route = routeRepository.getRouteById(currentRouteId)

                    if (route?.returnToOrigin == true &&
                        !route.returnToOriginCompleted
                    ) {

                        // Todavía falta regresar al punto de partida.
                        isReturnToOrigin = true

                        currentLatitude = route.originLatitude
                        currentLongitude = route.originLongitude

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayStopNumber
                        )?.text = "R"

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayStopBadge
                        )?.text = "R"

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayName
                        )?.text = getString(R.string.title_starting_point)

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayAddress
                        )?.text = route.originAddress

                        overlayView?.findViewById<View>(
                            R.id.btnOverlaySkip
                        )?.visibility = View.GONE

                        overlayView?.findViewById<View>(
                            R.id.btnOverlayArrived
                        )?.visibility = View.GONE

                        overlayView?.findViewById<View>(
                            R.id.btnOverlayNavigate
                        )?.visibility = View.VISIBLE

                    } else {

                        // La ruta está completamente finalizada.
                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayStopNumber
                        )?.text = "✓"

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayStopBadge
                        )?.text = "✓"

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayName
                        )?.text = getString(R.string.text_route_completed)

                        overlayView?.findViewById<TextView>(
                            R.id.tvOverlayAddress
                        )?.text = getString(R.string.text_no_more_stops_pending)

                        overlayView?.findViewById<View>(
                            R.id.layoutOverlayActions
                        )?.visibility = View.GONE
                    }
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this as Context?,
                    "Error al completar la parada:\n$e",
                    Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun skipCurrentStop() {

        if (currentStopId == -1 || currentRouteId == -1) return

        // Recordar la parada saltada sin modificar Room
        skippedStopIds.add(currentStopId)

        serviceScope.launch {
            try {
                val pendingStops = routeStopRepository
                    .getPendingStops(currentRouteId)
                    .first()

                val nextStop = pendingStops.firstOrNull {
                    it.id !in skippedStopIds
                }

                if (nextStop != null) {

                    currentStopId = nextStop.id
                    currentLatitude = nextStop.latitude
                    currentLongitude = nextStop.longitude

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopNumber
                    )?.text = nextStop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayStopBadge
                    )?.text = nextStop.stopOrder.toString()

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayName
                    )?.apply {
                        text = nextStop.nameSnapshot
                            ?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.text_no_name_assigned)
                    }

                    overlayView?.findViewById<TextView>(
                        R.id.tvOverlayAddress
                    )?.text = nextStop.addressSnapshot

                } else {

                    currentStopId = -1

                    overlayView?.findViewById<TextView>(R.id.tvOverlayStopNumber
                    )?.text = "—"

                    overlayView?.findViewById<TextView>(R.id.tvOverlayStopBadge
                    )?.text = "—"

                    overlayView?.findViewById<TextView>(R.id.tvOverlayName
                    )?.text = getString(R.string.text_no_more_stops)

                    overlayView?.findViewById<TextView>(R.id.tvOverlayAddress
                    )?.apply {
                        text = getString(R.string.text_return_previous_stops_from_app)
                        maxLines = 2
                        ellipsize = null
                    }

                    overlayView?.findViewById<View>(R.id.layoutOverlayActions
                    )?.visibility = View.GONE

                }

            } catch (e: Exception) {
                Toast.makeText(
                    this as Context?,
                    "Error al saltar la parada:\n$e",
                    Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun getExpandedOverlayWidthPx(): Int {
        val metrics = resources.displayMetrics
        val marginPx = (OVERLAY_MARGIN_DP * metrics.density).toInt()
        return (metrics.widthPixels - marginPx * 2).coerceAtLeast(0)
    }
    
}