package com.nimons360.app

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.navOptions
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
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

    // Destinations that should hide the bottom nav and FAB
    private val authDestinations = setOf(R.id.loginFragment)
    // Destinations that should hide the FAB but show bottom nav
    private val noFabDestinations = setOf(R.id.profileFragment)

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
        observeSessionEvents()
        observeNetworkStatus()
    }

    private fun setupNavigation(isFirstStart: Boolean) {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)

        binding.fabCreateFamily.setOnClickListener {
            navController.navigate(R.id.createFamilyFragment)
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            when (destination.id) {
                in authDestinations -> {
                    binding.bottomNavigation.visibility = View.GONE
                    binding.fabCreateFamily.visibility = View.GONE
                }
                in noFabDestinations -> {
                    binding.bottomNavigation.visibility = View.VISIBLE
                    binding.fabCreateFamily.visibility = View.GONE
                }
                else -> {
                    binding.bottomNavigation.visibility = View.VISIBLE
                    binding.fabCreateFamily.visibility = View.VISIBLE
                }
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
        // placeholder (TODO 7)
    }

    private fun hideNoNetworkDialog() {
        // placeholder (TODO 7)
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
}
