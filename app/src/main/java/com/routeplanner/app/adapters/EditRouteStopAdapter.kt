package com.routeplanner.app.adapters

import android.os.Handler
import android.os.Looper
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

class EditRouteStopAdapter(
    private val onMoveUp: (RouteStopEntity) -> Unit,
    private val onMoveDown: (RouteStopEntity) -> Unit,
    private val onRemove: (RouteStopEntity) -> Unit
) : ListAdapter<RouteStopEntity, EditRouteStopAdapter.StopViewHolder>(StopDiffCallback()) {

    private var highlightedStopId: Int? = null
    private var highlightedDestinationId: Int? = null
    private var highlightedStopAddress: String? = null
    private var highlightedStopLatitude: Double? = null
    private var highlightedStopLongitude: Double? = null
    private val highlightHandler = Handler(Looper.getMainLooper())
    private var highlightGeneration = 0

    class StopViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
    {
        val card: MaterialCardView = itemView as MaterialCardView
        val defaultCardBackgroundColor = card.cardBackgroundColor
        val tvNumber: TextView = itemView.findViewById(R.id.tvEditStopNumber)
        val tvAddress: TextView = itemView.findViewById(R.id.tvEditStopAddress)
        val tvName: TextView = itemView.findViewById(R.id.tvEditStopName)
        val tvStatus: TextView = itemView.findViewById(R.id.tvEditStopStatus)
        val btnMoveUp: MaterialButton = itemView.findViewById(R.id.btnMoveStopUp)
        val btnMoveDown: MaterialButton = itemView.findViewById(R.id.btnMoveStopDown)
        val btnRemove: MaterialButton = itemView.findViewById(R.id.btnRemoveStop)
    }

    fun highlightStop(stop: RouteStopEntity)
    {
        highlightGeneration++
        val currentGeneration = highlightGeneration

        highlightedStopId = stop.id.takeIf { it != 0 }
        highlightedDestinationId = stop.destinationId
        highlightedStopAddress = stop.addressSnapshot
        highlightedStopLatitude = stop.latitude
        highlightedStopLongitude = stop.longitude

        val position = currentList.indexOfFirst {
            isSameStop(it, stop)
        }

        if (position == -1) return

        notifyItemChanged(position)

        highlightHandler.postDelayed({
            if (highlightGeneration == currentGeneration) {

                val currentPosition = currentList.indexOfFirst {
                    isHighlighted(it)
                }

                highlightedStopId = null
                highlightedDestinationId = null
                highlightedStopAddress = null
                highlightedStopLatitude = null
                highlightedStopLongitude = null

                if (currentPosition != -1) {
                    notifyItemChanged(currentPosition)
                }
            }
        }, 1200)
    }

    private fun isSameStop(
        first: RouteStopEntity,
        second: RouteStopEntity
    ): Boolean {
        return when {
            second.id != 0 -> first.id == second.id

            second.destinationId != null ->
                first.id == 0 &&
                        first.destinationId == second.destinationId

            else ->
                first.id == 0 &&
                        first.destinationId == null &&
                        first.addressSnapshot == second.addressSnapshot &&
                        first.latitude == second.latitude &&
                        first.longitude == second.longitude
        }
    }

    private fun isHighlighted(stop: RouteStopEntity): Boolean {
        return when {
            highlightedStopId != null ->
                stop.id == highlightedStopId

            highlightedDestinationId != null ->
                stop.id == 0 &&
                        stop.destinationId == highlightedDestinationId

            highlightedStopAddress != null ->
                stop.id == 0 &&
                        stop.destinationId == null &&
                        stop.addressSnapshot == highlightedStopAddress &&
                        stop.latitude == highlightedStopLatitude &&
                        stop.longitude == highlightedStopLongitude

            else -> false
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup,
                                    viewType: Int): StopViewHolder
    {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_edit_route_stop, parent, false)
        return StopViewHolder(view)
    }

    override fun onBindViewHolder(holder: StopViewHolder,
                                  position: Int)
    {
        val stop = getItem(position)
        val completed = stop.isCompleted

        val isHighlighted = isHighlighted(stop)

        if (isHighlighted)
        {
            holder.card.setCardBackgroundColor(
                ContextCompat.getColor(
                    holder.itemView.context,
                    R.color.rp_icon_background))

            holder.card.strokeColor = ContextCompat.getColor(
                holder.itemView.context,
                R.color.rp_primary)

            holder.card.strokeWidth = holder.itemView.resources
                .getDimensionPixelSize(R.dimen.card_stroke_width_highlight)

        }
        else
        {
            holder.card.setCardBackgroundColor(holder.defaultCardBackgroundColor)

            holder.card.strokeColor = ContextCompat.getColor(
                holder.itemView.context,
                R.color.rp_outline)

            holder.card.strokeWidth = holder.itemView.resources
                .getDimensionPixelSize(R.dimen.card_stroke_width_default)
        }

        holder.tvNumber.text = holder.itemView.context.getString(
            R.string.title_cardview_stop_number_format,
            position + 1)
        holder.tvAddress.text = stop.addressSnapshot

        if (stop.nameSnapshot.isNullOrBlank())
        {
            holder.tvName.visibility = View.GONE
        }
        else
        {
            holder.tvName.visibility = View.VISIBLE
            holder.tvName.text = stop.nameSnapshot
        }

        holder.tvStatus.text = holder.itemView.context.getString(
            if (completed) R.string.text_stop_status_completed
            else R.string.text_stop_status_pending
        )

        val canMoveUp = !completed &&
                position > 0 &&
                !getItem(position - 1).isCompleted

        val canMoveDown = !completed &&
                position < itemCount - 1 &&
                !getItem(position + 1).isCompleted

        holder.btnMoveUp.isEnabled = canMoveUp
        holder.btnMoveDown.isEnabled = canMoveDown

        holder.btnMoveUp.alpha = if (canMoveUp) 1f else 0.5f
        holder.btnMoveDown.alpha = if (canMoveDown) 1f else 0.5f

        holder.btnRemove.isEnabled = !completed
        holder.btnRemove.alpha = if (completed) 0.5f else 1f

        holder.btnMoveUp.setOnClickListener { onMoveUp(stop) }
        holder.btnMoveDown.setOnClickListener { onMoveDown(stop) }
        holder.btnRemove.setOnClickListener { onRemove(stop) }
    }

    private class StopDiffCallback :
        DiffUtil.ItemCallback<RouteStopEntity>()
    {
        override fun areItemsTheSame(oldItem: RouteStopEntity,
                                     newItem: RouteStopEntity): Boolean
        {
            return if (oldItem.id != 0 && newItem.id != 0)
            {
                oldItem.id == newItem.id
            }
            else
            {
                oldItem === newItem
            }
        }

        override fun areContentsTheSame(oldItem: RouteStopEntity,
                                        newItem: RouteStopEntity): Boolean
        {
            return oldItem == newItem
        }
    }

}