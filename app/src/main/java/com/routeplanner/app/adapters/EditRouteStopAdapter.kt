package com.routeplanner.app.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.RouteStopEntity

class EditRouteStopAdapter(
    private val onMoveUp: (RouteStopEntity) -> Unit,
    private val onMoveDown: (RouteStopEntity) -> Unit,
    private val onRemove: (RouteStopEntity) -> Unit
) : ListAdapter<RouteStopEntity, EditRouteStopAdapter.StopViewHolder>(StopDiffCallback()) {

    class StopViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
    {
        val tvNumber: TextView = itemView.findViewById(R.id.tvEditStopNumber)
        val tvAddress: TextView = itemView.findViewById(R.id.tvEditStopAddress)
        val tvName: TextView = itemView.findViewById(R.id.tvEditStopName)
        val tvStatus: TextView = itemView.findViewById(R.id.tvEditStopStatus)
        val btnMoveUp: MaterialButton = itemView.findViewById(R.id.btnMoveStopUp)
        val btnMoveDown: MaterialButton = itemView.findViewById(R.id.btnMoveStopDown)
        val btnRemove: MaterialButton = itemView.findViewById(R.id.btnRemoveStop)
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
        //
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
        //holder.btnMoveUp.isEnabled = !completed && position > 0
        //holder.btnMoveDown.isEnabled = !completed && position < itemCount - 1
        //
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