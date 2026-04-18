package com.nimons360.app.ui.home.adapter

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.databinding.ItemMyFamilyBinding
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.toAvatarColor

class MyFamiliesAdapter(
    private val onFamilyClick: (MyFamily) -> Unit
) : ListAdapter<MyFamily, MyFamiliesAdapter.ViewHolder>(DiffCallback) {

    private var lastAnimatedPosition = -1

    inner class ViewHolder(private val binding: ItemMyFamilyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(family: MyFamily) {
            Glide.with(binding.tvFamilyIcon)
                .load(family.iconUrl)
                .placeholder(R.drawable.ic_people)
                .error(R.drawable.ic_people)
                .into(binding.tvFamilyIcon)

            binding.tvFamilyName.text = family.name
            val memberCountText = itemView.context.resources.getQuantityString(
                com.nimons360.app.R.plurals.member_count, family.memberCount, family.memberCount
            )
            binding.tvMemberCount.text = memberCountText

            binding.tvLiveBadge.visibility = if (family.isLive) View.VISIBLE else View.GONE
            binding.tvLiveBadge.contentDescription = if (family.isLive) {
                family.liveHostName?.let { name -> "Live stream by $name" } ?: "Live stream active"
            } else {
                null
            }

            // Member avatar row (up to 3)
            val avatarViews = listOf(
                binding.tvMemberAvatar1,
                binding.tvMemberAvatar2,
                binding.tvMemberAvatar3
            )
            val names = family.memberNames
            val density = itemView.resources.displayMetrics.density
            val strokeWidth = (1.5f * density).toInt().coerceAtLeast(1)
            val white = ContextCompat.getColor(itemView.context, R.color.white)
            avatarViews.forEachIndexed { index, tv ->
                if (index < names.size) {
                    tv.visibility = View.VISIBLE
                    tv.text = names[index].firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(names[index].toAvatarColor())
                        setStroke(strokeWidth, white)
                    }
                } else {
                    tv.visibility = View.GONE
                }
            }

            val overflow = names.size - 3
            if (overflow > 0) {
                binding.tvMemberOverflow.visibility = View.VISIBLE
                binding.tvMemberOverflow.text = "+$overflow"
                binding.tvMemberOverflow.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(itemView.context, R.color.surface_container_high))
                    setStroke(strokeWidth, white)
                }
            } else {
                binding.tvMemberOverflow.visibility = View.GONE
            }

            binding.root.setOnClickListener { onFamilyClick(family) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMyFamilyBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.itemView.animate().cancel()
        holder.itemView.alpha = 1f
        holder.itemView.translationY = 0f

        holder.bind(getItem(position))
        if (position > lastAnimatedPosition) {
            holder.itemView.alpha = 0f
            holder.itemView.translationY = 14f
            holder.itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260L)
                .setStartDelay((position * 24L).coerceAtMost(120L))
                .start()
            lastAnimatedPosition = position
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<MyFamily>() {
        override fun areItemsTheSame(old: MyFamily, new: MyFamily) = old.id == new.id
        override fun areContentsTheSame(old: MyFamily, new: MyFamily) = old == new
    }
}
