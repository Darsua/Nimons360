package com.nimons360.app.ui.home.adapter

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemDiscoverFamilyBinding
import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.util.toAvatarColor

class DiscoverFamiliesAdapter(
    private val onJoinClick: (DiscoverFamily) -> Unit
) : ListAdapter<DiscoverFamily, DiscoverFamiliesAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemDiscoverFamilyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(family: DiscoverFamily) {
            // Family icon circle
            // TODO: use icon from the api, rn im too lazy for it
            binding.tvFamilyIcon.text = family.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            binding.tvFamilyIcon.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(family.name.toAvatarColor())
            }

            binding.tvFamilyName.text = family.name
            binding.tvMemberCount.text = itemView.context.resources.getQuantityString(
                com.nimons360.app.R.plurals.member_count, family.memberCount, family.memberCount
            )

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
    }

    companion object DiffCallback : DiffUtil.ItemCallback<DiscoverFamily>() {
        override fun areItemsTheSame(old: DiscoverFamily, new: DiscoverFamily) = old.id == new.id
        override fun areContentsTheSame(old: DiscoverFamily, new: DiscoverFamily) = old == new
    }
}
