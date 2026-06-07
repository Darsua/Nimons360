package com.nimons360.app.ui.map

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import com.nimons360.app.service.LocationForegroundService
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doOnTextChanged
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.android.material.chip.Chip
import com.google.android.material.search.SearchView
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.MainActivity
import com.nimons360.app.R
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.databinding.FragmentMapBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.Constants
import com.nimons360.app.util.OrientationSensorManager
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import javax.inject.Inject

@AndroidEntryPoint
class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()

    @Inject lateinit var orientationSensorManager: OrientationSensorManager

    private val memberMarkers = mutableMapOf<Int, Marker>()
    private val favoriteMarkers = mutableMapOf<Int, Marker>()
    private val memberPhotoBitmaps = mutableMapOf<Int, Bitmap>()
    private val memberPhotoUrls = mutableMapOf<Int, String>()
    private val memberPhotoBitmapUrls = mutableMapOf<Int, String>()
    private val memberPhotoLoadingUrls = mutableMapOf<Int, String>()
    private val latestMemberPresences = mutableMapOf<Int, MemberPresence>()
    private val renderedMemberStates = mutableMapOf<Int, MemberMarkerRenderState>()
    private var currentUserMarker: Marker? = null
    private var selfPresenceSnapshot: MemberPresence? = null
    private var selfPhotoBitmap: Bitmap? = null
    private var selfPhotoUrl: String? = null
    private var selfPhotoLoadingUrl: String? = null
    private var selfCustomPinBitmap: Bitmap? = null
    private var selfCustomPinPath: String? = null
    private var hasAutocentered = false
    private var canPersistMapViewport = false
    private var lastArrowHeading = Float.NaN
    private var wasLongPressHintVisibleBeforeSearch = false
    private var isMapChromeHiddenForSearch = false

    private val searchResultAdapter = SearchResultAdapter(
        onMemberClick = memberClick@{ userId ->
            val presence = viewModel.visiblePresences.value[userId]
                ?: return@memberClick
            binding.searchView.hide()
            binding.searchBar.setText(presence.fullName)
            canPersistMapViewport = true
            binding.mapView.controller.animateTo(GeoPoint(presence.latitude, presence.longitude))
            viewModel.setSelectedPresence(presence)
            MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
        },
        onLocationClick = { entity ->
            binding.searchView.hide()
            binding.searchBar.setText(entity.name)
            canPersistMapViewport = true
            binding.mapView.controller.animateTo(GeoPoint(entity.latitude, entity.longitude))
        },
    )

    private data class MemberMarkerRenderState(
        val latitude: Double,
        val longitude: Double,
        val renderedRotation: Float,
        val fullName: String,
        val photoBitmapUrl: String?,
    )

    private val locationPermissions = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        when {
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true -> {
                viewModel.onPermissionGranted()
                initCurrentUserMarker()
                ensureLocationServiceRunning()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) -> {
                showPermissionRationale()
            }
            else -> {
                viewModel.onPermissionDenied()
                showPermissionPermanentlyDenied()
            }
        }
    }

    private var pendingMarkLocationCallback: (() -> Unit)? = null

    private val requestMediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> pendingMarkLocationCallback?.invoke().also { pendingMarkLocationCallback = null } }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupMap()
        setupSearch()
        setupFab()
        setupGpsBanner()
        setupLongPressHint()
        checkAndRequestPermission()
        observeState()
        observeEvents()
    }

    private fun observeEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is MapEvent.ShowMessage -> {
                            Snackbar.make(binding.root, event.message, Snackbar.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private fun setupMap() {
        val storedViewport = loadMapViewport()
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            setMultiTouchControls(true)
            setHorizontalMapRepetitionEnabled(true)
            setVerticalMapRepetitionEnabled(false)
            setScrollableAreaLimitLatitude(
                MapView.getTileSystem().getMaxLatitude(),
                MapView.getTileSystem().getMinLatitude(),
                0,
            )
            minZoomLevel = Constants.MAP_MIN_ZOOM
            controller.setZoom(
                storedViewport?.zoom?.coerceIn(minZoomLevel, maxZoomLevel)
                    ?: Constants.MAP_DEFAULT_ZOOM,
            )
            controller.setCenter(
                storedViewport?.let { GeoPoint(it.latitude, it.longitude) }
                    ?: GeoPoint(Constants.MAP_DEFAULT_LAT, Constants.MAP_DEFAULT_LNG),
            )
            addMapEventsOverlay()
        }
        if (storedViewport != null) {
            hasAutocentered = true
            canPersistMapViewport = true
        }
    }

    private fun loadMapViewport(): MapViewport? {
        val prefs = requireContext().getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_HAS_MAP_VIEWPORT, false)) return null

        val latitude = Double.fromBits(
            prefs.getLong(KEY_MAP_VIEWPORT_LATITUDE, Double.NaN.toBits()),
        )
        val longitude = Double.fromBits(
            prefs.getLong(KEY_MAP_VIEWPORT_LONGITUDE, Double.NaN.toBits()),
        )
        val zoom = Double.fromBits(
            prefs.getLong(KEY_MAP_VIEWPORT_ZOOM, Double.NaN.toBits()),
        )
        if (
            !latitude.isFinite() ||
            !longitude.isFinite() ||
            !zoom.isFinite() ||
            latitude !in -Constants.MAP_MAX_SCROLL_LAT..Constants.MAP_MAX_SCROLL_LAT
        ) {
            return null
        }

        return MapViewport(
            latitude = latitude,
            longitude = normalizeLongitude(longitude),
            zoom = zoom,
        )
    }

    private fun saveMapViewport() {
        if (_binding == null) return

        val center = binding.mapView.mapCenter
        val latitude = center.latitude
        val longitude = normalizeLongitude(center.longitude)
        val zoom = binding.mapView.zoomLevelDouble
        if (!latitude.isFinite() || !longitude.isFinite() || !zoom.isFinite()) return
        val isUntouchedDefaultViewport =
            abs(latitude - Constants.MAP_DEFAULT_LAT) < MAP_VIEWPORT_COORDINATE_EPSILON &&
                abs(longitude - Constants.MAP_DEFAULT_LNG) < MAP_VIEWPORT_COORDINATE_EPSILON &&
                abs(zoom - Constants.MAP_DEFAULT_ZOOM) < MAP_VIEWPORT_ZOOM_EPSILON
        if (!canPersistMapViewport && isUntouchedDefaultViewport) return

        requireContext()
            .getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAS_MAP_VIEWPORT, true)
            .putLong(KEY_MAP_VIEWPORT_LATITUDE, latitude.toBits())
            .putLong(KEY_MAP_VIEWPORT_LONGITUDE, longitude.toBits())
            .putLong(KEY_MAP_VIEWPORT_ZOOM, zoom.toBits())
            .apply()
    }

    private fun normalizeLongitude(longitude: Double): Double =
        ((longitude + Constants.MAP_MAX_SCROLL_LNG) %
            (Constants.MAP_MAX_SCROLL_LNG * 2) +
            (Constants.MAP_MAX_SCROLL_LNG * 2)) %
            (Constants.MAP_MAX_SCROLL_LNG * 2) -
            Constants.MAP_MAX_SCROLL_LNG

    private fun setupSearch() {
        configureSearchAndFiltersForWidth()
        binding.rvSearchResults.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        binding.rvSearchResults.adapter = searchResultAdapter
        binding.rvSearchResults.itemAnimator = null
        binding.searchView.setupWithSearchBar(binding.searchBar)
        val searchBackCallback = object : OnBackPressedCallback(binding.searchView.isShowing) {
            override fun handleOnBackPressed() {
                binding.searchView.hide()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            searchBackCallback,
        )
        binding.searchView.addTransitionListener { _, _, newState ->
            val isSearchVisible = newState != SearchView.TransitionState.HIDDEN
            searchBackCallback.isEnabled = isSearchVisible
            updateMapChromeForSearch(isSearchVisible)
        }
        updateMapChromeForSearch(binding.searchView.isShowing)
        viewModel.searchQuery.value.takeIf { it.isNotBlank() }?.let {
            binding.searchBar.setText(it)
        }
        binding.searchView.editText.setPaddingRelative(
            binding.searchView.editText.paddingStart,
            binding.searchView.editText.paddingTop,
            dpToPx(48),
            binding.searchView.editText.paddingBottom,
        )
        binding.searchView.editText.doOnTextChanged { text, _, _, _ ->
            viewModel.updateSearchQuery(text?.toString() ?: "")
        }
        binding.searchView.editText.setOnEditorActionListener { _, _, _ ->
            binding.searchBar.setText(binding.searchView.text)
            binding.searchView.hide()
            false
        }
    }

    private fun configureSearchAndFiltersForWidth() {
        if (resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) return

        val density = resources.displayMetrics.density
        val searchParams = binding.searchBar.layoutParams as ConstraintLayout.LayoutParams
        searchParams.width = 0
        searchParams.endToEnd = ConstraintLayout.LayoutParams.UNSET
        searchParams.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
        searchParams.startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        searchParams.endToStart = R.id.hsv_family_filters
        searchParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
        searchParams.marginStart = (16 * density).toInt()
        searchParams.marginEnd = (6 * density).toInt()
        searchParams.topMargin = (12 * density).toInt()
        searchParams.horizontalWeight = 1.2f
        binding.searchBar.layoutParams = searchParams

        val filterParams =
            binding.hsvFamilyFilters.layoutParams as ConstraintLayout.LayoutParams
        filterParams.width = 0
        filterParams.startToStart = ConstraintLayout.LayoutParams.UNSET
        filterParams.topToBottom = ConstraintLayout.LayoutParams.UNSET
        filterParams.startToEnd = R.id.search_bar
        filterParams.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
        filterParams.topToTop = R.id.search_bar
        filterParams.bottomToBottom = R.id.search_bar
        filterParams.marginStart = (6 * density).toInt()
        filterParams.marginEnd = (16 * density).toInt()
        filterParams.topMargin = 0
        filterParams.horizontalWeight = 0.8f
        binding.hsvFamilyFilters.layoutParams = filterParams
    }

    private fun updateMapChromeForSearch(isSearchVisible: Boolean) {
        if (isMapChromeHiddenForSearch == isSearchVisible) return
        isMapChromeHiddenForSearch = isSearchVisible

        if (isSearchVisible) {
            wasLongPressHintVisibleBeforeSearch = binding.cardLongPressHint.isVisible
            binding.fabRecenter.hide()
            binding.fabAddLocation.hide()
            binding.fabBroadcast.hide()
            binding.fabShareStory.hide()
            binding.cardLongPressHint.isVisible = false
            (activity as? MainActivity)?.setBottomChromeSuppressed(true)
            return
        }

        binding.fabRecenter.show()
        binding.fabAddLocation.show()
        binding.fabBroadcast.show()
        binding.fabShareStory.show()
        (activity as? MainActivity)?.setBottomChromeSuppressed(false)

        val hintWasDismissed = requireContext()
            .getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LONG_PRESS_HINT_SHOWN, false)
        binding.cardLongPressHint.isVisible =
            wasLongPressHintVisibleBeforeSearch && !hintWasDismissed
        wasLongPressHintVisibleBeforeSearch = false
    }

    private fun MapView.addMapEventsOverlay() {
        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?) = false
            override fun longPressHelper(p: GeoPoint?): Boolean {
                p ?: return false
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                openMarkLocationSheet(p.latitude, p.longitude, useCurrentLocation = false)
                return true
            }
        }
        overlays.add(MapEventsOverlay(receiver))
    }

    private fun setupGpsBanner() {
        binding.btnEnableGps.setOnClickListener {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }

    private fun updateGpsBanner(state: GpsBannerState) {
        when (state) {
            GpsBannerState.Hidden -> {
                binding.bannerGpsOff.isVisible = false
            }
            GpsBannerState.OffNoLocation -> {
                binding.bannerGpsOff.isVisible = true
                binding.bannerGpsOff.setCardBackgroundColor(
                    ContextCompat.getColor(requireContext(), R.color.error)
                )
                binding.tvGpsBannerMessage.setText(R.string.map_gps_off_message)
                binding.tvGpsBannerMessage.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_error)
                )
                binding.btnEnableGps.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_error)
                )
            }
            GpsBannerState.OffHasLocation -> {
                binding.bannerGpsOff.isVisible = true
                binding.bannerGpsOff.setCardBackgroundColor(
                    ContextCompat.getColor(requireContext(), R.color.tertiary_container)
                )
                binding.tvGpsBannerMessage.setText(R.string.map_gps_paused_message)
                binding.tvGpsBannerMessage.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_tertiary_container)
                )
                binding.btnEnableGps.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_tertiary_container)
                )
            }
        }
    }

    private fun setupFab() {
        val bottomNav = activity?.findViewById<View>(R.id.bottom_navigation) ?: return
        bottomNav.post {
            if (!isAdded) return@post
            val offset = (12 * resources.displayMetrics.density).toInt()
            val fabBottomMargin = if (
                resources.configuration.screenWidthDp >= NAVIGATION_RAIL_MIN_WIDTH_DP
            ) {
                (16 * resources.displayMetrics.density).toInt()
            } else {
                val navBottomMargin =
                    (bottomNav.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
                bottomNav.height + navBottomMargin + offset
            }

            listOf(binding.fabRecenter, binding.fabShareStory).forEach { fab ->
                (fab.layoutParams as ViewGroup.MarginLayoutParams).also { params ->
                    params.bottomMargin = fabBottomMargin
                    fab.layoutParams = params
                }
            }
        }

        binding.fabRecenter.setOnClickListener {
            viewModel.currentLocation.value?.let { loc ->
                canPersistMapViewport = true
                binding.mapView.controller.animateTo(
                    GeoPoint(loc.latitude, loc.longitude),
                    Constants.MAP_AUTOCENTER_ZOOM,
                    null,
                )
            }
        }

        binding.fabAddLocation.setOnClickListener {
            val loc = viewModel.currentGpsLocation
            openMarkLocationSheet(
                lat = loc?.latitude ?: 0.0,
                lng = loc?.longitude ?: 0.0,
                useCurrentLocation = true,
            )
        }

        binding.fabBroadcast.setOnClickListener {
            val selectedId = viewModel.selectedFamilyId.value
            if (selectedId != null) {
                openBroadcastSheet(selectedId)
            } else {
                showFamilyPickerDialog()
            }
        }

        binding.fabShareStory.setOnClickListener { captureMapAndShareToInstagram() }
    }

    private fun captureMapAndShareToInstagram() {
        val instagram = "com.instagram.android"
        if (requireContext().packageManager.getLaunchIntentForPackage(instagram) == null) {
            Snackbar.make(binding.root, R.string.map_share_story_not_installed, Snackbar.LENGTH_SHORT).show()
            return
        }

        val mapView = binding.mapView
        val bounds = Rect()
        mapView.getGlobalVisibleRect(bounds)
        val bitmap = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                suspendCancellableCoroutine { cont ->
                    PixelCopy.request(
                        requireActivity().window,
                        bounds,
                        bitmap,
                        { result ->
                            if (result == PixelCopy.SUCCESS) cont.resume(Unit)
                            else cont.resumeWithException(Exception("PixelCopy failed: $result"))
                        },
                        Handler(Looper.getMainLooper()),
                    )
                }

                val file = File(requireContext().cacheDir, "story_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }

                val uri = FileProvider.getUriForFile(
                    requireContext(),
                    "${requireContext().packageName}.provider",
                    file,
                )

                val appId = getString(R.string.facebook_app_id)
                val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
                    setDataAndType(uri, "image/jpeg")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra("source_application", appId)
                }
                startActivity(intent)
            } catch (e: Exception) {
                Snackbar.make(binding.root, R.string.map_share_story_not_installed, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun showFamilyPickerDialog() {
        val families = viewModel.myFamilies.value
        if (families.isEmpty()) {
            Snackbar.make(binding.root, "You are not a member of any family", Snackbar.LENGTH_SHORT).show()
            return
        }

        val names = families.map { it.name }.toTypedArray()
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("Broadcast to Family")
            .setItems(names) { _, which ->
                openBroadcastSheet(families[which].id)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openBroadcastSheet(familyId: Int) {
        SendNotificationBottomSheetFragment.newBroadcastInstance(familyId)
            .show(childFragmentManager, SendNotificationBottomSheetFragment.TAG)
    }

    private fun openMarkLocationSheet(lat: Double, lng: Double, useCurrentLocation: Boolean) {
        val mediaPerms = buildList {
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()

        val allGranted = mediaPerms.all {
            ContextCompat.checkSelfPermission(requireContext(), it) == PackageManager.PERMISSION_GRANTED
        }

        val openSheet = {
            MarkLocationBottomSheet.newInstance(lat, lng, useCurrentLocation)
                .show(childFragmentManager, MarkLocationBottomSheet.TAG)
        }

        if (allGranted) {
            openSheet()
        } else {
            pendingMarkLocationCallback = openSheet
            requestMediaPermissionLauncher.launch(mediaPerms)
        }
    }

    private fun setupLongPressHint() {
        val prefs = requireContext().getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LONG_PRESS_HINT_SHOWN, false)) return

        binding.cardLongPressHint.isVisible = true
        binding.cardLongPressHint.postDelayed({ dismissHint() }, 4000)
        binding.btnDismissHint.setOnClickListener { dismissHint() }
    }

    private fun dismissHint() {
        if (!isAdded || _binding == null) return
        binding.cardLongPressHint.animate()
            .alpha(0f)
            .setDuration(300)
            .withEndAction {
                if (_binding != null) binding.cardLongPressHint.isVisible = false
            }
            .start()
        requireContext()
            .getSharedPreferences(MAP_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LONG_PRESS_HINT_SHOWN, true)
            .apply()
    }

    private fun ensureLocationServiceRunning() {
        if (viewModel.isLocationSharingEnabled.value) {
            ContextCompat.startForegroundService(
                requireContext(),
                LocationForegroundService.createStartIntent(requireContext())
            )
        }
    }

    private fun checkAndRequestPermission() {
        if (hasLocationPermission()) {
            viewModel.onPermissionGranted()
            initCurrentUserMarker()
        } else {
            requestPermissionLauncher.launch(locationPermissions)
        }
    }

    private fun hasLocationPermission() = ContextCompat.checkSelfPermission(
        requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    private fun initCurrentUserMarker() {
        if (currentUserMarker != null) return

        val primaryColor = ContextCompat.getColor(requireContext(), R.color.primary)
        val marker = Marker(binding.mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = BitmapDrawable(
                resources,
                MapPinRenderer.createDefaultSelfPin(
                    resources = resources,
                    color = primaryColor,
                    arrowRotationDeg = 0f,
                    photo = null,
                ),
            )
            infoWindow = null
            setOnMarkerClickListener { _, _ ->
                selfPresenceSnapshot?.let { presence ->
                    viewModel.setSelectedPresence(presence.copy(isSelf = true))
                    MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
                }
                true
            }
        }
        binding.mapView.overlays.add(marker)
        currentUserMarker = marker
        if (selfCustomPinBitmap != null) refreshSelfMarkerIcon()
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.currentLocation.collect { onLocationChanged() } }
                launch { viewModel.compassHeading.collect { heading -> updateUserMarkerHeading(heading) } }
                launch {
                    viewModel.selfPresence.collect { presence ->
                        selfPresenceSnapshot = presence
                        val photoUrl = presence?.profileImageUrl
                        if (photoUrl != selfPhotoUrl) {
                            selfPhotoUrl = photoUrl
                            selfPhotoBitmap = null
                            refreshSelfMarkerIcon()
                        }
                        if (
                            !photoUrl.isNullOrBlank() &&
                            selfPhotoBitmap == null &&
                            selfPhotoLoadingUrl != photoUrl
                        ) {
                            loadSelfPhoto(photoUrl)
                        }
                    }
                }
                launch {
                    viewModel.selectedCustomPinPath.collectLatest { path ->
                        if (path == selfCustomPinPath) return@collectLatest

                        val renderedPin = path?.let { filePath ->
                            withContext(Dispatchers.IO) {
                                BitmapFactory.decodeFile(filePath) 
                            }
                        }
                        if (path != viewModel.selectedCustomPinPath.value) {
                            renderedPin?.recycle()
                            return@collectLatest
                        }

                        val previousPin = selfCustomPinBitmap
                        selfCustomPinPath = path
                        selfCustomPinBitmap = renderedPin
                        refreshSelfMarkerIcon()
                        previousPin?.takeIf { it !== renderedPin && !it.isRecycled }?.recycle()
                    }
                }
                
                
                launch { viewModel.gpsBannerState.collect { updateGpsBanner(it) } }
                launch { viewModel.isLocationSharingEnabled.collect { enabled ->
                    binding.bannerLocationSharingOff.isVisible = !enabled
                } }
                launch {
                    viewModel.visiblePresences
                        .sample(Constants.MAP_RENDER_INTERVAL_MS)
                        .collect { updateMemberMarkers(it) }
                }
                launch { viewModel.myFamilies.collect { buildFamilyChips(it) } }
                launch { viewModel.favoriteLocations.collect { updateFavoriteMarkers(it) } }
                launch {
                    combine(viewModel.searchResults, viewModel.searchQuery) { results, query ->
                        Pair(results, query)
                    }.collect { (results, query) ->
                        val hasResults = results.isNotEmpty()
                        binding.rvSearchResults.isVisible = hasResults
                        binding.tvNoSearchResults.isVisible = !hasResults
                        if (!hasResults) {
                            binding.tvNoSearchResults.text = if (query.isBlank()) {
                                getString(R.string.map_no_search_items)
                            } else {
                                getString(R.string.map_no_results_found, query)
                            }
                        }
                        searchResultAdapter.submitList(results)
                    }
                }
            }
        }
    }

    private fun onLocationChanged() {
        val loc = viewModel.currentLocation.value ?: return
        val geoPoint = GeoPoint(loc.latitude, loc.longitude)
        currentUserMarker?.apply {
            position = geoPoint
            binding.mapView.invalidate()
        }
        if (!hasAutocentered) {
            hasAutocentered = true
            binding.mapView.controller.animateTo(geoPoint, Constants.MAP_AUTOCENTER_ZOOM, null)
        }
    }

    private fun updateUserMarkerHeading(heading: Float) {
        currentUserMarker ?: return
        if (!lastArrowHeading.isNaN() && abs(heading - lastArrowHeading) < Constants.MAP_PIN_ARROW_HEADING_THRESHOLD_DEG) return
        lastArrowHeading = heading
        refreshSelfMarkerIcon()
    }

    private fun refreshSelfMarkerIcon() {
        val marker = currentUserMarker ?: return
        val heading = lastArrowHeading.takeIf { !it.isNaN() } ?: 0f
        val primaryColor = ContextCompat.getColor(requireContext(), R.color.primary)

        selfCustomPinBitmap?.let { rawDownloadedImage ->
            marker.icon = BitmapDrawable(
                resources,
                MapPinRenderer.createCustomSelfPin(
                    resources = resources,
                    artwork = rawDownloadedImage,
                    arrowRotationDeg = heading,
                ),
            )
            binding.mapView.invalidate()
            return
        }

        marker.icon = BitmapDrawable(
            resources,
            MapPinRenderer.createDefaultSelfPin(
                resources = resources,
                color = primaryColor,
                arrowRotationDeg = heading,
                photo = selfPhotoBitmap,
            ),
        )
        binding.mapView.invalidate()
    }

    private fun loadSelfPhoto(photoUrl: String) {
        selfPhotoLoadingUrl = photoUrl
        val avatarDiameter = dpToPx(Constants.MAP_PIN_CIRCLE_RADIUS_DP * 2)
        Glide.with(this)
            .asBitmap()
            .load(photoUrl)
            .override(avatarDiameter, avatarDiameter)
            .centerCrop()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    if (selfPhotoLoadingUrl == photoUrl) selfPhotoLoadingUrl = null
                    if (selfPhotoUrl != photoUrl) return
                    selfPhotoBitmap = resource
                    refreshSelfMarkerIcon()
                }
                override fun onLoadCleared(placeholder: Drawable?) {
                    if (selfPhotoLoadingUrl == photoUrl) selfPhotoLoadingUrl = null
                }
            })
    }

    private fun updateMemberMarkers(presences: Map<Int, MemberPresence>) {
        latestMemberPresences.clear()
        latestMemberPresences.putAll(presences)

        var mapChanged = false
        val staleIds = memberMarkers.keys - presences.keys
        staleIds.forEach { id ->
            binding.mapView.overlays.remove(memberMarkers.remove(id))
            memberPhotoBitmaps.remove(id)
            memberPhotoUrls.remove(id)
            memberPhotoBitmapUrls.remove(id)
            memberPhotoLoadingUrls.remove(id)
            renderedMemberStates.remove(id)
            mapChanged = true
        }

        presences.forEach { (userId, presence) ->
            val latestPhotoUrl = presence.profileImageUrl
            if (memberPhotoUrls[userId] != latestPhotoUrl) {
                if (latestPhotoUrl.isNullOrBlank()) {
                    memberPhotoUrls.remove(userId)
                    memberPhotoBitmaps.remove(userId)
                    memberPhotoBitmapUrls.remove(userId)
                } else {
                    memberPhotoUrls[userId] = latestPhotoUrl
                }
            }

            val previousState = renderedMemberStates[userId]
            val marker = memberMarkers[userId] ?: Marker(binding.mapView).apply {
                position = GeoPoint(presence.latitude, presence.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ ->
                    latestMemberPresences[userId]?.let { latestPresence ->
                        viewModel.setSelectedPresence(latestPresence)
                        MemberInfoBottomSheet().show(
                            childFragmentManager,
                            MemberInfoBottomSheet.TAG,
                        )
                    }
                    true
                }
            }.also { newMarker ->
                memberMarkers[userId] = newMarker
                binding.mapView.overlays.add(newMarker)
                mapChanged = true
            }

            val positionChanged = previousState == null ||
                previousState.latitude != presence.latitude ||
                previousState.longitude != presence.longitude
            if (positionChanged) {
                marker.position = GeoPoint(presence.latitude, presence.longitude)
                mapChanged = true
            }

            val loadedPhotoUrl = memberPhotoBitmapUrls[userId]
            val iconChanged = previousState == null ||
                previousState.fullName != presence.fullName ||
                previousState.photoBitmapUrl != loadedPhotoUrl ||
                headingDifference(previousState.renderedRotation, presence.rotation) >=
                    Constants.MAP_PIN_ARROW_HEADING_THRESHOLD_DEG
            val renderedRotation = if (iconChanged) {
                marker.icon = createMemberMarkerDrawable(userId, presence)
                mapChanged = true
                presence.rotation
            } else {
                previousState.renderedRotation
            }
            renderedMemberStates[userId] = MemberMarkerRenderState(
                latitude = presence.latitude,
                longitude = presence.longitude,
                renderedRotation = renderedRotation,
                fullName = presence.fullName,
                photoBitmapUrl = loadedPhotoUrl,
            )

            if (!latestPhotoUrl.isNullOrBlank() &&
                memberPhotoBitmapUrls[userId] != latestPhotoUrl &&
                memberPhotoLoadingUrls[userId] != latestPhotoUrl
            ) {
                loadMemberPhoto(userId, latestPhotoUrl)
            }
        }

        if (mapChanged) binding.mapView.invalidate()
    }

    private fun createMemberMarkerDrawable(
        userId: Int,
        presence: MemberPresence,
    ): BitmapDrawable {
        val color = presence.fullName.toAvatarColor()
        val photo = memberPhotoBitmaps[userId]
        
        val drawInner: (Canvas, Paint, Float, Float, Float) -> Unit = if (photo != null) {
            { canvas, _, cx, cy, cr -> drawPhotoInner(canvas, photo, cx, cy, cr) }
        } else {
            val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
            { canvas, paint, cx, cy, cr -> drawLetterInner(canvas, paint, cx, cy, cr, initial) }
        }
        
        return BitmapDrawable(
            resources,
            createPinBitmap(color, presence.rotation, drawInner), 
        )
    }

    private fun loadMemberPhoto(userId: Int, photoUrl: String) {
        memberPhotoLoadingUrls[userId] = photoUrl
        val avatarDiameter = dpToPx(Constants.MAP_PIN_CIRCLE_RADIUS_DP * 2)
        Glide.with(this)
            .asBitmap()
            .load(photoUrl)
            .override(avatarDiameter, avatarDiameter)
            .centerCrop()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    if (memberPhotoLoadingUrls[userId] == photoUrl) {
                        memberPhotoLoadingUrls.remove(userId)
                    }
                    if (memberPhotoUrls[userId] != photoUrl) return
                    memberPhotoBitmaps[userId] = resource
                    memberPhotoBitmapUrls[userId] = photoUrl
                    val presence = latestMemberPresences[userId] ?: return
                    val marker = memberMarkers[userId] ?: return
                    marker.icon = createMemberMarkerDrawable(userId, presence)
                    renderedMemberStates[userId] = MemberMarkerRenderState(
                        latitude = presence.latitude,
                        longitude = presence.longitude,
                        renderedRotation = presence.rotation,
                        fullName = presence.fullName,
                        photoBitmapUrl = photoUrl,
                    )
                    binding.mapView.invalidate()
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    if (memberPhotoLoadingUrls[userId] == photoUrl) {
                        memberPhotoLoadingUrls.remove(userId)
                    }
                }
            })
    }

    private fun drawPhotoInner(canvas: Canvas, photo: Bitmap, cx: Float, cy: Float, cr: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.BitmapShader(
                photo,
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP,
            ).also { shader ->
                val matrix = android.graphics.Matrix()
                val targetDiameter = cr * 2f
                val scale = max(targetDiameter / photo.width, targetDiameter / photo.height)
                matrix.setScale(scale, scale)
                matrix.postTranslate(
                    cx - photo.width * scale / 2f,
                    cy - photo.height * scale / 2f,
                )
                shader.setLocalMatrix(matrix)
            }
        }
        canvas.drawCircle(cx, cy, cr, paint)
    }

    private fun headingDifference(first: Float, second: Float): Float {
        val delta = abs(first - second) % 360f
        return minOf(delta, 360f - delta)
    }

    private fun updateFavoriteMarkers(locations: List<FavoriteLocationEntity>) {
        val currentIds = locations.map { it.id }.toSet()
        val staleIds = favoriteMarkers.keys - currentIds
        staleIds.forEach { id -> binding.mapView.overlays.remove(favoriteMarkers.remove(id)) }

        locations.forEach { entity ->
            val existing = favoriteMarkers[entity.id]
            if (existing != null) {
                existing.position = GeoPoint(entity.latitude, entity.longitude)
                existing.title = entity.name
                existing.setOnMarkerClickListener { _, _ ->
                    viewModel.setSelectedFavoriteLocation(entity)
                    FavoriteLocationBottomSheet().show(childFragmentManager, FavoriteLocationBottomSheet.TAG)
                    true
                }
            } else {
                val marker = Marker(binding.mapView).apply {
                    position = GeoPoint(entity.latitude, entity.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = BitmapDrawable(resources, createFavoriteBitmap())
                    title = entity.name
                    setOnMarkerClickListener { _, _ ->
                        viewModel.setSelectedFavoriteLocation(entity)
                        FavoriteLocationBottomSheet().show(childFragmentManager, FavoriteLocationBottomSheet.TAG)
                        true
                    }
                }
                binding.mapView.overlays.add(marker)
                favoriteMarkers[entity.id] = marker
            }
        }

        binding.mapView.invalidate()
    }

    private fun buildFamilyChips(families: List<MyFamily>) {
        binding.chipGroupFamilies.removeAllViews()

        val selectedId = viewModel.selectedFamilyId.value

        val allChip = createChip(getString(R.string.all_families)) {
            viewModel.selectFamily(null)
        }
        binding.chipGroupFamilies.addView(allChip)

        val familyChips = families.map { family ->
            val chip = createChip(family.name) { viewModel.selectFamily(family.id) }
            binding.chipGroupFamilies.addView(chip)
            family.id to chip
        }

        val toCheck = familyChips.firstOrNull { it.first == selectedId }?.second ?: allChip
        binding.chipGroupFamilies.check(toCheck.id)
    }

    private fun createChip(label: String, onChecked: () -> Unit) =
        Chip(requireContext()).apply {
            text = label
            isCheckable = true
            isCheckedIconVisible = false
            chipStrokeWidth = 0f
            setEnsureMinTouchTargetSize(false)
            applyChipStyle(false)
            setOnCheckedChangeListener { _, checked ->
                applyChipStyle(checked)
                if (checked) onChecked()
            }
        }

    private fun Chip.applyChipStyle(active: Boolean) {
        if (active) {
            setTextColor(ContextCompat.getColor(requireContext(), R.color.on_primary))
            setChipBackgroundColorResource(R.color.primary)
        } else {
            setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface))
            setChipBackgroundColorResource(R.color.surface_container_low)
        }
    }



    private fun showPermissionRationale() {
        Snackbar.make(binding.root, R.string.map_permission_rationale, Snackbar.LENGTH_LONG)
            .setAction(R.string.retry) {
                requestPermissionLauncher.launch(locationPermissions)
            }
            .show()
    }

    private fun showPermissionPermanentlyDenied() {
        Snackbar.make(binding.root, R.string.map_permission_denied_permanent, Snackbar.LENGTH_LONG)
            .setAction(R.string.map_open_settings) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", requireContext().packageName, null)
                    }
                )
            }
            .show()
    }

    // region Bitmap helpers

    private fun createPinBitmap(
        color: Int,
        arrowRotationDeg: Float,
        drawInner: (canvas: Canvas, paint: Paint, cx: Float, cy: Float, cr: Float) -> Unit,
    ): Bitmap {
        val b = dpToPx(Constants.MAP_PIN_BORDER_DP).toFloat()
        val cr = dpToPx(Constants.MAP_PIN_CIRCLE_RADIUS_DP).toFloat()
        val ah = dpToPx(Constants.MAP_PIN_ARROW_HEIGHT_DP).toFloat()
        val aw = dpToPx(Constants.MAP_PIN_ARROW_HALF_WIDTH_DP).toFloat()

        val half = cr + b + ah + b
        val size = (half * 2).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cx = half
        val cy = half

        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, cy, cr + b, paint)

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx, cy - cr - ah - b)
            lineTo(cx - aw - b, cy - cr - b)
            lineTo(cx + aw + b, cy - cr - b)
            close()
        }, paint)
        canvas.restore()

        paint.color = color
        canvas.drawCircle(cx, cy, cr, paint)

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)
        paint.color = color
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx, cy - cr - ah)
            lineTo(cx - aw, cy - cr - b)
            lineTo(cx + aw, cy - cr - b)
            close()
        }, paint)
        canvas.restore()

        drawInner(canvas, paint, cx, cy, cr)
        return bitmap
    }

    private fun drawLetterInner(canvas: Canvas, paint: Paint, cx: Float, cy: Float, cr: Float, letter: Char) {
        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = cr * 0.85f
        paint.textAlign = Paint.Align.CENTER
        val textY = cy - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(letter.toString(), cx, textY, paint)
    }

    private fun drawPersonInner(canvas: Canvas, paint: Paint, cx: Float, cy: Float, cr: Float) {
        paint.color = 0xFFFFFFFF.toInt()
        // Head
        canvas.drawCircle(cx, cy - cr * 0.22f, cr * 0.24f, paint)
        canvas.drawOval(
            android.graphics.RectF(cx - cr * 0.34f, cy + cr * 0.06f, cx + cr * 0.34f, cy + cr * 0.58f),
            paint,
        )
    }

    private fun createFavoriteBitmap(): Bitmap {
        val size = dpToPx(36)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.color = ContextCompat.getColor(requireContext(), R.color.secondary_container)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)

        paint.color = ContextCompat.getColor(requireContext(), R.color.on_secondary_container)
        paint.textSize = size * 0.48f
        paint.textAlign = Paint.Align.CENTER
        val textY = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText("★", size / 2f, textY, paint)

        return bitmap
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).toInt()

    // endregion

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        orientationSensorManager.register()
        if (hasLocationPermission()) {
            viewModel.onPermissionGranted()
            ensureLocationServiceRunning()
        }
    }

    override fun onPause() {
        saveMapViewport()
        super.onPause()
        binding.mapView.onPause()
        orientationSensorManager.unregister()
    }

    override fun onDestroyView() {
        (activity as? MainActivity)?.setBottomChromeSuppressed(false)
        binding.rvSearchResults.adapter = null
        binding.mapView.onDetach()
        memberMarkers.clear()
        favoriteMarkers.clear()
        memberPhotoBitmaps.clear()
        memberPhotoUrls.clear()
        memberPhotoBitmapUrls.clear()
        memberPhotoLoadingUrls.clear()
        latestMemberPresences.clear()
        renderedMemberStates.clear()
        currentUserMarker = null
        selfPresenceSnapshot = null
        selfPhotoBitmap = null
        selfPhotoUrl = null
        selfPhotoLoadingUrl = null
        selfCustomPinBitmap?.takeIf { !it.isRecycled }?.recycle()
        selfCustomPinBitmap = null
        selfCustomPinPath = null
        _binding = null
        hasAutocentered = false
        canPersistMapViewport = false
        lastArrowHeading = Float.NaN
        wasLongPressHintVisibleBeforeSearch = false
        isMapChromeHiddenForSearch = false
        super.onDestroyView()
    }

    private data class MapViewport(
        val latitude: Double,
        val longitude: Double,
        val zoom: Double,
    )

    private companion object {
        const val MAP_PREFS_NAME = "map_prefs"
        const val KEY_LONG_PRESS_HINT_SHOWN = "hint_long_press_shown"
        const val KEY_HAS_MAP_VIEWPORT = "has_map_viewport"
        const val KEY_MAP_VIEWPORT_LATITUDE = "map_viewport_latitude"
        const val KEY_MAP_VIEWPORT_LONGITUDE = "map_viewport_longitude"
        const val KEY_MAP_VIEWPORT_ZOOM = "map_viewport_zoom"
        const val NAVIGATION_RAIL_MIN_WIDTH_DP = 600
        const val MAP_VIEWPORT_COORDINATE_EPSILON = 0.000001
        const val MAP_VIEWPORT_ZOOM_EPSILON = 0.001
    }
}
