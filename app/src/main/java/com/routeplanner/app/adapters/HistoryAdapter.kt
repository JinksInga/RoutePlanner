package com.routeplanner.app.adapters

import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.RouteEntity
import android.content.Context
import java.util.Date

class HistoryAdapter(
    private val onViewRoute: (RouteEntity) -> Unit,
    private val onReuseRoute: (RouteEntity) -> Unit,
    private val onDeleteRoute: (RouteEntity) -> Unit
) : ListAdapter<RouteEntity, HistoryAdapter.HistoryViewHolder>(RouteDiffCallback())
{
    class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
    {
        val tvRouteName: TextView =
            itemView.findViewById(R.id.tvHistoryRouteName)
        val tvDateTimeRouteCreation:
                TextView = itemView.findViewById(R.id.tvDateTimeRouteCreation)
        val tvDateTimeRouteCompletion:
                TextView = itemView.findViewById(R.id.tvDateTimeRouteCompletion)
        val btnReuseRoute:
                MaterialButton = itemView.findViewById(R.id.btnReuseRoute)
        val btnDeleteHistoryRoute:
                MaterialButton = itemView.findViewById(R.id.btnDeleteHistoryRoute)
    }

    override fun onCreateViewHolder(parent: ViewGroup,
                                    viewType: Int): HistoryViewHolder
    {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_route,
                parent,false)

        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder,
                                  position: Int)
    {
        val route = getItem(position)

        holder.tvRouteName.text = route.name

        val created = formatShortDateTime (
            holder.itemView.context,
            route.createdAt)

        holder.tvDateTimeRouteCreation.text =
            holder.itemView.context.getString(
            R.string.text_date_time_route_creation,
            created.date,
            created.time)

        if (route.completedAt != null)
        {
            val completed = formatShortDateTime (
                holder.itemView.context,
                route.completedAt)

            holder.tvDateTimeRouteCompletion.visibility = View.VISIBLE
            holder.tvDateTimeRouteCompletion.text =
                holder.itemView.context.getString(
                    R.string.text_date_time_route_completion,
                    completed.date,
                    completed.time)
        }
        else
        {
            holder.tvDateTimeRouteCompletion.visibility = View.GONE
        }

        holder.itemView.setOnClickListener { onViewRoute(route) }
        holder.btnReuseRoute.setOnClickListener { onReuseRoute(route) }
        holder.btnDeleteHistoryRoute.setOnClickListener { onDeleteRoute(route) }
    }

    class RouteDiffCallback : DiffUtil.ItemCallback<RouteEntity>()
    {
        override fun areItemsTheSame(oldItem: RouteEntity, newItem: RouteEntity): Boolean
        {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: RouteEntity, newItem: RouteEntity): Boolean
        {
            return oldItem == newItem
        }
    }

    data class FormattedDateTime(
        val date: String,
        val time: String
    )

    private fun formatShortDateTime(context: Context, createdAtMillis: Long): FormattedDateTime
    {
        val date = Date(createdAtMillis)
        val datePart = DateFormat.getDateFormat(context).format(date)
        val timePart = DateFormat.getTimeFormat(context).format(date)

        return FormattedDateTime(date = datePart, time = timePart)
    }

}