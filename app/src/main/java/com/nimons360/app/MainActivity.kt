package com.nimons360.app

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.OnBackPressedCallback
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
import com.nimons360.app.util.NetworkObserver
import com.nimons360.app.util.NetworkStatus
import com.nimons360.app.util.SessionEvent
import com.nimons360.app.util.SessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var networkObserver: NetworkObserver
    @Inject lateinit var tokenManager: TokenManager
    private var lastBackPressedAtMs: Long = 0L
    private var networkDialog: androidx.appcompat.app.AlertDialog? = null

    // Destinations where all chrome (bottom nav + FAB) is hidden
    private val noNavDestinations = setOf(
        R.id.loginFragment,
        R.id.profileFragment,
        R.id.createFamilyFragment,
        R.id.familyDetailFragment,
        R.id.viewerFragment,
        R.id.broadcastFragment
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            insets
        }

        setupNavigation(savedInstanceState == null)
        setupBackNavigationBehavior()
        observeSessionEvents()
        observeNetworkStatus()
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

        binding.fabCreateFamily.setOnClickListener {
            if (navController.currentDestination?.id == R.id.createFamilyFragment) return@setOnClickListener
            if (!binding.fabCreateFamily.isEnabled) return@setOnClickListener

            navController.navigate(
                R.id.createFamilyFragment,
                null,
                navOptions { launchSingleTop = true }
            )
        }

        alignCreateFabWithBottomNav()
        binding.bottomNavigation.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            alignCreateFabWithBottomNav()
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val hideNav = destination.id in noNavDestinations
            binding.bottomNavigation.visibility = if (hideNav) View.GONE else View.VISIBLE
            binding.fabCreateFamily.isEnabled = destination.id != R.id.createFamilyFragment
            val fabVisibility = when (destination.id) {
                R.id.mapFragment,
                R.id.loginFragment,
                R.id.createFamilyFragment,
                R.id.profileFragment,
                R.id.familyDetailFragment,
                R.id.viewerFragment,
                R.id.broadcastFragment -> View.GONE
                else -> View.VISIBLE
            }
            binding.fabCreateFamily.visibility = fabVisibility
            if (!hideNav) {
                alignCreateFabWithBottomNav()
            }
        }

        // On a fresh start (not config-change restore), skip login if already authenticated
        if (isFirstStart && tokenManager.hasToken()) {
            navController.navigate(
                R.id.homeFragment,
                null,
                navOptions {
                    popUpTo(R.id.loginFragment) { inclusive = true }
                }
            )
        }
    }

    private fun alignCreateFabWithBottomNav() {
        val offset = (12 * resources.displayMetrics.density).toInt()
        binding.bottomNavigation.post {
            val params = binding.fabCreateFamily.layoutParams as ViewGroup.MarginLayoutParams
            val navBottomMargin =
                (binding.bottomNavigation.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            params.bottomMargin = binding.bottomNavigation.height + navBottomMargin + offset
            binding.fabCreateFamily.layoutParams = params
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
    }
}
