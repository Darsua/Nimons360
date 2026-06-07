package com.nimons360.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.navOptions
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nimons360.app.databinding.ActivityMainBinding
import com.nimons360.app.data.local.TokenManager
import com.nimons360.app.service.LocationForegroundService
import com.nimons360.app.util.NetworkObserver
import com.nimons360.app.util.NetworkStatus
import com.nimons360.app.util.LivePresenceManager
import com.nimons360.app.util.PreferencesManager
import com.nimons360.app.util.SessionEvent
import com.nimons360.app.util.SessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var networkObserver: NetworkObserver
    @Inject lateinit var tokenManager: TokenManager
    @Inject lateinit var preferencesManager: PreferencesManager
    @Inject lateinit var livePresenceManager: LivePresenceManager
    private var lastBackPressedAtMs: Long = 0L
    private var networkDialog: androidx.appcompat.app.AlertDialog? = null
    private var pendingFamilyDeepLink: FamilyDeepLink? = null
    private var currentDestinationId: Int? = null
    private var isKeyboardVisible = false
    private var isBottomChromeSuppressed = false
    private val usesNavigationRail: Boolean
        get() = resources.configuration.screenWidthDp >= NAVIGATION_RAIL_MIN_WIDTH_DP

    // Destinations where all chrome (bottom nav + FAB) is hidden
    private val noNavDestinations = setOf(
        R.id.loginFragment,
        R.id.profileFragment,
        R.id.customizePinFragment,
        R.id.createFamilyFragment,
        R.id.familyDetailFragment,
        R.id.viewerFragment,
        R.id.broadcastFragment,
        R.id.analyticsFragment
    )

    private val noCreateFabDestinations = noNavDestinations + R.id.mapFragment

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialDeepLink = parseFamilyDeepLink(intent)
        if (initialDeepLink != null) {
            pendingFamilyDeepLink = initialDeepLink
            sanitizeIntentForNavHost()
        }
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            val keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (isKeyboardVisible != keyboardVisible) {
                isKeyboardVisible = keyboardVisible
                updateBottomChromeVisibility()
            }
            insets
        }

        setupNavigation(savedInstanceState == null)
        setupBackNavigationBehavior()
        observeSessionEvents()
        observeNetworkStatus()
        observeLocationSharing()
    }

    private fun setupBackNavigationBehavior() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (navController.currentDestination?.id) {
                    R.id.mapFragment,
                    R.id.familiesFragment -> {
                        navController.navigate(
                            R.id.homeFragment,
                            null,
                            navOptions {
                                launchSingleTop = true
                                popUpTo(R.id.homeFragment) { inclusive = false }
                            }
                        )
                    }

                    R.id.homeFragment -> {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastBackPressedAtMs <= BACK_PRESS_EXIT_WINDOW_MS) {
                            finish()
                        } else {
                            lastBackPressedAtMs = nowMs
                            Snackbar.make(
                                binding.root,
                                R.string.tap_again_to_exit,
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                    }

                    else -> {
                        if (!navController.navigateUp()) {
                            finish()
                        }
                    }
                }
            }
        })
    }

    private fun setupNavigation(isFirstStart: Boolean) {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)
        binding.navigationRail.setupWithNavController(navController)

        binding.fabCreateFamily.setOnClickListener {
            if (navController.currentDestination?.id == R.id.createFamilyFragment) return@setOnClickListener
            if (!binding.fabCreateFamily.isEnabled) return@setOnClickListener

            navController.navigate(
                R.id.createFamilyFragment,
                null,
                navOptions { launchSingleTop = true }
            )
        }

        positionCreateFamilyFab()
        binding.bottomNavigation.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (!usesNavigationRail) {
                positionCreateFamilyFab()
            }
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            syncLocationTrackingForSession(destination.id)
            currentDestinationId = destination.id
            binding.fabCreateFamily.isEnabled = destination.id != R.id.createFamilyFragment
            updateBottomChromeVisibility()
        }

        if (isFirstStart) {
            val deepLink = pendingFamilyDeepLink ?: parseFamilyDeepLink(intent)
            if (deepLink != null) {
                if (tokenManager.hasToken()) {
                    pendingFamilyDeepLink = null
                    navigateToFamilyDeepLink(deepLink, clearLogin = true)
                } else {
                    pendingFamilyDeepLink = deepLink
                }
            } else if (tokenManager.hasToken()) {
                navController.navigate(
                    R.id.homeFragment,
                    null,
                    navOptions {
                        popUpTo(R.id.loginFragment) { inclusive = true }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val deepLink = parseFamilyDeepLink(intent) ?: return
        pendingFamilyDeepLink = deepLink

        if (tokenManager.hasToken() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            handlePendingDeepLinkWhileLoggedIn()
        }
    }

    override fun onResume() {
        super.onResume()
        handlePendingDeepLinkWhileLoggedIn()
    }

    fun handlePendingDeepLinkAfterLogin(): Boolean {
        val deepLink = pendingFamilyDeepLink ?: return false
        pendingFamilyDeepLink = null
        navigateToFamilyDeepLink(deepLink, clearLogin = true)
        return true
    }

    private fun handlePendingDeepLinkWhileLoggedIn() {
        val deepLink = pendingFamilyDeepLink ?: return
        if (!tokenManager.hasToken()) return
        pendingFamilyDeepLink = null
        navigateToFamilyDeepLink(deepLink, clearLogin = false)
    }

    private fun navigateToFamilyDeepLink(deepLink: FamilyDeepLink, clearLogin: Boolean) {
        val args = bundleOf(
            "familyId" to deepLink.familyId,
            "familyName" to "",
            "familyCode" to (deepLink.familyCode ?: "")
        )
        navController.navigate(
            R.id.familyDetailFragment,
            args,
            navOptions {
                launchSingleTop = true
                if (clearLogin) {
                    popUpTo(R.id.loginFragment) { inclusive = true }
                }
            }
        )
    }

    private fun parseFamilyDeepLink(intent: Intent?): FamilyDeepLink? {
        val uri = intent?.data ?: return null
        if (uri.scheme != "nimons360" || uri.host != "family") return null
        val familyId = uri.pathSegments.firstOrNull()?.toIntOrNull() ?: return null
        val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
        return FamilyDeepLink(familyId, code)
    }

    private fun sanitizeIntentForNavHost() {
        val current = intent ?: return
        val sanitized = Intent(current).apply { data = null }
        setIntent(sanitized)
    }

    private data class FamilyDeepLink(
        val familyId: Int,
        val familyCode: String?,
    )

    private fun positionCreateFamilyFab() {
        val params = binding.fabCreateFamily.layoutParams as ConstraintLayout.LayoutParams
        val density = resources.displayMetrics.density

        if (usesNavigationRail) {
            params.startToStart = ConstraintLayout.LayoutParams.UNSET
            params.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            params.topToTop = ConstraintLayout.LayoutParams.UNSET
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            params.marginStart = 0
            params.marginEnd = (16 * density).toInt()
            params.topMargin = 0
            params.bottomMargin = (16 * density).toInt()
            binding.fabCreateFamily.layoutParams = params
        } else {
            params.startToStart = ConstraintLayout.LayoutParams.UNSET
            params.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            params.topToTop = ConstraintLayout.LayoutParams.UNSET
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            params.marginEnd = (16 * density).toInt()
            params.topMargin = 0

            binding.bottomNavigation.post {
                val offset = (12 * density).toInt()
                val navBottomMargin =
                    (binding.bottomNavigation.layoutParams as? ViewGroup.MarginLayoutParams)
                        ?.bottomMargin ?: 0
                params.bottomMargin =
                    binding.bottomNavigation.height + navBottomMargin + offset
                binding.fabCreateFamily.layoutParams = params
            }
        }
    }

    private fun observeSessionEvents() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sessionManager.events.collect { event ->
                    when (event) {
                        is SessionEvent.TokenExpired -> navigateToLogin()
                    }
                }
            }
        }
    }

    private fun observeNetworkStatus() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                networkObserver.networkStatus.collect { status ->
                    when (status) {
                        NetworkStatus.UNAVAILABLE -> showNoNetworkDialog()
                        NetworkStatus.AVAILABLE -> hideNoNetworkDialog()
                    }
                }
            }
        }
    }

    private fun observeLocationSharing() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                preferencesManager.isLocationSharingEnabled.collect { enabled ->
                    if (!tokenManager.hasToken()) return@collect
                    livePresenceManager.start()
                    if (enabled) {
                        startLocationTrackingService()
                    } else {
                        stopLocationTrackingService()
                    }
                }
            }
        }
    }

    private fun syncLocationTrackingForSession(destinationId: Int) {
        if (destinationId == R.id.loginFragment || !tokenManager.hasToken()) {
            stopLocationTrackingService()
            livePresenceManager.stop()
            return
        }

        livePresenceManager.start()
        lifecycleScope.launch {
            if (preferencesManager.isLocationSharingEnabled.first()) {
                startLocationTrackingService()
            } else {
                stopLocationTrackingService()
            }
        }
    }

    private fun updateBottomChromeVisibility() {
        val destinationId = currentDestinationId ?: return
        val navigationAllowed = destinationId !in noNavDestinations
        val showCreateFab =
            destinationId !in noCreateFabDestinations &&
                !isKeyboardVisible &&
                !isBottomChromeSuppressed

        binding.bottomNavigation.visibility =
            when {
                !navigationAllowed || usesNavigationRail -> View.GONE
                isKeyboardVisible || isBottomChromeSuppressed -> View.INVISIBLE
                else -> View.VISIBLE
            }
        binding.navigationRail.visibility =
            when {
                !navigationAllowed || !usesNavigationRail -> View.GONE
                isBottomChromeSuppressed -> View.INVISIBLE
                else -> View.VISIBLE
            }
        binding.fabCreateFamily.visibility = if (showCreateFab) View.VISIBLE else View.GONE
        if (showCreateFab) positionCreateFamilyFab()
    }

    fun setBottomChromeSuppressed(suppressed: Boolean) {
        if (isBottomChromeSuppressed == suppressed) return
        isBottomChromeSuppressed = suppressed
        updateBottomChromeVisibility()
    }

    private fun startLocationTrackingService() {
        if (!tokenManager.hasToken()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return

        ContextCompat.startForegroundService(
            this,
            LocationForegroundService.createStartIntent(this),
        )
    }

    private fun stopLocationTrackingService() {
        livePresenceManager.stopLocationTracking()
        stopService(LocationForegroundService.createStartIntent(this))
    }

    private fun showNoNetworkDialog() {
        if (networkDialog?.isShowing == true) return

        networkDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.no_network_title)
            .setMessage(R.string.no_network_message)
            .setCancelable(false)
            .setIcon(R.drawable.ic_wifi_off) // Used a wifi connectivity icon
            .create()

        networkDialog?.show()
    }

    private fun hideNoNetworkDialog() {
        networkDialog?.dismiss()
        networkDialog = null
    }

    private fun navigateToLogin() {
        stopLocationTrackingService()
        livePresenceManager.stop()
        navController.navigate(
            R.id.loginFragment,
            null,
            navOptions {
                popUpTo(navController.graph.id) {
                    inclusive = true
                }
            }
        )
    }

    companion object {
        private const val BACK_PRESS_EXIT_WINDOW_MS = 2_000L
        private const val NAVIGATION_RAIL_MIN_WIDTH_DP = 600
    }
}
