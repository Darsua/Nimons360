package com.nimons360.app.ui.customize_pin

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.databinding.ItemCustomPinBinding
import java.io.File

class CustomPinAdapter(
    private val onPinClick: (String) -> Unit,
) : ListAdapter<CustomPinOptionUi, CustomPinAdapter.PinViewHolder>(PinDiffCallback) {

    private var defaultPinPreview: Bitmap? = null

    fun submitItems(
        newItems: List<CustomPinOptionUi>,
        newDefaultPinPreview: Bitmap?,
    ) {
        val previewChanged = defaultPinPreview !== newDefaultPinPreview
        defaultPinPreview = newDefaultPinPreview
        submitList(newItems.toList()) {
            if (previewChanged) {
                currentList.indexOfFirst { it.isDefault }
                    .takeIf { it >= 0 }
                    ?.let(::notifyItemChanged)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PinViewHolder =
        PinViewHolder(
            ItemCustomPinBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            ),
        )

    override fun onBindViewHolder(holder: PinViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PinViewHolder(
        private val binding: ItemCustomPinBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: CustomPinOptionUi) {
            val context = binding.root.context
            binding.tvPinName.text = item.name
            binding.cardPinOption.strokeWidth = if (item.isSelected) {
                (2 * context.resources.displayMetrics.density).toInt()
            } else {
                1
            }
            binding.cardPinOption.strokeColor = ContextCompat.getColor(
                context,
                if (item.isSelected) R.color.primary else R.color.outline_variant,
            )
            binding.cardPinOption.setCardBackgroundColor(
                ContextCompat.getColor(
                    context,
                    if (item.isSelected) {
                        R.color.surface_container_low
                    } else {
                        R.color.surface_container_lowest
                    },
                ),
            )

            Glide.with(binding.ivPin).clear(binding.ivPin)
            binding.ivPin.isVisible = item.isDefault || item.isDownloaded
            binding.ivDownload.isVisible = !item.isDefault &&
                !item.isDownloaded &&
                !item.isDownloading
            binding.progressDownload.isVisible = item.isDownloading
            binding.progressDownload.isIndeterminate = item.downloadProgress == null
            item.downloadProgress?.let { progress ->
                binding.progressDownload.setProgressCompat(progress, true)
            }

            when {
                item.isDefault -> {
                    binding.ivPin.setImageBitmap(defaultPinPreview)
                    if (defaultPinPreview == null) {
                        binding.ivPin.setImageResource(R.drawable.ic_person)
                    }
                }
                item.isDownloaded && item.filePath != null -> {
                    Glide.with(binding.ivPin)
                        .load(File(item.filePath))
                        .fitCenter()
                        .into(binding.ivPin)
                }
                else -> binding.ivPin.setImageDrawable(null)
            }

            binding.root.alpha = if (item.isEnabled || item.isDownloading) 1f else 0.55f
            binding.root.isEnabled = item.isEnabled
            binding.root.isClickable = item.isEnabled
            binding.root.setOnClickListener(
                if (item.isEnabled) {
                    View.OnClickListener { onPinClick(item.id) }
                } else {
                    null
                },
            )
        }
    }

    private companion object {
        val PinDiffCallback = object : DiffUtil.ItemCallback<CustomPinOptionUi>() {
            override fun areItemsTheSame(
                oldItem: CustomPinOptionUi,
                newItem: CustomPinOptionUi,
            ): Boolean = oldItem.id == newItem.id

            override fun areContentsTheSame(
                oldItem: CustomPinOptionUi,
                newItem: CustomPinOptionUi,
            ): Boolean = oldItem == newItem
        }
    }
}
