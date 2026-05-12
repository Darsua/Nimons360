package com.nimons360.app.ui.home.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.databinding.ItemDiscoverFamilyBinding
import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.util.loadAvatar

class DiscoverFamiliesAdapter(
    private val onJoinClick: (DiscoverFamily) -> Unit
) : ListAdapter<DiscoverFamily, DiscoverFamiliesAdapter.ViewHolder>(DiffCallback) {

    private var lastAnimatedPosition = -1

    inner class ViewHolder(private val binding: ItemDiscoverFamilyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(family: DiscoverFamily) {
            Glide.with(binding.tvFamilyIcon)
                .load(family.iconUrl)
                .placeholder(R.drawable.ic_people)
                .error(R.drawable.ic_people)
                .into(binding.tvFamilyIcon)

            binding.tvFamilyName.text = family.name
            binding.tvMemberCount.text = itemView.context.resources.getQuantityString(
                com.nimons360.app.R.plurals.member_count, family.memberCount, family.memberCount
            )

            val avatarViews = listOf(
                binding.ivMemberAvatar1,
                binding.ivMemberAvatar2,
                binding.ivMemberAvatar3,
            )
            val avatars = family.memberAvatars
            avatarViews.forEachIndexed { index, imageView ->
                if (index < avatars.size) {
                    imageView.visibility = View.VISIBLE
                    imageView.loadAvatar(avatars[index].name, avatars[index].photoUrl)
                } else {
                    imageView.visibility = View.GONE
                }
            }

            val overflow = avatars.size - 3
            if (overflow > 0) {
                binding.tvMemberOverflow.visibility = View.VISIBLE
                binding.tvMemberOverflow.text = "+$overflow"
            } else {
                binding.tvMemberOverflow.visibility = View.GONE
            }

            binding.btnJoin.setOnClickListener { onJoinClick(family) }
            binding.root.setOnClickListener { onJoinClick(family) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemDiscoverFamilyBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
        if (position > lastAnimatedPosition) {
            holder.itemView.alpha = 0f
            holder.itemView.translationY = 12f
            holder.itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(240L)
                .setStartDelay((position * 22L).coerceAtMost(130L))
                .start()
            lastAnimatedPosition = position
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<DiscoverFamily>() {
        override fun areItemsTheSame(old: DiscoverFamily, new: DiscoverFamily) = old.id == new.id
        override fun areContentsTheSame(old: DiscoverFamily, new: DiscoverFamily) = old == new
    }
}
