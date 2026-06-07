package com.nimons360.app.ui.profile

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.transition.MaterialContainerTransform
import com.nimons360.app.BuildConfig
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentProfileBinding
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.expandForLandscape
import com.nimons360.app.util.toAvatarColor
import com.yalantis.ucrop.UCrop
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File

@AndroidEntryPoint
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels()

    private var isLocationSwitchProgrammatic = false
    private var isNotificationSwitchProgrammatic = false
    private var cameraImageUri: Uri? = null

    // Gallery picker
    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { launchCrop(it) } }

    // Camera capture
    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success -> if (success) cameraImageUri?.let { launchCrop(it) } }

    // UCrop result
    private val uCropLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.let { UCrop.getOutput(it) }?.let { uri ->
                viewModel.uploadPhoto(uri)
            }
        }
    }

    // Camera permission
    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else Snackbar.make(binding.root, R.string.profile_camera_permission_rationale, Snackbar.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraImageUri = savedInstanceState
            ?.getString(STATE_CAMERA_IMAGE_URI)
            ?.let(Uri::parse)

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
            val translation = scrollY.toFloat()
            binding.btnBack.translationY = translation
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                binding.tvHeader.translationY = translation
                binding.tvProfileCaption.translationY = translation
                binding.flAvatarContainer.translationY = translation
            }
        }

        binding.flAvatarContainer.setOnClickListener { showSourceChooser() }

        binding.tvAnalytics.setOnClickListener {
            findNavController().navigate(R.id.analyticsFragment)
        }

        binding.btnEditName.setOnClickListener {
            EditNameBottomSheet().show(childFragmentManager, EditNameBottomSheet.TAG)
        }

        binding.cardPersonalization.setOnClickListener {
            findNavController().navigate(R.id.customizePinFragment)
        }

        binding.switchLocationSharing.setOnCheckedChangeListener { _, isChecked ->
            if (!isLocationSwitchProgrammatic) viewModel.setLocationSharingEnabled(isChecked)
        }

        binding.switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            if (!isNotificationSwitchProgrammatic) viewModel.setNotificationsEnabled(isChecked)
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
                    viewModel.photoUploadState.collect { state ->
                        when (state) {
                            PhotoUploadState.Loading -> {
                                binding.flAvatarUploadOverlay.isVisible = true
                                binding.ivAvatarEditBadge.isVisible = false
                            }
                            is PhotoUploadState.Error -> {
                                binding.flAvatarUploadOverlay.isVisible = false
                                binding.ivAvatarEditBadge.isVisible = true
                                Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG).show()
                                viewModel.resetPhotoUploadState()
                            }
                            PhotoUploadState.Idle -> {
                                binding.flAvatarUploadOverlay.isVisible = false
                                binding.ivAvatarEditBadge.isVisible = true
                            }
                        }
                    }
                }
                launch {
                    viewModel.isLocationSharingEnabled.collect { enabled ->
                        isLocationSwitchProgrammatic = true
                        binding.switchLocationSharing.isChecked = enabled
                        isLocationSwitchProgrammatic = false
                    }
                }
                launch {
                    viewModel.isNotificationsEnabled.collect { enabled ->
                        isNotificationSwitchProgrammatic = true
                        binding.switchNotifications.isChecked = enabled
                        isNotificationSwitchProgrammatic = false
                    }
                }
                launch {
                    viewModel.signedOut.collect { navigateToLogin() }
                }
            }
        }
    }

    private fun showSourceChooser() {
        val sheet = BottomSheetDialog(requireContext())
        val view = layoutInflater.inflate(R.layout.bottom_sheet_photo_source, null)
        view.findViewById<View>(R.id.btn_gallery).setOnClickListener {
            sheet.dismiss()
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        view.findViewById<View>(R.id.btn_camera).setOnClickListener {
            sheet.dismiss()
            checkCameraAndLaunch()
        }
        sheet.setContentView(view)
        sheet.show()
        sheet.expandForLandscape(minHeightRatio = 0.55f)
    }

    private fun checkCameraAndLaunch() {
        when {
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED -> launchCamera()
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ->
                Snackbar.make(binding.root, R.string.profile_camera_permission_rationale, Snackbar.LENGTH_LONG)
                    .setAction(R.string.retry) { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                    .show()
            else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val file = File(requireContext().cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.provider", file)
        cameraImageUri = uri
        cameraLauncher.launch(uri)
    }

    private fun launchCrop(sourceUri: Uri) {
        val destFile = File(requireContext().cacheDir, "avatar_${System.currentTimeMillis()}.jpg")
        val primary = ContextCompat.getColor(requireContext(), R.color.primary)
        val uCropIntent = UCrop.of(sourceUri, Uri.fromFile(destFile))
            .withAspectRatio(1f, 1f)
            .withMaxResultSize(400, 400)
            .withOptions(UCrop.Options().apply {
                setCircleDimmedLayer(true)
                setCompressionQuality(85)
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setToolbarColor(primary)
                setToolbarWidgetColor(android.graphics.Color.WHITE)
                setActiveControlsWidgetColor(ContextCompat.getColor(requireContext(), R.color.secondary_container))
                setToolbarTitle(getString(R.string.edit_profile))
                setFreeStyleCropEnabled(false)
            })
            .getIntent(requireContext())
        uCropLauncher.launch(uCropIntent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_CAMERA_IMAGE_URI, cameraImageUri?.toString())
        super.onSaveInstanceState(outState)
    }

    private fun showLoading() {
        binding.progressBar.visibility = View.VISIBLE
        binding.contentGroup.visibility = View.INVISIBLE
    }

    private fun showProfile(user: User) {
        binding.progressBar.visibility = View.GONE
        binding.contentGroup.visibility = View.VISIBLE

        val avatarDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(user.fullName.toAvatarColor())
        }
        binding.tvAvatar.background = avatarDrawable
        binding.tvAvatar.text = user.fullName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

        if (!user.profileImageUrl.isNullOrBlank()) {
            Glide.with(this)
                .load(user.profileImageUrl)
                .circleCrop()
                .transition(DrawableTransitionOptions.withCrossFade(150))
                .listener(glideShowPhotoListener())
                .into(binding.ivAvatarPhoto)
        } else {
            binding.ivAvatarPhoto.isVisible = false
            binding.tvAvatar.isVisible = true
        }

        binding.tvName.text = user.fullName
        binding.tvEmail.text = user.email
    }

    private fun glideShowPhotoListener() =
        object : com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable> {
            override fun onResourceReady(
                resource: android.graphics.drawable.Drawable,
                model: Any,
                target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>?,
                dataSource: com.bumptech.glide.load.DataSource,
                isFirstResource: Boolean,
            ): Boolean {
                binding.ivAvatarPhoto.isVisible = true
                binding.tvAvatar.isVisible = false
                return false
            }

            override fun onLoadFailed(
                e: com.bumptech.glide.load.engine.GlideException?,
                model: Any?,
                target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>,
                isFirstResource: Boolean,
            ): Boolean {
                binding.ivAvatarPhoto.isVisible = false
                binding.tvAvatar.isVisible = true
                return false
            }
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
        private const val STATE_CAMERA_IMAGE_URI = "profileCameraImageUri"
    }
}
