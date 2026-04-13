package com.nimons360.app.ui.home

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentHomeBinding
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupAvatar()
        // TODO 3: wire up My Families and Discover lists
    }

    private fun setupAvatar() {
        binding.tvAvatar.setOnClickListener {
            val extras = FragmentNavigatorExtras(
                binding.tvAvatar to getString(R.string.profile_shared_element)
            )
            findNavController().navigate(R.id.profileFragment, null, null, extras)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.currentUser.collect { user ->
                    if (user != null) {
                        binding.tvAvatar.background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(user.fullName.toAvatarColor())
                        }
                        binding.tvAvatar.text =
                            user.fullName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
