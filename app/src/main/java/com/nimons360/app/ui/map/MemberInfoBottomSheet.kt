package com.nimons360.app.ui.map

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetMemberInfoBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.util.expandForLandscape
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MemberInfoBottomSheet : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "MemberInfoBottomSheet"
    }

    private var _binding: BottomSheetMemberInfoBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels(ownerProducer = { requireParentFragment() })
    private var boundAvatarKey: Pair<String, String?>? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = BottomSheetMemberInfoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (viewModel.selectedPresence.value == null) {
            dismiss()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.selectedPresence.collect { presence ->
                    presence?.let(::bind)
                }
            }
        }
    }

    private fun bind(presence: MemberPresence) {
        bindAvatar(presence)

        binding.tvName.text = presence.fullName
        binding.tvMeTag.isVisible = presence.isSelf
        binding.tvEmail.text = presence.email
        binding.tvLocation.text = getString(
            R.string.map_location_coords,
            presence.latitude,
            presence.longitude,
        )

        val chargingLabel = if (presence.isCharging) {
            getString(R.string.map_charging)
        } else {
            getString(R.string.map_not_charging)
        }
        binding.tvBattery.text = getString(R.string.map_battery_level, presence.batteryLevel, chargingLabel)

        binding.tvInternet.text = when (presence.internetStatus) {
            "wifi" -> getString(R.string.map_wifi)
            else -> getString(R.string.map_mobile_data)
        }

        binding.btnSendGreeting.isVisible = !presence.isSelf
        binding.btnSendGreeting.setOnClickListener {
            val familyId = viewModel.selectedFamilyId.value
                ?: viewModel.myFamilies.value.firstOrNull { family ->
                    family.memberAvatars.any { it.name == presence.fullName }
                }?.id

            if (familyId != null) {
                SendNotificationBottomSheetFragment.newGreetingInstance(
                    familyId = familyId,
                    targetUserId = presence.userId,
                ).show(parentFragmentManager, SendNotificationBottomSheetFragment.TAG)
            } else {
                com.google.android.material.snackbar.Snackbar.make(
                    binding.root,
                    "Cannot find a shared family with this member",
                    com.google.android.material.snackbar.Snackbar.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun bindAvatar(presence: MemberPresence) {
        val avatarKey = presence.fullName to presence.profileImageUrl
        if (avatarKey == boundAvatarKey) return
        boundAvatarKey = avatarKey

        val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
        val avatarColor = presence.fullName.toAvatarColor()

        binding.tvAvatar.text = initial.toString()
        binding.tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(avatarColor)
        }

        if (!presence.profileImageUrl.isNullOrBlank()) {
            binding.ivAvatarPhoto.isVisible = false
            binding.tvAvatar.isVisible = true
            Glide.with(this)
                .load(presence.profileImageUrl)
                .circleCrop()
                .transition(DrawableTransitionOptions.withCrossFade(150))
                .listener(object : com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable> {
                    override fun onResourceReady(
                        resource: android.graphics.drawable.Drawable,
                        model: Any, target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>?,
                        dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean,
                    ): Boolean {
                        binding.ivAvatarPhoto.isVisible = true
                        binding.tvAvatar.isVisible = false
                        return false
                    }
                    override fun onLoadFailed(
                        e: com.bumptech.glide.load.engine.GlideException?, model: Any?,
                        target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>,
                        isFirstResource: Boolean,
                    ): Boolean {
                        binding.ivAvatarPhoto.isVisible = false
                        binding.tvAvatar.isVisible = true
                        return false
                    }
                })
                .into(binding.ivAvatarPhoto)
        } else {
            Glide.with(this).clear(binding.ivAvatarPhoto)
            binding.ivAvatarPhoto.isVisible = false
            binding.tvAvatar.isVisible = true
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.expandForLandscape()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        boundAvatarKey = null
        _binding = null
    }
}
