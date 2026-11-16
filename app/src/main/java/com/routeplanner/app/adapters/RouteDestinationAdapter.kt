package com.routeplanner.app.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.DestinationEntity

class RouteDestinationAdapter(
    private val onSelectionChanged: (List<DestinationEntity>) -> Unit,
    private val singleSelectionMode: Boolean = false
) : RecyclerView.Adapter<RouteDestinationAdapter.DestinationViewHolder>() {

    private val destinations = mutableListOf<DestinationEntity>()
    private val selectedIds = mutableSetOf<Int>()
    private val filteredDestinations = mutableListOf<DestinationEntity>()
    private var currentQuery = ""

    class DestinationViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        val cardDestination: MaterialCardView =
            itemView.findViewById(R.id.cardDestination)

        val tvDestinationName: TextView =
            itemView.findViewById(R.id.tvDestinationName)

        val tvDestinationAddress: TextView =
            itemView.findViewById(R.id.tvDestinationAddress)

        val checkBox: MaterialCheckBox =
            itemView.findViewById(R.id.cbSelectDestination)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): DestinationViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(
                R.layout.item_route_destination,
                parent,
                false
            )

        return DestinationViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: DestinationViewHolder,
        position: Int
    ) {

        val destination = filteredDestinations[position]

        // Mostrar el nombre solamente si existe.
        if (destination.name.isNullOrBlank()) {
            holder.tvDestinationName.visibility = View.GONE
        } else {
            holder.tvDestinationName.visibility = View.VISIBLE
            holder.tvDestinationName.text = destination.name
        }

        // Mostrar siempre la dirección.
        holder.tvDestinationAddress.text = destination.address

        // Evitar que el listener anterior interfiera al reutilizar la vista.
        holder.checkBox.setOnCheckedChangeListener(null)

        holder.checkBox.isChecked =
            selectedIds.contains(destination.id)

        holder.checkBox.setOnCheckedChangeListener { _, isChecked ->

            if (singleSelectionMode) {
                val previousSelectedId = selectedIds.firstOrNull()
                selectedIds.clear()

                if (isChecked) {
                    selectedIds.add(destination.id)
                }

                if (previousSelectedId != null && previousSelectedId != destination.id) {
                    val previousIndex = destinations.indexOfFirst { it.id == previousSelectedId }
                    if (previousIndex != -1) notifyItemChanged(previousIndex)
                }
                val currentIndex = holder.bindingAdapterPosition
                if (currentIndex != RecyclerView.NO_POSITION) {
                    notifyItemChanged(currentIndex)
                }
            } else {

                if (isChecked) {
                    selectedIds.add(destination.id)
                } else {
                    selectedIds.remove(destination.id)
                }
            }

            onSelectionChanged(
                destinations.filter {
                    selectedIds.contains(it.id)
                }
            )
        }

        // Permitir seleccionar pulsando también sobre la tarjeta.
        holder.cardDestination.setOnClickListener {
            holder.checkBox.isChecked =
                !holder.checkBox.isChecked
        }
    }

    override fun getItemCount(): Int = filteredDestinations.size

    private fun applyFilter() {
        filteredDestinations.clear()

        if (currentQuery.isBlank()) {
            filteredDestinations.addAll(destinations)
        } else {
            filteredDestinations.addAll(
                destinations.filter { destination ->
                    destination.name.orEmpty().contains(
                        currentQuery,
                        ignoreCase = true
                    ) || destination.address.contains(
                        currentQuery,
                        ignoreCase = true
                    )
                }
            )
        }
    }
    
    fun filterDestinations(query: String) {
        val oldFilteredDestinations = filteredDestinations.toList()

        currentQuery = query.trim()
        applyFilter()

        val diffCallback = object : androidx.recyclerview.widget.DiffUtil.Callback() {

            override fun getOldListSize(): Int =
                oldFilteredDestinations.size

            override fun getNewListSize(): Int =
                filteredDestinations.size

            override fun areItemsTheSame(
                oldItemPosition: Int,
                newItemPosition: Int
            ): Boolean {
                return oldFilteredDestinations[oldItemPosition].id ==
                        filteredDestinations[newItemPosition].id
            }

            override fun areContentsTheSame(
                oldItemPosition: Int,
                newItemPosition: Int
            ): Boolean {
                return oldFilteredDestinations[oldItemPosition] ==
                        filteredDestinations[newItemPosition]
            }
        }

        val diffResult =
            androidx.recyclerview.widget.DiffUtil.calculateDiff(diffCallback)

        diffResult.dispatchUpdatesTo(this)
    }

    fun updateDestinations(newDestinations: List<DestinationEntity>) {
        val oldVisibleDestinations = filteredDestinations.toList()

        destinations.clear()
        destinations.addAll(newDestinations)

        selectedIds.retainAll(destinations.map { it.id }.toSet())

        applyFilter()

        val diffCallback = object : androidx.recyclerview.widget.DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldVisibleDestinations.size

            override fun getNewListSize(): Int = filteredDestinations.size

            override fun areItemsTheSame(
                oldItemPosition: Int,
                newItemPosition: Int
            ): Boolean {
                return oldVisibleDestinations[oldItemPosition].id ==
                        filteredDestinations[newItemPosition].id
            }

            override fun areContentsTheSame(
                oldItemPosition: Int,
                newItemPosition: Int
            ): Boolean {
                return oldVisibleDestinations[oldItemPosition] ==
                        filteredDestinations[newItemPosition]
            }
        }

        val diffResult =
            androidx.recyclerview.widget.DiffUtil.calculateDiff(diffCallback)

        diffResult.dispatchUpdatesTo(this)

        onSelectionChanged(
            destinations.filter { selectedIds.contains(it.id) }
        )
    }

    fun restoreSelection(ids: Set<Int>) {

        selectedIds.clear()

        if (singleSelectionMode) {
            ids.firstOrNull()?.let {
                selectedIds.add(it)
            }
        } else {
            selectedIds.addAll(ids)
        }

        if (destinations.isNotEmpty()) {
            notifyItemRangeChanged(0, filteredDestinations.size)
        }

        onSelectionChanged(
            destinations.filter {
                selectedIds.contains(it.id)
            }
        )
    }
}