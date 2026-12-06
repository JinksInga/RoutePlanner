package com.routeplanner.app.adapters

import android.os.Build
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.RouteEntity

data class RouteSelectionItem(
    val route: RouteEntity,
    val totalStops: Int,
    val completedStops: Int
)

class SelectRouteAdapter(
    private val onSelectRoute: (RouteEntity) -> Unit,
    private val onEditRoute: (RouteEntity) -> Unit,
    private val onDeleteRoute: (RouteEntity) -> Unit
) : ListAdapter<RouteSelectionItem, SelectRouteAdapter.RouteViewHolder>(RouteSelectionDiffCallback()) {

    class RouteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvRouteName: TextView = itemView.findViewById(R.id.tvRouteName)
        val tvRouteStatus: TextView = itemView.findViewById(R.id.tvRouteStatus)
        val tvRouteProgress: TextView = itemView.findViewById(R.id.tvRouteProgress)
        val tvRouteAction: TextView = itemView.findViewById(R.id.tvRouteAction)
        val btnMoreOptions: ImageButton = itemView.findViewById(R.id.btnMoreOptions)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RouteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_select_route, parent, false)
        return RouteViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: RouteViewHolder,
        position: Int
    ) {
        val item = getItem(position)
        val route = item.route
        val context = holder.itemView.context

        holder.tvRouteName.text = route.name

        holder.tvRouteStatus.text = if (route.status == "ACTIVE") {
            context.getString(R.string.text_route_status_active)
        } else {
            context.getString(R.string.text_route_status_paused)
        }

        holder.tvRouteProgress.text = context.getString(
            R.string.text_route_progress_format,
            item.completedStops,
            item.totalStops
        )

        holder.tvRouteAction.text = if (route.status == "ACTIVE") {
            context.getString(R.string.text_open_route)
        } else {
            context.getString(R.string.text_resume_route)
        }

        holder.itemView.setOnClickListener {
            onSelectRoute(route)
        }

        holder.btnMoreOptions.setOnClickListener { anchor ->
            val popup = PopupMenu(anchor.context, anchor)
            popup.menuInflater.inflate(R.menu.menu_route_options, popup.menu)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                popup.setForceShowIcon(true)
            }

            popup.menu.findItem(R.id.action_delete_route)?.let { deleteItem ->
                val redColor = ContextCompat.getColor(anchor.context, R.color.rp_error)
                val coloredTitle = SpannableString(deleteItem.title).apply {
                    setSpan(
                        ForegroundColorSpan(redColor),
                        0,
                        length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                deleteItem.title = coloredTitle

                deleteItem.icon?.mutate()?.let { icon ->
                    DrawableCompat.setTint(icon, redColor)
                    deleteItem.icon = icon
                }
            }

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_edit_route -> {
                        onEditRoute(route)
                        true
                    }
                    R.id.action_delete_route -> {
                        onDeleteRoute(route)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    class RouteSelectionDiffCallback : DiffUtil.ItemCallback<RouteSelectionItem>() {
        override fun areItemsTheSame(
            oldItem: RouteSelectionItem,
            newItem: RouteSelectionItem
        ): Boolean {
            return oldItem.route.id == newItem.route.id
        }

        override fun areContentsTheSame(
            oldItem: RouteSelectionItem,
            newItem: RouteSelectionItem
        ): Boolean {
            return oldItem == newItem
        }
    }
}