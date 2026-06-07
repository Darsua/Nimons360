package com.nimons360.app.ui.map

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetMemberInfoBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.util.expandForLandscape
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import java.util.Calendar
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
    private var boundChipsUserId: Int? = null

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
        binding.btnCloseSheet.setOnClickListener { dismiss() }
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
        bindSharedFamilies(presence)

        binding.tvName.text = presence.fullName
        binding.tvMeTag.isVisible = presence.isSelf
        binding.tvEmail.text = presence.email
        binding.tvLocation.text = getString(
            R.string.map_location_coords,
            presence.latitude,
            presence.longitude,
        )

        val chargingLabel = if (presence.isCharging) getString(R.string.map_charging)
                            else getString(R.string.map_not_charging)
        binding.tvBattery.text = getString(R.string.map_battery_level, presence.batteryLevel, chargingLabel)

        binding.tvInternet.text = when (presence.internetStatus) {
            "wifi" -> getString(R.string.map_wifi)
            else -> getString(R.string.map_mobile_data)
        }

        binding.groupGreetingSection.isVisible = !presence.isSelf

        if (!presence.isSelf) {
            val g = currentGreeting()
            binding.tvGreetingEmoji.text = g.emoji
            binding.tvGreetingPeriodTime.text = "${g.period} · ${g.timeLabel}"
            binding.tvGreetingText.text = g.greeting

            binding.cardQuickGreeting.setOnClickListener {
                sendGreeting(presence, currentGreeting().greeting)
            }
            binding.btnSendCustom.setOnClickListener {
                val msg = binding.etCustomMessage.text?.toString()?.trim().orEmpty()
                if (msg.isNotBlank()) sendGreeting(presence, msg)
            }
        }
    }

    private fun bindSharedFamilies(presence: MemberPresence) {
        if (presence.userId == boundChipsUserId) return
        boundChipsUserId = presence.userId

        val shared = viewModel.myFamilies.value.filter { family ->
            family.memberAvatars.any { it.id == presence.userId }
        }

        binding.chipGroupSharedFamilies.removeAllViews()

        if (shared.isEmpty() || presence.isSelf) {
            binding.hsvSharedFamilies.isVisible = false
            return
        }

        binding.hsvSharedFamilies.isVisible = true
        val density = resources.displayMetrics.density
        shared.forEach { family ->
            val chip = Chip(requireContext()).apply {
                text = family.name
                isClickable = false
                isCheckable = false
                setEnsureMinTouchTargetSize(false)
                chipStrokeWidth = density
                chipStrokeColor = ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.outline_variant),
                )
                chipBackgroundColor = ColorStateList.valueOf(Color.TRANSPARENT)
                setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
                textSize = 12f
            }
            binding.chipGroupSharedFamilies.addView(chip)
        }
    }

    private data class GreetingData(
        val emoji: String,
        val period: String,
        val timeLabel: String,
        val greeting: String,
    )

    private fun currentGreeting(): GreetingData {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val amPm = if (hour < 12) "AM" else "PM"
        val hour12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val timeStr = "%d:%02d %s".format(hour12, minute, amPm)
        return when (hour) {
            in 0..11 -> GreetingData("🌅", "MORNING", timeStr, "Good Morning!")
            in 12..17 -> GreetingData("☀️", "AFTERNOON", timeStr, "Good Afternoon!")
            else -> GreetingData("🌙", "NIGHT", timeStr, "Good Night!")
        }
    }

    private fun sendGreeting(presence: MemberPresence, message: String) {
        val familyId = viewModel.selectedFamilyId.value
            ?: viewModel.myFamilies.value.firstOrNull { family ->
                family.memberAvatars.any { it.id == presence.userId }
            }?.id

        if (familyId == null) {
            Snackbar.make(
                binding.root,
                "Cannot find a shared family with this member",
                Snackbar.LENGTH_SHORT,
            ).show()
            return
        }

        viewModel.sendGreeting(familyId, presence.userId, message)
        dismiss()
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
        boundChipsUserId = null
        _binding = null
    }
}
