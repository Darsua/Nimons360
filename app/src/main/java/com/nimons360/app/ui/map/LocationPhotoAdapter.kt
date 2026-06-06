package com.nimons360.app.ui.map

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.nimons360.app.R

class LocationPhotoAdapter(
    private val bitmaps: MutableList<Bitmap>,
    private val onRemove: (Int) -> Unit,
    private val onAddClick: (() -> Unit)? = null,
    private val onPhotoClick: ((Int) -> Unit)? = null,
    private val maxPhotos: Int = 5,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_PHOTO = 0
        private const val VIEW_TYPE_ADD = 1
    }

    // true when this adapter is in an editable context (add/remove enabled)
    private val editable = onAddClick != null

    private fun canAdd() = editable && bitmaps.size < maxPhotos

    inner class PhotoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.iv_photo)
        val remove: View = view.findViewById(R.id.btn_remove_photo)
    }

    inner class AddViewHolder(view: View) : RecyclerView.ViewHolder(view)

    override fun getItemViewType(position: Int): Int =
        if (position < bitmaps.size) VIEW_TYPE_PHOTO else VIEW_TYPE_ADD

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_PHOTO -> PhotoViewHolder(
                inflater.inflate(R.layout.item_location_photo, parent, false)
            )
            else -> object : RecyclerView.ViewHolder(
                inflater.inflate(R.layout.item_photo_add, parent, false)
            ) {}.also { vh -> vh.itemView.setOnClickListener { onAddClick?.invoke() } }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder !is PhotoViewHolder) return
        holder.image.setImageBitmap(bitmaps[position])
        holder.image.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) onPhotoClick?.invoke(pos)
        }
        holder.remove.visibility = if (editable) View.VISIBLE else View.GONE
        if (editable) {
            holder.remove.setOnClickListener {
                val pos = holder.adapterPosition
                if (pos != RecyclerView.NO_POSITION) onRemove(pos)
            }
        }
    }

    override fun getItemCount(): Int = bitmaps.size + if (canAdd()) 1 else 0

    fun addBitmap(bitmap: Bitmap) {
        bitmaps.add(bitmap)
        notifyDataSetChanged()
    }

    fun removeBitmap(index: Int) {
        if (index in bitmaps.indices) {
            bitmaps.removeAt(index)
            notifyDataSetChanged()
        }
    }
}
