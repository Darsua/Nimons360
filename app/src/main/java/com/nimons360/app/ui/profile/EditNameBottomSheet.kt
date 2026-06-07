package com.nimons360.app.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.databinding.BottomSheetEditNameBinding
import com.nimons360.app.util.expandForLandscape
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class EditNameBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetEditNameBinding? = null
    private val binding get() = _binding!!

    // shares the same ViewModel instance as ProfileFragment (parent fragment)
    private val viewModel: ProfileViewModel by viewModels(
        ownerProducer = { requireParentFragment() }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetEditNameBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // start expanded, no peek state
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
        // keyboard pops up above the sheet
        dialog?.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )

        // pre-fill with current name
        val currentName = (viewModel.uiState.value as? ProfileUiState.Success)?.user?.fullName
        binding.etName.setText(currentName)
        binding.etName.setSelection(currentName?.length ?: 0)
        binding.etName.requestFocus()

        binding.btnCancel.setOnClickListener { dismiss() }

        binding.btnSave.setOnClickListener {
            val name = binding.etName.text?.toString()?.trim().orEmpty()
            if (name.isBlank()) {
                binding.tilName.error = getString(com.nimons360.app.R.string.name_required)
                return@setOnClickListener
            }
            binding.tilName.error = null
            viewModel.updateName(name)
        }

        observeUpdateState()
    }

    private fun observeUpdateState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.updateNameState.collect { state ->
                    when (state) {
                        UpdateNameState.Idle -> setLoading(false)
                        UpdateNameState.Loading -> setLoading(true)
                        UpdateNameState.Success -> {
                            viewModel.resetUpdateNameState()
                            dismiss()
                        }
                        is UpdateNameState.Error -> {
                            setLoading(false)
                            binding.tilName.error = state.message
                            viewModel.resetUpdateNameState()
                        }
                    }
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnSave.isEnabled = !loading
        binding.btnCancel.isEnabled = !loading
        binding.tilName.isEnabled = !loading
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.expandForLandscape(minHeightRatio = 0.55f)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "EditNameBottomSheet"
    }
}
