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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUi()
        observeState()
        showIncomingFeedbackIfAny()
        restoreInlineErrors(savedInstanceState)
        if (savedInstanceState == null) {
            playEntranceMotion()
        }
    }

    private fun restoreInlineErrors(savedInstanceState: Bundle?) {
        binding.tilEmail.error = savedInstanceState?.getString(STATE_EMAIL_ERROR)
        binding.tilPassword.error = savedInstanceState?.getString(STATE_PASSWORD_ERROR)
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
            clearInlineErrors()
        }
        binding.etPassword.doAfterTextChanged {
            clearInlineErrors()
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
        clearInlineErrors()
        val email = binding.etEmail.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        var hasError = false
        if (email.isBlank()) {
            binding.tilEmail.error = getString(R.string.email_required)
            hasError = true
        }
        if (password.isBlank()) {
            binding.tilPassword.error = getString(R.string.password_required)
            hasError = true
        }
        if (hasError) return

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
                            showInlineAuthError(state.message)
                            viewModel.resetError()
                        }
                    }
                }
            }
        }
    }

    private fun showInlineAuthError(message: String) {
        val displayMessage = when {
            message.contains("password", ignoreCase = true) -> message
            message.contains("credential", ignoreCase = true) -> message
            message.contains("401") -> getString(R.string.login_error_invalid_credentials)
            else -> getString(R.string.login_error_invalid_credentials)
        }

        binding.tilEmail.error = null
        binding.tilPassword.error = displayMessage
    }

    private fun clearInlineErrors() {
        binding.tilEmail.error = null
        binding.tilPassword.error = null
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_EMAIL_ERROR, binding.tilEmail.error?.toString())
        outState.putString(STATE_PASSWORD_ERROR, binding.tilPassword.error?.toString())
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_SHOW_SIGNED_OUT_SNACKBAR = "showSignedOutSnackbar"
        private const val ARG_SHOW_SIGNED_IN_SNACKBAR = "showSignedInSnackbar"
        private const val STATE_EMAIL_ERROR = "loginEmailError"
        private const val STATE_PASSWORD_ERROR = "loginPasswordError"
    }
}
