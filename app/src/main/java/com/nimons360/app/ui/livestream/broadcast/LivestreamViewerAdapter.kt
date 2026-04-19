package com.nimons360.app.ui.livestream.broadcast

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemLivestreamViewerBinding
import com.nimons360.app.util.toAvatarColor

data class LivestreamViewerItem(
    val identity: String,
    val displayName: String,
    val secondaryText: String? = null,
)

class LivestreamViewerAdapter : ListAdapter<LivestreamViewerItem, LivestreamViewerAdapter.ViewerViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewerViewHolder {
        val binding = ItemLivestreamViewerBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewerViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewerViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewerViewHolder(
        private val binding: ItemLivestreamViewerBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LivestreamViewerItem) {
            val source = item.displayName.ifBlank { item.identity }
            val initial = source.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

            binding.tvAvatar.text = initial
            binding.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(source.toAvatarColor())
            }
            binding.tvName.text = source

            val secondary = item.secondaryText.orEmpty().trim()
            binding.tvIdentity.text = secondary
            binding.tvIdentity.visibility = if (secondary.isBlank()) {
                android.view.View.GONE
            } else {
                android.view.View.VISIBLE
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<LivestreamViewerItem>() {
        override fun areItemsTheSame(oldItem: LivestreamViewerItem, newItem: LivestreamViewerItem): Boolean {
            return oldItem.identity == newItem.identity
        }

        override fun areContentsTheSame(oldItem: LivestreamViewerItem, newItem: LivestreamViewerItem): Boolean {
            return oldItem == newItem
        }
    }
}
