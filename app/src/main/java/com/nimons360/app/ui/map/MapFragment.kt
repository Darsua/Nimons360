package com.nimons360.app.ui.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.nimons360.app.R
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.databinding.FragmentMapBinding
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.LocationProvider
import com.nimons360.app.util.OrientationSensorManager
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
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
    private var currentUserMarker: Marker? = null
    private var selfPresenceSnapshot: MemberPresence? = null

    private val searchResultAdapter = SearchResultAdapter { presence ->
        binding.searchView.hide()
        binding.searchBar.setText(presence.fullName)
        binding.mapView.controller.animateTo(GeoPoint(presence.latitude, presence.longitude))
        viewModel.setSelectedPresence(presence)
        MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
    }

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
        setupMap()
        setupSearch()
        setupFab()
        setupGpsBanner()
        checkAndRequestPermission()
        observeState()
    }

    private fun setupMap() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(-6.8915, 107.6107))
            addMapEventsOverlay()
        }
    }

    private fun setupSearch() {
        binding.rvSearchResults.adapter = searchResultAdapter
        binding.searchView.setupWithSearchBar(binding.searchBar)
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
            override fun longPressHelper(p: GeoPoint?): Boolean {
                p ?: return false
                showNameLocationDialog(p)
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
                binding.mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude))
            }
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
        val marker = Marker(binding.mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = BitmapDrawable(resources, createUserBitmap())
            infoWindow = null
            setOnMarkerClickListener { _, _ ->
                selfPresenceSnapshot?.let { presence ->
                    viewModel.setSelectedPresence(presence.copy(fullName = getString(R.string.map_me)))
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
                launch { viewModel.currentLocation.collect { onLocationChanged() } }
                launch { viewModel.compassHeading.collect { heading -> updateUserMarkerHeading(heading) } }
                launch { viewModel.selfPresence.collect { selfPresenceSnapshot = it } }
                launch { viewModel.isGpsEnabled.collect { enabled -> binding.bannerGpsOff.isVisible = !enabled } }
                launch { viewModel.visiblePresences.collect { updateMemberMarkers(it) } }
                launch { viewModel.myFamilies.collect { buildFamilyChips(it) } }
                launch { viewModel.favoriteLocations.collect { updateFavoriteMarkers(it) } }
                launch {
                    combine(viewModel.visiblePresences, viewModel.searchQuery) { presences, query ->
                        Pair(presences.values.toList(), query)
                    }.collect { (results, query) ->
                        val isSearchActive = query.isNotBlank()
                        val hasResults = results.isNotEmpty()
                        binding.rvSearchResults.isVisible = isSearchActive && hasResults
                        binding.tvNoSearchResults.isVisible = isSearchActive && !hasResults
                        if (isSearchActive && !hasResults) {
                            binding.tvNoSearchResults.text = getString(
                                R.string.map_no_members_found,
                                query,
                            )
                        }
                        if (isSearchActive) searchResultAdapter.submitList(results)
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
    }

    private fun updateUserMarkerHeading(heading: Float) {
        currentUserMarker?.apply {
            rotation = -heading  // osmdroid rotates clockwise; negate to align with compass azimuth
            binding.mapView.invalidate()
        }
    }

    private fun updateMemberMarkers(presences: Map<Int, MemberPresence>) {
        val staleIds = memberMarkers.keys - presences.keys
        staleIds.forEach { id ->
            binding.mapView.overlays.remove(memberMarkers.remove(id))
        }

        presences.forEach { (userId, presence) ->
            val existing = memberMarkers[userId]
            if (existing != null) {
                existing.position = GeoPoint(presence.latitude, presence.longitude)
                existing.rotation = -presence.rotation
            } else {
                val marker = Marker(binding.mapView).apply {
                    position = GeoPoint(presence.latitude, presence.longitude)
                    rotation = -presence.rotation
                    // Circle center is at (arrowH + circleSize/2) within the (circleSize + arrowH) tall bitmap
                    setAnchor(Marker.ANCHOR_CENTER, 26f / 44f)
                    icon = BitmapDrawable(
                        resources,
                        createMemberBitmap(
                            initial = presence.fullName.firstOrNull()?.uppercaseChar() ?: '?',
                            color = presence.fullName.toAvatarColor(),
                        )
                    )
                    setOnMarkerClickListener { _, _ ->
                        viewModel.setSelectedPresence(presence)
                        MemberInfoBottomSheet().show(childFragmentManager, MemberInfoBottomSheet.TAG)
                        true
                    }
                }
                binding.mapView.overlays.add(marker)
                memberMarkers[userId] = marker
            }
        }

        binding.mapView.invalidate()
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
                    showDeleteFavoriteDialog(entity)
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

        // Check AFTER all chips are in the group so ChipGroup tracks exclusivity correctly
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

    private fun showNameLocationDialog(point: GeoPoint) {
        val input = EditText(requireContext()).apply {
            hint = getString(R.string.map_location_name_hint)
            setPadding(48, 24, 48, 8)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.map_name_this_location)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.map_save_location) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    viewModel.saveFavoriteLocation(name, point.latitude, point.longitude)
                }
            }
            .show()
    }

    private fun showDeleteFavoriteDialog(entity: FavoriteLocationEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(entity.name)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.map_delete_favorite) { _, _ ->
                viewModel.deleteFavoriteLocation(entity)
            }
            .show()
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

    private fun createUserBitmap(): Bitmap {
        val size = dpToPx(40)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Circle background
        paint.color = ContextCompat.getColor(requireContext(), R.color.primary)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)

        // Arrow pointing up (north); rotation is applied via Marker.rotation
        paint.color = ContextCompat.getColor(requireContext(), R.color.on_primary)
        val half = size / 2f
        val arrowPath = android.graphics.Path().apply {
            moveTo(half, size * 0.15f)
            lineTo(size * 0.35f, size * 0.72f)
            lineTo(half, size * 0.58f)
            lineTo(size * 0.65f, size * 0.72f)
            close()
        }
        canvas.drawPath(arrowPath, paint)

        return bitmap
    }

    private fun createMemberBitmap(initial: Char, color: Int): Bitmap {
        val circleSize = dpToPx(36)
        val arrowH = dpToPx(8)
        val arrowHalfW = dpToPx(5)
        val width = circleSize
        val height = circleSize + arrowH

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cx = width / 2f
        val cy = arrowH + circleSize / 2f

        paint.color = color

        val arrowPath = android.graphics.Path().apply {
            moveTo(cx, 0f)
            lineTo(cx - arrowHalfW, arrowH.toFloat())
            lineTo(cx + arrowHalfW, arrowH.toFloat())
            close()
        }
        canvas.drawPath(arrowPath, paint)
        canvas.drawCircle(cx, cy, circleSize / 2f, paint)

        paint.color = 0xFFFFFFFF.toInt()
        paint.textSize = circleSize * 0.42f
        paint.textAlign = Paint.Align.CENTER
        val textY = cy - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(initial.toString(), cx, textY, paint)

        return bitmap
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
    }
}
