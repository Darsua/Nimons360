package com.nimons360.app.ui.create_family

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.databinding.ItemCreateFamilyIconBinding

class CreateFamilyIconsAdapter(
    private val onIconClick: (String) -> Unit
) : RecyclerView.Adapter<CreateFamilyIconsAdapter.ViewHolder>() {

    private var icons: List<String> = emptyList()
    private var selectedIconUrl: String? = null

    fun submitIcons(iconUrls: List<String>) {
        icons = iconUrls
        notifyDataSetChanged()
    }

    fun setSelectedIcon(url: String) {
        if (selectedIconUrl == url) return

        val oldIndex = icons.indexOf(selectedIconUrl)
        val newIndex = icons.indexOf(url)
        selectedIconUrl = url

        if (oldIndex >= 0) notifyItemChanged(oldIndex)
        if (newIndex >= 0) notifyItemChanged(newIndex)
        if (oldIndex < 0 && newIndex < 0) notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCreateFamilyIconBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(icons[position], icons[position] == selectedIconUrl)
    }

    override fun getItemCount(): Int = icons.size

    inner class ViewHolder(
        private val binding: ItemCreateFamilyIconBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(iconUrl: String, selected: Boolean) {
            val context = binding.root.context
            binding.cardIconOption.setCardBackgroundColor(
                ContextCompat.getColor(
                    context,
                    if (selected) R.color.primary_container else R.color.surface_container_lowest
                )
            )
            binding.cardIconOption.strokeWidth = if (selected) {
                (2 * context.resources.displayMetrics.density).toInt()
            } else {
                0
            }
            binding.cardIconOption.strokeColor = ContextCompat.getColor(context, R.color.primary)

            Glide.with(binding.ivIcon)
                .load(iconUrl)
                .placeholder(R.drawable.ic_people)
                .error(R.drawable.ic_people)
                .into(binding.ivIcon)

            binding.root.setOnClickListener { onIconClick(iconUrl) }
        }
    }
}
