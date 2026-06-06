package com.nimons360.app.ui.livestream.interaction

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemLivestreamCommentBinding
import com.nimons360.app.databinding.ItemLivestreamLogBinding
import com.nimons360.app.util.loadAvatar

enum class LivestreamChatItemType {
    Comment,
    SystemLog,
}

data class LivestreamChatItem(
    val id: Long,
    val senderIdentity: String = "",
    val senderName: String,
    val message: String,
    val profileImageUrl: String? = null,
    val type: LivestreamChatItemType = LivestreamChatItemType.Comment,
)

class LivestreamChatAdapter : ListAdapter<LivestreamChatItem, RecyclerView.ViewHolder>(DiffCallback) {

    private companion object {
        const val TYPE_COMMENT = 0
        const val TYPE_SYSTEM_LOG = 1
    }

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position).type) {
            LivestreamChatItemType.Comment -> TYPE_COMMENT
            LivestreamChatItemType.SystemLog -> TYPE_SYSTEM_LOG
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_SYSTEM_LOG) {
            val binding = ItemLivestreamLogBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
            SystemLogViewHolder(binding)
        } else {
            val binding = ItemLivestreamCommentBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
            CommentViewHolder(binding)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is CommentViewHolder -> holder.bind(item)
            is SystemLogViewHolder -> holder.bind(item)
        }
    }

    class CommentViewHolder(
        private val binding: ItemLivestreamCommentBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LivestreamChatItem) {
            binding.ivAvatar.loadAvatar(item.senderName, item.profileImageUrl)
            binding.tvSender.text = item.senderName
            binding.tvMessage.text = item.message
        }
    }

    class SystemLogViewHolder(
        private val binding: ItemLivestreamLogBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LivestreamChatItem) {
            binding.tvLog.text = item.message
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
