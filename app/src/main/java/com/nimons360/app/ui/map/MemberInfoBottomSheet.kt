package com.nimons360.app.ui.map

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import androidx.core.view.isVisible
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetMemberInfoBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MemberInfoBottomSheet : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "MemberInfoBottomSheet"
    }

    private var _binding: BottomSheetMemberInfoBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels(ownerProducer = { requireParentFragment() })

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
        viewModel.selectedPresence.value?.let { bind(it) } ?: dismiss()
    }

    private fun bind(presence: MemberPresence) {
        val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
        val avatarColor = presence.fullName.toAvatarColor()

        binding.tvAvatar.text = initial.toString()
        binding.tvAvatar.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(avatarColor)
        }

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
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
