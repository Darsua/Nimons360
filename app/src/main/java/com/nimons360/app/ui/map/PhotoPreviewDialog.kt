package com.nimons360.app.ui.map

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.nimons360.app.R
import java.io.File
import kotlin.math.abs

class PhotoPreviewDialog : DialogFragment() {

    private lateinit var root: View
    private lateinit var pager: RecyclerView
    private lateinit var counter: TextView
    private val snapHelper = PagerSnapHelper()

    private val photoPaths: List<String>
        get() = arguments?.getStringArrayList(ARG_PHOTO_PATHS).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.dialog_photo_preview, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (photoPaths.isEmpty()) {
            dismissAllowingStateLoss()
            return
        }

        root = view.findViewById(R.id.photo_preview_root)
        pager = view.findViewById(R.id.photo_preview_pager)
        counter = view.findViewById(R.id.photo_preview_counter)

        val initialPosition = savedInstanceState?.getInt(STATE_CURRENT_POSITION)
            ?: arguments?.getInt(ARG_INITIAL_INDEX, 0)
            ?: 0
        val layoutManager = LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false)
        pager.layoutManager = layoutManager
        pager.adapter = PreviewAdapter(photoPaths)
        pager.setHasFixedSize(true)
        snapHelper.attachToRecyclerView(pager)
        pager.scrollToPosition(initialPosition.coerceIn(0, photoPaths.lastIndex))
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updatePageTransforms()
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) updateCounter()
            }
        })

        view.findViewById<ImageButton>(R.id.photo_preview_close).setOnClickListener {
            dismissWithAnimation()
        }
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(180L).start()
        pager.post {
            updateCounter()
            updatePageTransforms()
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.BLACK))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::pager.isInitialized) {
            currentPosition()?.let { outState.putInt(STATE_CURRENT_POSITION, it) }
        }
        super.onSaveInstanceState(outState)
    }

    private fun updateCounter() {
        val position = currentPosition() ?: return
        counter.text = getString(
            R.string.map_photo_preview_counter,
            position + 1,
            photoPaths.size,
        )
    }

    private fun currentPosition(): Int? {
        val snappedView = snapHelper.findSnapView(pager.layoutManager) ?: return null
        return pager.getChildAdapterPosition(snappedView)
            .takeIf { it != RecyclerView.NO_POSITION }
    }

    private fun updatePageTransforms() {
        if (pager.width == 0) return
        val viewportCenter = pager.width / 2f
        for (index in 0 until pager.childCount) {
            val child = pager.getChildAt(index)
            val childCenter = (child.left + child.right) / 2f
            val distance = (abs(childCenter - viewportCenter) / pager.width).coerceIn(0f, 1f)
            val scale = 1f - distance * 0.06f
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = 1f - distance * 0.2f
        }
    }

    private fun dismissWithAnimation() {
        root.animate()
            .alpha(0f)
            .setDuration(140L)
            .withEndAction { dismiss() }
            .start()
    }

    private class PreviewAdapter(
        private val photoPaths: List<String>,
    ) : RecyclerView.Adapter<PreviewViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PreviewViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photo_preview, parent, false)
            return PreviewViewHolder(view)
        }

        override fun onBindViewHolder(holder: PreviewViewHolder, position: Int) {
            holder.image.resetZoom()
            Glide.with(holder.image)
                .load(File(photoPaths[position]))
                .dontTransform()
                .into(holder.image)
        }

        override fun onViewRecycled(holder: PreviewViewHolder) {
            Glide.with(holder.image).clear(holder.image)
            holder.image.resetZoom()
            super.onViewRecycled(holder)
        }

        override fun getItemCount(): Int = photoPaths.size
    }

    private class PreviewViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ZoomImageView = view.findViewById(R.id.photo_preview_image)
    }

    companion object {
        const val TAG = "PhotoPreviewDialog"

        private const val ARG_PHOTO_PATHS = "photoPaths"
        private const val ARG_INITIAL_INDEX = "initialIndex"
        private const val STATE_CURRENT_POSITION = "currentPosition"

        fun newInstance(photoPaths: List<String>, initialIndex: Int) =
            PhotoPreviewDialog().apply {
                arguments = bundleOf(
                    ARG_PHOTO_PATHS to ArrayList(photoPaths),
                    ARG_INITIAL_INDEX to initialIndex,
                )
            }
    }
}
