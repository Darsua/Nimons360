package com.nimons360.app.ui.map

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemSearchResultMemberBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.util.toAvatarColor

class SearchResultAdapter(
    private val onItemClick: (MemberPresence) -> Unit,
) : ListAdapter<MemberPresence, SearchResultAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(
        private val binding: ItemSearchResultMemberBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(presence: MemberPresence) {
            val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
            binding.tvAvatar.text = initial.toString()
            binding.tvAvatar.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(presence.fullName.toAvatarColor())
            }
            binding.tvName.text = presence.fullName
            binding.tvEmail.text = presence.email.ifBlank { "-" }
            binding.root.setOnClickListener { onItemClick(presence) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemSearchResultMemberBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) =
        holder.bind(getItem(position))

    private object DiffCallback : DiffUtil.ItemCallback<MemberPresence>() {
        override fun areItemsTheSame(a: MemberPresence, b: MemberPresence) = a.userId == b.userId
        override fun areContentsTheSame(a: MemberPresence, b: MemberPresence) = a == b
    }
}
