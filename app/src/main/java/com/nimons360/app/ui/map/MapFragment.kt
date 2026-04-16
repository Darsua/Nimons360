package com.nimons360.app.ui.map

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.material.chip.Chip
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentMapBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        renderPreviewChips()
        alignRecenterFabWithBottomNav()
        // TODO 6: GPS permission, osmdroid setup, WebSocket, member markers
    }

    private fun alignRecenterFabWithBottomNav() {
        val bottomNav = activity?.findViewById<View>(R.id.bottom_navigation) ?: return
        bottomNav.post {
            if (!isAdded) return@post
            val params = binding.fabRecenter.layoutParams as ViewGroup.MarginLayoutParams
            val offset = (12 * resources.displayMetrics.density).toInt()
            val navBottomMargin =
                (bottomNav.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            params.bottomMargin = bottomNav.height + navBottomMargin + offset
            binding.fabRecenter.layoutParams = params
        }
    }

    private fun renderPreviewChips() {
        if (binding.chipGroupFamilies.childCount > 0) return

        val chips = listOf(
            getString(R.string.all_families),
            "Maulana Family",
            "Study Group",
            "Campus Family"
        )

        chips.forEachIndexed { index, label ->
            binding.chipGroupFamilies.addView(Chip(requireContext()).apply {
                text = label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = index == 0
                chipStrokeWidth = 0f
                setEnsureMinTouchTargetSize(false)
                setTextColor(resources.getColor(R.color.on_surface, null))
                setChipBackgroundColorResource(R.color.surface_container_low)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        setTextColor(resources.getColor(R.color.on_primary, null))
                        setChipBackgroundColorResource(R.color.primary)
                    } else {
                        setTextColor(resources.getColor(R.color.on_surface, null))
                        setChipBackgroundColorResource(R.color.surface_container_low)
                    }
                }
            })
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
