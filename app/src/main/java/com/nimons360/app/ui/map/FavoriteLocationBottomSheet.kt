package com.nimons360.app.ui.map

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetFavoriteLocationBinding
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class FavoriteLocationBottomSheet : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "FavoriteLocationBottomSheet"
    }

    private var _binding: BottomSheetFavoriteLocationBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels(ownerProducer = { requireParentFragment() })

    private val photoBitmaps = mutableListOf<Bitmap>()
    private lateinit var photoAdapter: LocationPhotoAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BottomSheetFavoriteLocationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val entity = viewModel.selectedFavoriteLocation.value ?: run { dismiss(); return }

        binding.tvName.text = entity.name
        binding.tvLocation.text = getString(R.string.map_location_coords, entity.latitude, entity.longitude)

        if (entity.description.isNotBlank()) {
            binding.tvDescription.text = entity.description
            binding.tvDescription.isVisible = true
        }

        // Photo strip
        photoAdapter = LocationPhotoAdapter(photoBitmaps, onRemove = {})
        binding.rvPhotos.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.rvPhotos.adapter = photoAdapter

        entity.photoPaths.forEach { path ->
            Glide.with(this)
                .asBitmap()
                .load(File(path))
                .into(object : CustomTarget<Bitmap>() {
                    override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                        photoAdapter.addBitmap(resource)
                        binding.rvPhotos.isVisible = true
                    }
                    override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {}
                })
        }

        binding.btnNavigate.setOnClickListener {
            val uri = "https://maps.google.com/maps?daddr=${entity.latitude},${entity.longitude}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            try {
                startActivity(intent)
            } catch (e: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(requireContext(), "No maps app installed", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnEdit.setOnClickListener {
            dismiss()
            MarkLocationBottomSheet.editInstance(
                entityId = entity.id,
                lat = entity.latitude,
                lng = entity.longitude,
                name = entity.name,
                description = entity.description,
            ).show(parentFragmentManager, MarkLocationBottomSheet.TAG)
        }

        binding.btnDelete.setOnClickListener { showDeleteConfirmation(entity.name) }
        binding.btnClose.setOnClickListener { dismiss() }
    }

    private fun showDeleteConfirmation(name: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.map_delete_confirm_title)
            .setMessage(getString(R.string.map_delete_confirm_message, name))
            .setPositiveButton(R.string.map_delete_confirm_yes) { _, _ ->
                val entity = viewModel.selectedFavoriteLocation.value ?: return@setPositiveButton
                viewModel.deleteFavoriteLocation(entity)
                dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
