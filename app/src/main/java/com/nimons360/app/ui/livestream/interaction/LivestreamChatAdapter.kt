package com.nimons360.app.ui.livestream.interaction

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemLivestreamCommentBinding

data class LivestreamChatItem(
    val id: Long,
    val senderName: String,
    val message: String,
)

class LivestreamChatAdapter : ListAdapter<LivestreamChatItem, LivestreamChatAdapter.ChatViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val binding = ItemLivestreamCommentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ChatViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ChatViewHolder(
        private val binding: ItemLivestreamCommentBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LivestreamChatItem) {
            binding.tvSender.text = item.senderName
            binding.tvMessage.text = item.message
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<LivestreamChatItem>() {
        override fun areItemsTheSame(oldItem: LivestreamChatItem, newItem: LivestreamChatItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: LivestreamChatItem, newItem: LivestreamChatItem): Boolean {
            return oldItem == newItem
        }
    }
}
