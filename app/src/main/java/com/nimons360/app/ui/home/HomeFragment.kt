package com.nimons360.app.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentHomeBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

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
        binding.ivAvatar.setOnClickListener {
            val extras = FragmentNavigatorExtras(
                binding.ivAvatar to getString(R.string.profile_shared_element)
            )
            findNavController().navigate(R.id.profileFragment, null, null, extras)
        }
        // TODO 3: wire up HomeViewModel, My Families & Discover lists
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
