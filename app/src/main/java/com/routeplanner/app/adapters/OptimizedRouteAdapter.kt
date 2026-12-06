package com.routeplanner.app.adapters

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.RouteStopEntity

class OptimizedRouteAdapter(
    private val onCompleteStop: ((RouteStopEntity) -> Unit)? = null,
    private val showCompleteButton: Boolean = false,
    private val onNavigateToStop: ((RouteStopEntity) -> Unit)? = null
) : ListAdapter<RouteStopEntity, OptimizedRouteAdapter.RouteViewHolder>(RouteStopDiffCallback()) {

    class RouteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val card: MaterialCardView = itemView as MaterialCardView
        val tvStopNumber: TextView = itemView.findViewById(R.id.tvStopNumber)
        val tvStopAddress: TextView = itemView.findViewById(R.id.tvStopAddress)
        val tvStopName: TextView = itemView.findViewById(R.id.tvStopName)
        val btnOpenGps: MaterialButton = itemView.findViewById(R.id.btnOpenGps)
        val btnDelivered: MaterialButton = itemView.findViewById(R.id.btnDelivered)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RouteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_optimized_route, parent, false)
        return RouteViewHolder(view)
    }

    override fun onBindViewHolder(holder: RouteViewHolder, position: Int) {
        val destination = getItem(position)
        val context = holder.itemView.context

        holder.tvStopNumber.text = destination.stopOrder.toString()
        holder.tvStopAddress.text = destination.addressSnapshot

        if (destination.nameSnapshot.isNullOrBlank()) {
            holder.tvStopName.visibility = View.GONE
        } else {
            holder.tvStopName.visibility = View.VISIBLE
            holder.tvStopName.text = destination.nameSnapshot
        }

        if (showCompleteButton) {
            // Parada pendiente
            //holder.card.setCardBackgroundColor(Color.WHITE)
            holder.tvStopNumber.visibility = View.VISIBLE
            holder.tvStopAddress.paintFlags =
                holder.tvStopAddress.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()

            holder.btnOpenGps.visibility =
                if (onNavigateToStop != null) View.VISIBLE else View.GONE
            holder.btnOpenGps.setOnClickListener {
                onNavigateToStop?.invoke(destination)
            }

            holder.card.isClickable = true
            holder.card.setOnClickListener {
                onNavigateToStop?.invoke(destination)
            }

            holder.btnDelivered.visibility =
                if (onCompleteStop != null) View.VISIBLE else View.GONE
            holder.btnDelivered.text = context.getString(R.string.btn_delivered)
            holder.btnDelivered.setOnClickListener {
                onCompleteStop?.invoke(destination)
            }
        } else {
            // Parada completada
            holder.card.setCardBackgroundColor(
                ContextCompat.getColor(context, R.color.rp_completed_card_bg))
            holder.tvStopNumber.visibility = View.VISIBLE
            holder.tvStopAddress.paintFlags =
                holder.tvStopAddress.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG

            holder.btnOpenGps.visibility = View.GONE
            holder.btnOpenGps.setOnClickListener(null)

            holder.card.setOnClickListener(null)
            holder.card.isClickable = false

            holder.btnDelivered.visibility =
                if (onCompleteStop != null) View.VISIBLE else View.GONE
            holder.btnDelivered.text = context.getString(R.string.btn_reopen_stop)
            holder.btnDelivered.setOnClickListener {
                onCompleteStop?.invoke(destination)
            }
        }
    }

    class RouteStopDiffCallback : DiffUtil.ItemCallback<RouteStopEntity>() {
        override fun areItemsTheSame(
            oldItem: RouteStopEntity,
            newItem: RouteStopEntity
        ): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(
            oldItem: RouteStopEntity,
            newItem: RouteStopEntity
        ): Boolean {
            return oldItem == newItem
        }
    }
}