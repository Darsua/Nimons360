package com.nimons360.app.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentLoginBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LoginViewModel by viewModels()
    private var isRestoringViewState = true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        isRestoringViewState = true
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUi()
        observeState()
        showIncomingFeedbackIfAny()
        if (savedInstanceState == null) {
            playEntranceMotion()
        }
    }

    private fun showIncomingFeedbackIfAny() {
        val showSignedOutSnackbar = arguments?.getBoolean(ARG_SHOW_SIGNED_OUT_SNACKBAR, false) == true
        if (showSignedOutSnackbar) {
            arguments?.remove(ARG_SHOW_SIGNED_OUT_SNACKBAR)
            Snackbar.make(binding.root, getString(R.string.signed_out_success), Snackbar.LENGTH_SHORT)
                .show()
        }
    }

    private fun setupUi() {
        binding.tilPassword.errorIconDrawable = null

        binding.etEmail.doAfterTextChanged {
            if (!isRestoringViewState) {
                viewModel.clearInlineErrors()
            }
        }
        binding.etPassword.doAfterTextChanged {
            if (!isRestoringViewState) {
                viewModel.clearInlineErrors()
            }
        }

        // "Done" action on password keyboard triggers sign-in
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && binding.btnSignIn.isEnabled) {
                submitLogin()
                true
            } else false
        }

        binding.btnSignIn.setOnClickListener { submitLogin() }
    }

    private fun submitLogin() {
        viewModel.clearInlineErrors()
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        val emailError = getString(R.string.email_required).takeIf { email.isBlank() }
        val passwordError = getString(R.string.password_required).takeIf { password.isBlank() }
        if (emailError != null || passwordError != null) {
            viewModel.setInlineErrors(emailError, passwordError)
            return
        }

        viewModel.login(email, password)
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        LoginUiState.Idle -> setLoading(false)
                        LoginUiState.Loading -> setLoading(true)
                        LoginUiState.Success -> navigateToHome()
                        is LoginUiState.Error -> {
                            setLoading(false)
                            viewModel.setInlineErrors(
                                passwordError = mapAuthError(state.message)
                            )
                            viewModel.resetError()
                        }
                    }
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.emailError.collect { error ->
                        binding.tilEmail.error = error
                    }
                }
                launch {
                    viewModel.passwordError.collect { error ->
                        binding.tilPassword.error = error
                    }
                }
            }
        }
    }

    private fun mapAuthError(message: String): String =
        when {
            message.contains("password", ignoreCase = true) -> message
            message.contains("credential", ignoreCase = true) -> message
            message.contains("401") -> getString(R.string.login_error_invalid_credentials)
            else -> getString(R.string.login_error_invalid_credentials)
        }

    private fun setLoading(loading: Boolean) {
        binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnSignIn.isEnabled = !loading
        binding.tilEmail.isEnabled = !loading
        binding.tilPassword.isEnabled = !loading
    }

    private fun navigateToHome() {
        val handled = (activity as? com.nimons360.app.MainActivity)
            ?.handlePendingDeepLinkAfterLogin() == true
        if (handled) return

        findNavController().navigate(
            R.id.homeFragment,
            bundleOf(ARG_SHOW_SIGNED_IN_SNACKBAR to true),
            navOptions {
                popUpTo(R.id.loginFragment) { inclusive = true }
            }
        )
    }

    private fun playEntranceMotion() {
        val animatedViews = listOf(
            binding.ivLogo,
            binding.tvAppName,
            binding.tvTagline,
            binding.tilEmail,
            binding.tilPassword,
            binding.btnSignIn
        )

        animatedViews.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 18f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(320L)
                .setStartDelay((index * 35).toLong())
                .start()
        }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        isRestoringViewState = false
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SHOW_SIGNED_OUT_SNACKBAR = "showSignedOutSnackbar"
        private const val ARG_SHOW_SIGNED_IN_SNACKBAR = "showSignedInSnackbar"
    }
}
