package com.nimons360.app.ui.map

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetFavoriteLocationBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class FavoriteLocationBottomSheet : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "FavoriteLocationBottomSheet"
    }

    private var _binding: BottomSheetFavoriteLocationBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels(ownerProducer = { requireParentFragment() })

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = BottomSheetFavoriteLocationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val entity = viewModel.selectedFavoriteLocation.value ?: run { dismiss(); return }

        binding.tvName.text = entity.name
        binding.tvLocation.text = getString(R.string.map_location_coords, entity.latitude, entity.longitude)

        binding.btnRemove.setOnClickListener {
            viewModel.deleteFavoriteLocation(entity)
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
