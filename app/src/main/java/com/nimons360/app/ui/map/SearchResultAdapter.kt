package com.nimons360.app.ui.map

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.databinding.ItemSearchResultHeaderBinding
import com.nimons360.app.databinding.ItemSearchResultLocationBinding
import com.nimons360.app.databinding.ItemSearchResultMemberBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.util.toAvatarColor

class SearchResultAdapter(
    private val onMemberClick: (MemberPresence) -> Unit,
    private val onLocationClick: (FavoriteLocationEntity) -> Unit,
) : ListAdapter<SearchResult, RecyclerView.ViewHolder>(DiffCallback) {

    inner class HeaderViewHolder(
        private val binding: ItemSearchResultHeaderBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SearchResult.Header) {
            binding.tvSectionLabel.text = item.label
        }
    }

    inner class MemberViewHolder(
        private val binding: ItemSearchResultMemberBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SearchResult.Member) {
            val presence = item.presence
            val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
            binding.tvAvatar.text = initial.toString()
            binding.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(presence.fullName.toAvatarColor())
            }
            binding.tvName.text = presence.fullName
            binding.tvEmail.text = presence.email.ifBlank { "-" }
            binding.root.setOnClickListener { onMemberClick(presence) }
        }
    }

    inner class LocationViewHolder(
        private val binding: ItemSearchResultLocationBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SearchResult.Location) {
            binding.tvName.text = item.entity.name
            binding.root.setOnClickListener { onLocationClick(item.entity) }
        }
    }

    override fun getItemViewType(position: Int) = when (getItem(position)) {
        is SearchResult.Header -> VIEW_TYPE_HEADER
        is SearchResult.Member -> VIEW_TYPE_MEMBER
        is SearchResult.Location -> VIEW_TYPE_LOCATION
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_HEADER -> HeaderViewHolder(
                ItemSearchResultHeaderBinding.inflate(inflater, parent, false)
            )
            VIEW_TYPE_MEMBER -> MemberViewHolder(
                ItemSearchResultMemberBinding.inflate(inflater, parent, false)
            )
            else -> LocationViewHolder(
                ItemSearchResultLocationBinding.inflate(inflater, parent, false)
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is SearchResult.Header -> (holder as HeaderViewHolder).bind(item)
            is SearchResult.Member -> (holder as MemberViewHolder).bind(item)
            is SearchResult.Location -> (holder as LocationViewHolder).bind(item)
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SearchResult>() {
        override fun areItemsTheSame(a: SearchResult, b: SearchResult) = when {
            a is SearchResult.Header && b is SearchResult.Header -> a.label == b.label
            a is SearchResult.Member && b is SearchResult.Member -> a.presence.userId == b.presence.userId
            a is SearchResult.Location && b is SearchResult.Location -> a.entity.id == b.entity.id
            else -> false
        }
        override fun areContentsTheSame(a: SearchResult, b: SearchResult) = a == b
    }

    companion object {
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_MEMBER = 1
        private const val VIEW_TYPE_LOCATION = 2
    }
}
