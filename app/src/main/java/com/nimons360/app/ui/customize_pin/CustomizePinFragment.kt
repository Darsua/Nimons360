package com.nimons360.app.ui.customize_pin

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentCustomizePinBinding
import com.nimons360.app.domain.model.CustomPinCatalog
import com.nimons360.app.domain.model.User
import com.nimons360.app.ui.map.MapPinRenderer
import com.nimons360.app.util.CustomPinDownloadEvent
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class CustomizePinFragment : Fragment() {

    private var _binding: FragmentCustomizePinBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CustomizePinViewModel by viewModels()
    private lateinit var pinAdapter: CustomPinAdapter

    private var latestState = CustomizePinUiState()
    private var defaultPinPreview: Bitmap? = null
    private var loadedAvatarKey: String? = null
    private var avatarTarget: CustomTarget<Bitmap>? = null
    private var loadingCustomPreviewPath: String? = null
    private var customPreviewJob: Job? = null
    private val customPreviewCache = mutableMapOf<String, Bitmap>()
    private var pendingDownloadPinId: String? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pinId = pendingDownloadPinId
        pendingDownloadPinId = null
        if (granted && pinId != null) {
            viewModel.onPinClicked(pinId)
        } else if (_binding != null) {
            Snackbar.make(
                binding.root,
                R.string.custom_pin_notification_permission_required,
                Snackbar.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentCustomizePinBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        pendingDownloadPinId = savedInstanceState?.getString(STATE_PENDING_DOWNLOAD_PIN_ID)
        setupUi()
        observeState()
    }

    private fun setupUi() {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.scrollContent.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            binding.btnBack.translationY = scrollY.toFloat()
        }

        pinAdapter = CustomPinAdapter(::onPinClicked)
        binding.rvPinOptions.layoutManager = GridLayoutManager(
            requireContext(),
            if (resources.configuration.screenWidthDp >= 600) 5 else 3,
        )
        binding.rvPinOptions.adapter = pinAdapter
    }

    private fun onPinClicked(pinId: String) {
        val option = latestState.options.firstOrNull { it.id == pinId } ?: return
        val needsDownload = !option.isDefault && !option.isDownloaded
        val hasNotificationPermission =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED

        if (!needsDownload || hasNotificationPermission) {
            viewModel.onPinClicked(pinId)
            return
        }

        pendingDownloadPinId = pinId
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        latestState = state
                        ensureDefaultPinPreview(state.user)
                        render(state)
                    }
                }
                launch {
                    viewModel.downloadEvents.collect { event ->
                        val message = when (event) {
                            is CustomPinDownloadEvent.Completed -> getString(
                                R.string.custom_pin_downloaded,
                                event.pinName,
                            )
                            is CustomPinDownloadEvent.Failed -> getString(
                                R.string.custom_pin_download_failed,
                                event.pinName,
                            )
                        }
                        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun ensureDefaultPinPreview(user: User?) {
        val avatarKey = "${user?.fullName}|${user?.profileImageUrl}"
        if (loadedAvatarKey == avatarKey) return
        loadedAvatarKey = avatarKey
        avatarTarget?.let { Glide.with(this).clear(it) }
        avatarTarget = null

        val primaryColor = ContextCompat.getColor(requireContext(), R.color.primary)
        defaultPinPreview = MapPinRenderer.createDefaultSelfPin(
            resources = resources,
            color = primaryColor,
            arrowRotationDeg = 0f,
            photo = null,
        )
        render(latestState)

        val photoUrl = user?.profileImageUrl ?: return
        avatarTarget = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(
                resource: Bitmap,
                transition: Transition<in Bitmap>?,
            ) {
                if (loadedAvatarKey != avatarKey || _binding == null) return
                defaultPinPreview = MapPinRenderer.createDefaultSelfPin(
                    resources = resources,
                    color = primaryColor,
                    arrowRotationDeg = 0f,
                    photo = resource,
                )
                render(latestState)
            }

            override fun onLoadCleared(placeholder: Drawable?) = Unit
        }
        Glide.with(this)
            .asBitmap()
            .load(photoUrl)
            .into(avatarTarget!!)
    }

    private fun render(state: CustomizePinUiState) {
        if (_binding == null) return
        pinAdapter.submitItems(state.options, defaultPinPreview)

        val selected = state.options.firstOrNull { it.id == state.selectedPinId }
            ?: state.options.firstOrNull { it.isDefault }
        binding.tvCurrentPinName.text = selected?.name ?: getString(R.string.custom_pin_avatar)

        val preview = when {
            selected == null || selected.isDefault -> defaultPinPreview
            selected.filePath != null -> customPreviewCache[selected.filePath].also { cached ->
                if (cached == null) loadCustomPreview(selected.filePath)
            }
            else -> defaultPinPreview
        }
        binding.ivCurrentPin.setImageBitmap(preview)
    }

    private fun loadCustomPreview(filePath: String) {
        if (loadingCustomPreviewPath == filePath) return
        customPreviewJob?.cancel()
        loadingCustomPreviewPath = filePath
        customPreviewJob = viewLifecycleOwner.lifecycleScope.launch {
            var generatedPreview: Bitmap? = null
            try {
                generatedPreview = withContext(Dispatchers.IO) {
                    val source = BitmapFactory.decodeFile(File(filePath).absolutePath)
                        ?: return@withContext null
                    try {
                        MapPinRenderer.createCustomSelfPin(
                            resources = resources,
                            artwork = source,
                            arrowRotationDeg = 0f, 
                        )
                    } finally {
                        source.recycle()
                    }
                }
                if (loadingCustomPreviewPath != filePath) return@launch
                loadingCustomPreviewPath = null
                generatedPreview?.let { preview ->
                    customPreviewCache[filePath] = preview
                    generatedPreview = null
                }
                render(latestState)
            } finally {
                generatedPreview?.takeIf { !it.isRecycled }?.recycle()
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_PENDING_DOWNLOAD_PIN_ID, pendingDownloadPinId)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        avatarTarget?.let { Glide.with(this).clear(it) }
        avatarTarget = null
        customPreviewJob?.cancel()
        customPreviewJob = null
        loadingCustomPreviewPath = null
        binding.rvPinOptions.adapter = null
        defaultPinPreview?.takeIf { !it.isRecycled }?.recycle()
        defaultPinPreview = null
        customPreviewCache.values.forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        customPreviewCache.clear()
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val STATE_PENDING_DOWNLOAD_PIN_ID = "pendingDownloadPinId"
    }
}
