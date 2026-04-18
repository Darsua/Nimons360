package com.nimons360.app.ui.profile

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialContainerTransform
import com.nimons360.app.BuildConfig
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentProfileBinding
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val surfaceColor = MaterialColors.getColor(
            requireContext(),
            com.google.android.material.R.attr.colorSurface,
            Color.WHITE
        )
        sharedElementEnterTransition = MaterialContainerTransform().apply {
            drawingViewId = R.id.nav_host_fragment
            duration = 320L
            scrimColor = Color.TRANSPARENT
            setAllContainerColors(surfaceColor)
        }
        sharedElementReturnTransition = MaterialContainerTransform().apply {
            drawingViewId = R.id.nav_host_fragment
            duration = 280L
            scrimColor = Color.TRANSPARENT
            setAllContainerColors(surfaceColor)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUi()
        observeState()
    }

    private fun setupUi() {
        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.scrollContent.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            binding.btnBack.translationY = scrollY.toFloat()
        }

        binding.btnEditName.setOnClickListener {
            EditNameBottomSheet().show(childFragmentManager, EditNameBottomSheet.TAG)
        }

        binding.tvSignOut.setOnClickListener {
            val dialogView = layoutInflater.inflate(R.layout.dialog_sign_out_confirm, null)
            val dialog = MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .create()

            dialog.setOnShowListener {
                (dialogView.parent as? View)?.setPadding(0, 0, 0, 0)
            }

            dialogView.findViewById<MaterialButton>(R.id.btn_cancel_sign_out).setOnClickListener {
                dialog.dismiss()
            }
            dialogView.findViewById<MaterialButton>(R.id.btn_confirm_sign_out).setOnClickListener {
                dialog.dismiss()
                viewModel.signOut()
            }

            dialog.show()
        }

        binding.tvVersion.text = getString(R.string.app_version, BuildConfig.VERSION_NAME)
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        when (state) {
                            ProfileUiState.Loading -> showLoading()
                            is ProfileUiState.Success -> showProfile(state.user)
                            is ProfileUiState.Error -> showError(state.message)
                        }
                    }
                }
                launch {
                    viewModel.signedOut.collect { navigateToLogin() }
                }
            }
        }
    }

    private fun showLoading() {
        binding.progressBar.visibility = View.VISIBLE
        binding.contentGroup.visibility = View.INVISIBLE
    }

    private fun showProfile(user: User) {
        binding.progressBar.visibility = View.GONE
        binding.contentGroup.visibility = View.VISIBLE

        // Derive avatar background colour from name hash
        val avatarDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(user.fullName.toAvatarColor())
        }
        binding.tvAvatar.background = avatarDrawable
        binding.tvAvatar.text = user.fullName
            .firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        binding.tvName.text = user.fullName
        binding.tvEmail.text = user.email
    }

    private fun showError(message: String) {
        binding.progressBar.visibility = View.GONE
        binding.contentGroup.visibility = View.VISIBLE
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .setAction(R.string.retry) { viewModel.loadProfile() }
            .show()
    }

    private fun navigateToLogin() {
        findNavController().navigate(
            R.id.loginFragment,
            bundleOf(ARG_SHOW_SIGNED_OUT_SNACKBAR to true),
            navOptions {
                popUpTo(findNavController().graph.id) { inclusive = true }
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SHOW_SIGNED_OUT_SNACKBAR = "showSignedOutSnackbar"
    }
}
