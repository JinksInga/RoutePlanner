package com.routeplanner.app.adapters

import android.os.Build
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.routeplanner.app.R
import com.routeplanner.app.data.database.entity.DestinationEntity
import com.routeplanner.app.databinding.ItemDestinationBinding

class DestinationAdapter(
    private val onEdit: (DestinationEntity) -> Unit,
    private val onDelete: (DestinationEntity) -> Unit,
    private val onOpenInNavigation: (DestinationEntity) -> Unit
) : ListAdapter<DestinationEntity, DestinationAdapter.DestinationViewHolder>(DestinationDiffCallback()) {

    class DestinationViewHolder(
        val binding: ItemDestinationBinding
    ) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup,
                                    viewType: Int): DestinationViewHolder
    {
        val binding = ItemDestinationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return DestinationViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: DestinationViewHolder,
        position: Int
    ) {
        val destination = getItem(position)

        holder.binding.tvAddress.text = destination.address

        if (destination.name.isNullOrBlank())
        {
            holder.binding.tvDestinationName.visibility = View.GONE
        }
        else
        {
            holder.binding.tvDestinationName.visibility = View.VISIBLE
            holder.binding.tvDestinationName.text = destination.name
        }

        holder.binding.btnMoreOptions.contentDescription =
            holder.binding.btnMoreOptions.context.getString(
                R.string.content_description_more_options,
                destination.name
            )

        holder.binding.btnMoreOptions.setOnClickListener { anchor ->
            val popup = PopupMenu(anchor.context, anchor)
            popup.menuInflater.inflate(R.menu.menu_destination_options, popup.menu)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                popup.setForceShowIcon(true)
            }

            // Cambia de color el ícono y el texto de la opción ELIMINAR del menú.
            popup.menu.findItem(
                R.id.action_delete_destination)?.let { deleteItem ->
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
                    R.id.action_edit_destination -> {
                        onEdit(destination)
                        true
                    }
                    R.id.action_open_in_navigation -> {
                        onOpenInNavigation(destination)
                        true
                    }
                    R.id.action_delete_destination -> {
                        onDelete(destination)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    class DestinationDiffCallback : DiffUtil.ItemCallback<DestinationEntity>()
    {
        override fun areItemsTheSame(oldItem: DestinationEntity,
                                     newItem: DestinationEntity): Boolean
        {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: DestinationEntity,
                                        newItem: DestinationEntity): Boolean
        {
            return oldItem == newItem
        }
    }

}