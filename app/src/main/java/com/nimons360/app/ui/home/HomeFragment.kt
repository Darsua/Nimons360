package com.nimons360.app.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.databinding.FragmentHomeBinding
import com.nimons360.app.ui.home.adapter.DiscoverFamiliesAdapter
import com.nimons360.app.ui.home.adapter.MyFamiliesAdapter
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // No-op: notification permission denial doesn't block home usage.
    }

    private val myFamiliesAdapter = MyFamiliesAdapter { family ->
        navigateToFamilyDetail(family.id, family.name)
    }
    private val discoverAdapter = DiscoverFamiliesAdapter { family ->
        navigateToFamilyDetail(family.id, family.name)
    }

    private val refreshOverlayZ by lazy { 24f * resources.displayMetrics.density }
    private var pullStartY = 0f
    private var isPullOverlayActive = false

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
        setupViewAllNavigation()
        setupRecyclerViews()
        setupSwipeRefresh()
        setupTopBrandCardBehavior()
        observeHomeState()
        showIncomingFeedbackIfAny()
        playEntranceMotion()
        maybeRequestNotificationPermission()
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun showIncomingFeedbackIfAny() {
        val showSignedInSnackbar = arguments?.getBoolean(ARG_SHOW_SIGNED_IN_SNACKBAR, false) == true
        if (showSignedInSnackbar) {
            arguments?.remove(ARG_SHOW_SIGNED_IN_SNACKBAR)
            Snackbar.make(binding.root, getString(R.string.signed_in_success), Snackbar.LENGTH_SHORT)
                .show()
        }
    }

    private fun setupViewAllNavigation() {
        binding.tvViewAll.setOnClickListener {
            findNavController().navigate(
                R.id.familiesFragment,
                bundleOf(ARG_INITIAL_FILTER to FILTER_MY_FAMILIES)
            )
        }
    }

    private fun setupTopBrandCardBehavior() {
        binding.cardTopBrand.elevation = 1f * resources.displayMetrics.density
        binding.cardTopBrand.translationZ = 0f
        binding.cardTopBrand.bringToFront()
    }

    private fun updateRefreshLayer(isRefreshing: Boolean) {
        if (isRefreshing) {
            binding.swipeRefresh.translationZ = refreshOverlayZ
            binding.swipeRefresh.bringToFront()
            binding.cardTopBrand.translationZ = -1f
        } else {
            binding.swipeRefresh.translationZ = 0f
            binding.cardTopBrand.translationZ = 0f
            binding.cardTopBrand.bringToFront()
        }
    }

    private fun setupAvatar() {
        binding.avatarContainer.setOnClickListener {
            val extras = FragmentNavigatorExtras(
                binding.avatarContainer to getString(R.string.profile_shared_element)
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

                        if (!user.profileImageUrl.isNullOrBlank()) {
                            Glide.with(this@HomeFragment)
                                .load(user.profileImageUrl)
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
                            binding.ivAvatarPhoto.isVisible = false
                            binding.tvAvatar.isVisible = true
                        }
                    }
                }
            }
        }
    }

    private fun setupRecyclerViews() {
        binding.rvMyFamilies.adapter = myFamiliesAdapter
        binding.rvMyFamilies.itemAnimator = null
        binding.rvDiscoverFamilies.adapter = discoverAdapter
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(requireContext(), R.color.primary)
        )

        binding.scrollContent.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pullStartY = event.y
                }

                MotionEvent.ACTION_MOVE -> {
                    val dragDeltaY = event.y - pullStartY
                    val pullingDown = dragDeltaY > 6f
                    val atTop = !binding.scrollContent.canScrollVertically(-1)
                    if (!binding.swipeRefresh.isRefreshing && pullingDown && atTop && !isPullOverlayActive) {
                        isPullOverlayActive = true
                        updateRefreshLayer(true)
                    } else if (
                        !binding.swipeRefresh.isRefreshing &&
                        isPullOverlayActive &&
                        (!pullingDown || !atTop)
                    ) {
                        // restore normal z-order as soon as we are not doing a valid pull-to-refresh gesture.
                        isPullOverlayActive = false
                        updateRefreshLayer(false)
                    }
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    if (!binding.swipeRefresh.isRefreshing && isPullOverlayActive) {
                        isPullOverlayActive = false
                        updateRefreshLayer(false)
                    }
                }
            }
            false
        }

        binding.swipeRefresh.setOnRefreshListener {
            isPullOverlayActive = false
            updateRefreshLayer(true)
            viewModel.refresh()
        }
    }

    private fun playEntranceMotion() {
        binding.root.alpha = 0f
        binding.root.translationY = 18f
        binding.root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(320L)
            .start()
    }

    private fun observeHomeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.homeUiState.collect { state ->
                    when (state) {
                        is HomeUiState.Loading -> showLoading()
                        is HomeUiState.Success -> showContent(state)
                        is HomeUiState.Error -> showError(state.message)
                    }
                }
            }
        }
    }

    private fun showLoading() {
        isPullOverlayActive = false
        binding.swipeRefresh.isRefreshing = true
        updateRefreshLayer(true)
    }

    private fun showContent(state: HomeUiState.Success) {
        isPullOverlayActive = false
        binding.swipeRefresh.isRefreshing = false
        updateRefreshLayer(false)

        myFamiliesAdapter.submitList(state.myFamilies)
        discoverAdapter.submitList(state.discoverFamilies)

        binding.rvMyFamilies.visibility = if (state.myFamilies.isEmpty()) View.GONE else View.VISIBLE
        binding.tvEmptyMyFamilies.visibility = if (state.myFamilies.isEmpty()) View.VISIBLE else View.GONE

        binding.rvDiscoverFamilies.visibility = if (state.discoverFamilies.isEmpty()) View.GONE else View.VISIBLE
        binding.tvEmptyDiscover.visibility = if (state.discoverFamilies.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showError(message: String) {
        isPullOverlayActive = false
        binding.swipeRefresh.isRefreshing = false
        updateRefreshLayer(false)
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .setAction(R.string.retry) { viewModel.refresh() }
            .show()
    }

    private fun navigateToFamilyDetail(familyId: Int, familyName: String) {
        val action = HomeFragmentDirections.actionHomeFragmentToFamilyDetailFragment(
            familyId = familyId,
            familyName = familyName
        )
        findNavController().navigate(action)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_INITIAL_FILTER = "initialFilter"
        private const val FILTER_MY_FAMILIES = "my_families"
        private const val ARG_SHOW_SIGNED_IN_SNACKBAR = "showSignedInSnackbar"
    }
}
