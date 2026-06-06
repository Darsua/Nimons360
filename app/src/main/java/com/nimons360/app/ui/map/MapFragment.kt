package com.nimons360.app.ui.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.databinding.FragmentMapBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.LocationProvider
import com.nimons360.app.util.Constants
import com.nimons360.app.util.OrientationSensorManager
import kotlin.math.abs
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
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
    @Inject lateinit var locationProvider: LocationProvider

    private val memberMarkers = mutableMapOf<Int, Marker>()
    private val favoriteMarkers = mutableMapOf<Int, Marker>()
    private val memberPhotoBitmaps = mutableMapOf<Int, Bitmap>()
    private val memberPhotoUrls = mutableMapOf<Int, String>()
    private val memberPhotoLoadingUrls = mutableMapOf<Int, String>()
    private var currentUserMarker: Marker? = null
    private var selfPresenceSnapshot: MemberPresence? = null
    private var selfPhotoBitmap: Bitmap? = null
    private var selfPhotoUrl: String? = null
    private var selfPhotoLoadingUrl: String? = null
    private var hasAutocentered = false
    private var lastArrowHeading = Float.NaN

    private val placementBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = exitPlacementMode()
    }

    private val searchResultAdapter = SearchResultAdapter(
        onMemberClick = { presence ->
            binding.searchView.hide()
            binding.searchBar.setText(presence.fullName)
            binding.mapView.controller.animateTo(GeoPoint(presence.latitude, presence.longitude))
            viewModel.setSelectedPresence(presence)
            MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
        },
        onLocationClick = { entity ->
            binding.searchView.hide()
            binding.searchBar.setText(entity.name)
            binding.mapView.controller.animateTo(GeoPoint(entity.latitude, entity.longitude))
        },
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
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, placementBackCallback)
        setupMap()
        setupSearch()
        setupFab()
        setupGpsBanner()
        setupKeyboardInsets()
        checkAndRequestPermission()
        observeState()
    }

    private fun setupMap() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            minZoomLevel = Constants.MAP_MIN_ZOOM
            setScrollableAreaLimitDouble(
                BoundingBox(
                    Constants.MAP_MAX_SCROLL_LAT, Constants.MAP_MAX_SCROLL_LNG,
                    -Constants.MAP_MAX_SCROLL_LAT, -Constants.MAP_MAX_SCROLL_LNG,
                )
            )
            controller.setZoom(Constants.MAP_DEFAULT_ZOOM)
            controller.setCenter(GeoPoint(Constants.MAP_DEFAULT_LAT, Constants.MAP_DEFAULT_LNG))
            addMapEventsOverlay()
        }
    }

    private fun setupSearch() {
        binding.rvSearchResults.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        binding.rvSearchResults.adapter = searchResultAdapter
        binding.searchView.setupWithSearchBar(binding.searchBar)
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

    private fun MapView.addMapEventsOverlay() {
        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?) = false
            override fun longPressHelper(p: GeoPoint?) = false
        }
        overlays.add(MapEventsOverlay(receiver))
    }

    private fun setupKeyboardInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            if (viewModel.isPlacementMode.value) {
                val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                val activeMargin = dpToPx(Constants.MAP_PLACEMENT_PANEL_MARGIN_BOTTOM_ACTIVE_DP)
                setPanelBottomMargin(if (imeHeight > 0) imeHeight + activeMargin else activeMargin)
            }
            insets
        }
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
            val params = binding.fabRecenter.layoutParams as ViewGroup.MarginLayoutParams
            val offset = (12 * resources.displayMetrics.density).toInt()
            val navBottomMargin =
                (bottomNav.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            params.bottomMargin = bottomNav.height + navBottomMargin + offset
            binding.fabRecenter.layoutParams = params
        }

        binding.fabRecenter.setOnClickListener {
            viewModel.currentLocation.value?.let { loc ->
                binding.mapView.controller.animateTo(
                    GeoPoint(loc.latitude, loc.longitude),
                    Constants.MAP_AUTOCENTER_ZOOM,
                    null,
                )
            }
        }

        binding.fabAddLocation.setOnClickListener { enterPlacementMode() }

        binding.btnPlacementConfirm.setOnClickListener {
            val name = binding.etPlacementName.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                binding.tilPlacementName.error = getString(R.string.name_required)
                return@setOnClickListener
            }
            binding.tilPlacementName.error = null
            val crosshairX = binding.mapView.width / 2
            val crosshairY = binding.cardPlacementPanel.top / 2
            val geoPoint = binding.mapView.projection.fromPixels(crosshairX, crosshairY) as GeoPoint
            viewModel.saveFavoriteLocation(name, geoPoint.latitude, geoPoint.longitude)
            exitPlacementMode()
        }

        binding.btnPlacementCancel.setOnClickListener { exitPlacementMode() }
    }

    private fun enterPlacementMode() {
        binding.etPlacementName.text?.clear()
        binding.tilPlacementName.error = null
        viewModel.setPlacementMode(true)
    }

    private fun exitPlacementMode() {
        viewModel.setPlacementMode(false)
    }

    private fun applyPlacementModeViews(active: Boolean) {
        placementBackCallback.isEnabled = active
        if (active) {
            activity?.findViewById<View>(R.id.bottom_navigation)?.isVisible = false
            setPanelBottomMargin(dpToPx(Constants.MAP_PLACEMENT_PANEL_MARGIN_BOTTOM_ACTIVE_DP))
            binding.cardPlacementPanel.isVisible = true
            binding.fabRecenter.isVisible = false
            binding.fabAddLocation.isVisible = false
            binding.hsvFamilyFilters.isVisible = false
            binding.searchBar.isVisible = false
            binding.cardPlacementPanel.post {
                if (!viewModel.isPlacementMode.value) return@post
                val visibleCentreY = binding.cardPlacementPanel.top / 2f
                val mapCentreY = binding.mapView.height / 2f
                binding.ivCrosshair.translationY = visibleCentreY - mapCentreY
                binding.ivCrosshair.isVisible = true
            }
        } else {
            binding.ivCrosshair.translationY = 0f
            binding.ivCrosshair.isVisible = false
            binding.cardPlacementPanel.isVisible = false
            setPanelBottomMargin(dpToPx(Constants.MAP_PLACEMENT_PANEL_MARGIN_BOTTOM_DP))
            binding.fabRecenter.isVisible = true
            binding.fabAddLocation.isVisible = true
            binding.hsvFamilyFilters.isVisible = true
            binding.searchBar.isVisible = true
            activity?.findViewById<View>(R.id.bottom_navigation)?.isVisible = true
        }
    }

    private fun setPanelBottomMargin(px: Int) {
        (binding.cardPlacementPanel.layoutParams as? ViewGroup.MarginLayoutParams)
            ?.bottomMargin = px
        binding.cardPlacementPanel.requestLayout()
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
        val primaryColor = ContextCompat.getColor(requireContext(), R.color.primary)
        val marker = Marker(binding.mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = BitmapDrawable(resources, createPinBitmap(primaryColor, 0f, ::drawPersonInner))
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
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.isPlacementMode.collect { applyPlacementModeViews(it) } }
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
                launch { viewModel.gpsBannerState.collect { updateGpsBanner(it) } }
                launch { viewModel.isLocationSharingEnabled.collect { enabled ->
                    binding.bannerLocationSharingOff.isVisible = !enabled
                } }
                launch { viewModel.visiblePresences.collect { updateMemberMarkers(it) } }
                launch { viewModel.myFamilies.collect { buildFamilyChips(it) } }
                launch { viewModel.favoriteLocations.collect { updateFavoriteMarkers(it) } }
                launch {
                    combine(viewModel.searchResults, viewModel.searchQuery) { results, query ->
                        Pair(results, query)
                    }.collect { (results, query) ->
                        val isSearchActive = query.isNotBlank()
                        val hasResults = results.isNotEmpty()
                        binding.rvSearchResults.isVisible = isSearchActive && hasResults
                        binding.tvNoSearchResults.isVisible = isSearchActive && !hasResults
                        if (isSearchActive && !hasResults) {
                            binding.tvNoSearchResults.text = getString(R.string.map_no_results_found, query)
                        }
                        searchResultAdapter.submitList(if (isSearchActive) results else emptyList())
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
        val marker = currentUserMarker ?: return
        if (!lastArrowHeading.isNaN() && abs(heading - lastArrowHeading) < Constants.MAP_PIN_ARROW_HEADING_THRESHOLD_DEG) return
        lastArrowHeading = heading
        refreshSelfMarkerIcon()
    }

    private fun refreshSelfMarkerIcon() {
        val marker = currentUserMarker ?: return
        val primaryColor = ContextCompat.getColor(requireContext(), R.color.primary)
        val heading = lastArrowHeading.takeIf { !it.isNaN() } ?: 0f
        val photo = selfPhotoBitmap
        val drawInner: (Canvas, Paint, Float, Float, Float) -> Unit = if (photo != null) {
            { canvas, _, cx, cy, cr -> drawPhotoInner(canvas, photo, cx, cy, cr) }
        } else {
            ::drawPersonInner
        }
        marker.icon = BitmapDrawable(resources, createPinBitmap(primaryColor, heading, drawInner))
        binding.mapView.invalidate()
    }

    private fun loadSelfPhoto(photoUrl: String) {
        selfPhotoLoadingUrl = photoUrl
        Glide.with(this)
            .asBitmap()
            .load(photoUrl)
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
        val staleIds = memberMarkers.keys - presences.keys
        staleIds.forEach { id ->
            binding.mapView.overlays.remove(memberMarkers.remove(id))
            memberPhotoBitmaps.remove(id)
            memberPhotoUrls.remove(id)
            memberPhotoLoadingUrls.remove(id)
        }

        presences.forEach { (userId, presence) ->
            val latestPhotoUrl = presence.profileImageUrl
            if (memberPhotoUrls[userId] != latestPhotoUrl) {
                memberPhotoBitmaps.remove(userId)
                if (latestPhotoUrl.isNullOrBlank()) {
                    memberPhotoUrls.remove(userId)
                } else {
                    memberPhotoUrls[userId] = latestPhotoUrl
                }
            }

            val color = presence.fullName.toAvatarColor()
            val photo = memberPhotoBitmaps[userId]
            val drawInner = buildDrawInner(presence, photo)

            val existing = memberMarkers[userId]
            if (existing != null) {
                existing.position = GeoPoint(presence.latitude, presence.longitude)
                existing.icon = BitmapDrawable(resources, createPinBitmap(color, presence.rotation, drawInner))
            } else {
                val marker = Marker(binding.mapView).apply {
                    position = GeoPoint(presence.latitude, presence.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = BitmapDrawable(resources, createPinBitmap(color, presence.rotation, drawInner))
                    setOnMarkerClickListener { _, _ ->
                        viewModel.setSelectedPresence(presence)
                        MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
                        true
                    }
                }
                binding.mapView.overlays.add(marker)
                memberMarkers[userId] = marker
            }

            if (!presence.profileImageUrl.isNullOrBlank()
                && photo == null
                && memberPhotoLoadingUrls[userId] != presence.profileImageUrl
            ) {
                loadMemberPhoto(userId, presence.profileImageUrl)
            }
        }

        binding.mapView.invalidate()
    }

    private fun buildDrawInner(
        presence: MemberPresence,
        photo: Bitmap?,
    ): (Canvas, Paint, Float, Float, Float) -> Unit {
        return if (photo != null) {
            { canvas, _, cx, cy, cr -> drawPhotoInner(canvas, photo, cx, cy, cr) }
        } else {
            val initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?'
            { canvas, paint, cx, cy, cr -> drawLetterInner(canvas, paint, cx, cy, cr, initial) }
        }
    }

    private fun loadMemberPhoto(userId: Int, photoUrl: String) {
        memberPhotoLoadingUrls[userId] = photoUrl
        Glide.with(this)
            .asBitmap()
            .load(photoUrl)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    if (memberPhotoLoadingUrls[userId] == photoUrl) {
                        memberPhotoLoadingUrls.remove(userId)
                    }
                    if (memberPhotoUrls[userId] != photoUrl) return
                    memberPhotoBitmaps[userId] = resource
                    val presence = viewModel.visiblePresences.value[userId] ?: return
                    val marker = memberMarkers[userId] ?: return
                    val color = presence.fullName.toAvatarColor()
                    marker.icon = BitmapDrawable(
                        resources,
                        createPinBitmap(color, presence.rotation) { canvas, _, cx, cy, cr ->
                            drawPhotoInner(canvas, resource, cx, cy, cr)
                        }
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
        val diameter = (cr * 2).toInt().coerceAtLeast(1)
        val scaled = if (photo.width != diameter || photo.height != diameter) {
            Bitmap.createScaledBitmap(photo, diameter, diameter, true)
        } else {
            photo
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.BitmapShader(
                scaled,
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP,
            ).also { shader ->
                val matrix = android.graphics.Matrix()
                matrix.setTranslate(cx - cr, cy - cr)
                shader.setLocalMatrix(matrix)
            }
        }
        canvas.drawCircle(cx, cy, cr, paint)
    }

    private fun updateFavoriteMarkers(locations: List<FavoriteLocationEntity>) {
        val currentIds = locations.map { it.id }.toSet()
        val staleIds = favoriteMarkers.keys - currentIds
        staleIds.forEach { id -> binding.mapView.overlays.remove(favoriteMarkers.remove(id)) }

        locations.forEach { entity ->
            if (favoriteMarkers.containsKey(entity.id)) return@forEach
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

    /**
     * Square bitmap with circle at center. Arrow is pre-rotated by [arrowRotationDeg] using
     * canvas rotation so the circle+letter never rotates — only the arrow points in direction.
     * Marker.rotation must be 0 for all callers.
     */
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
        val cy = half  // circle centre is at bitmap centre

        // circle white border 
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, cy, cr + b, paint)

        // arrow drawn with rotation applied around circle centre
        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)

        // arrow white border (tip b above colored tip, sides b wider, base at circle edge)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx, cy - cr - ah - b)
            lineTo(cx - aw - b, cy - cr - b)
            lineTo(cx + aw + b, cy - cr - b)
            close()
        }, paint)

        canvas.restore()

        // colored circle
        paint.color = color
        canvas.drawCircle(cx, cy, cr, paint)

        canvas.save()
        canvas.rotate(arrowRotationDeg, cx, cy)

        // colored arrow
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
        // Body (shoulders ellipse, fits within circle bounds)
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
        if (hasLocationPermission()) viewModel.onPermissionGranted()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
        orientationSensorManager.unregister()
        locationProvider.stopUpdates()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.mapView.onDetach()
        _binding = null
        if (viewModel.isPlacementMode.value) {
            activity?.findViewById<View>(R.id.bottom_navigation)?.isVisible = true
        }
        hasAutocentered = false
        lastArrowHeading = Float.NaN
    }
}
