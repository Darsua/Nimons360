package com.nimons360.app.ui.create_family

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentCreateFamilyBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class CreateFamilyFragment : Fragment() {

    private var _binding: FragmentCreateFamilyBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CreateFamilyViewModel by viewModels()
    private lateinit var iconAdapter: CreateFamilyIconsAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCreateFamilyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUi()
        observeState()
        if (savedInstanceState == null) {
            playEntranceMotion()
        }
    }

    private fun setupUi() {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.scrollContent.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            binding.btnBack.translationY = scrollY.toFloat()
        }

        iconAdapter = CreateFamilyIconsAdapter(onIconClick = viewModel::onIconSelected)
        binding.rvIconOptions.layoutManager = GridLayoutManager(requireContext(), 4)
        binding.rvIconOptions.adapter = iconAdapter
        iconAdapter.submitIcons(viewModel.iconOptions)

        val restoredFamilyName = viewModel.uiState.value.familyName
        if (binding.etFamilyName.text?.toString() != restoredFamilyName) {
            binding.etFamilyName.setText(restoredFamilyName)
            binding.etFamilyName.setSelection(restoredFamilyName.length)
        }
        binding.etFamilyName.doAfterTextChanged {
            viewModel.onFamilyNameChanged(it?.toString().orEmpty())
        }

        binding.tvCodeInfo.text = getString(R.string.family_code_auto_generated)
        binding.btnCreateFamily.setOnClickListener { viewModel.createFamily() }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        binding.tilFamilyName.error = state.nameError

                        binding.tvNameCounter.text = getString(
                            R.string.family_name_counter,
                            state.familyName.length,
                            MAX_FAMILY_NAME_LENGTH,
                        )

                        binding.btnCreateFamily.isEnabled = !state.isSubmitting
                        binding.progressBar.visibility = if (state.isSubmitting) View.VISIBLE else View.GONE

                        if (state.formError.isNullOrBlank()) {
                            binding.tvFormError.visibility = View.GONE
                            binding.tvFormError.text = ""
                        } else {
                            binding.tvFormError.visibility = View.VISIBLE
                            binding.tvFormError.text = state.formError
                        }

                        Glide.with(binding.ivSelectedIcon)
                            .load(state.selectedIconUrl)
                            .placeholder(R.drawable.ic_people)
                            .error(R.drawable.ic_people)
                            .into(binding.ivSelectedIcon)

                        iconAdapter.setSelectedIcon(state.selectedIconUrl)
                    }
                }

                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is CreateFamilyEvent.NavigateToFamilyDetail -> {
                                navigateToFamilyDetail(event.familyId, event.familyName)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun playEntranceMotion() {
        binding.cardForm.alpha = 0f
        binding.cardForm.translationY = 18f
        binding.cardForm.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(260L)
            .start()
    }

    private fun navigateToFamilyDetail(familyId: Int, familyName: String) {
        findNavController().navigate(
            R.id.familyDetailFragment,
            bundleOf(
                "familyId" to familyId,
                "familyName" to familyName,
                "showCreatedSnackbar" to true
            ),
            navOptions {
                popUpTo(R.id.createFamilyFragment) { inclusive = true }
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val MAX_FAMILY_NAME_LENGTH = 40
    }
}
