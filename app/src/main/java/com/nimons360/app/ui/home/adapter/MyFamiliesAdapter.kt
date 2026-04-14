package com.nimons360.app.ui.home.adapter

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.databinding.ItemMyFamilyBinding
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.toAvatarColor

class MyFamiliesAdapter(
    private val onFamilyClick: (MyFamily) -> Unit
) : ListAdapter<MyFamily, MyFamiliesAdapter.ViewHolder>(DiffCallback) {

    inner class ViewHolder(private val binding: ItemMyFamilyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(family: MyFamily) {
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

            // Member avatar row (up to 3)
            val avatarViews = listOf(
                binding.tvMemberAvatar1,
                binding.tvMemberAvatar2,
                binding.tvMemberAvatar3
            )
            val names = family.memberNames
            avatarViews.forEachIndexed { index, tv ->
                if (index < names.size) {
                    tv.visibility = View.VISIBLE
                    tv.text = names[index].firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(names[index].toAvatarColor())
                    }
                } else {
                    tv.visibility = View.GONE
                }
            }

            val overflow = names.size - 3
            if (overflow > 0) {
                binding.tvMemberOverflow.visibility = View.VISIBLE
                binding.tvMemberOverflow.text = "+$overflow"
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
        holder.bind(getItem(position))
    }

    companion object DiffCallback : DiffUtil.ItemCallback<MyFamily>() {
        override fun areItemsTheSame(old: MyFamily, new: MyFamily) = old.id == new.id
        override fun areContentsTheSame(old: MyFamily, new: MyFamily) = old == new
    }
}
