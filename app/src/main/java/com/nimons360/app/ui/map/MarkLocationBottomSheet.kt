package com.nimons360.app.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.widget.doOnTextChanged
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetMarkLocationBinding
import com.nimons360.app.util.expandForLandscape
import com.yalantis.ucrop.UCrop
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MarkLocationBottomSheet : BottomSheetDialogFragment() {

    companion object {
        const val TAG = "MarkLocationBottomSheet"
        private const val ARG_LAT = "lat"
        private const val ARG_LNG = "lng"
        private const val ARG_USE_CURRENT = "useCurrentLocation"
        private const val ARG_ENTITY_ID = "entityId"
        private const val MAX_PHOTOS = 5
        private const val MAX_CROP_DIMENSION_PX = 2048
        private const val STATE_PHOTO_PATHS = "photoPaths"
        private const val STATE_KEPT_PATHS = "keptPaths"

        fun newInstance(lat: Double, lng: Double, useCurrentLocation: Boolean) =
            MarkLocationBottomSheet().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, lat)
                    putDouble(ARG_LNG, lng)
                    putBoolean(ARG_USE_CURRENT, useCurrentLocation)
                    putInt(ARG_ENTITY_ID, -1)
                }
            }

        fun editInstance(entityId: Int, lat: Double, lng: Double, name: String, description: String) =
            MarkLocationBottomSheet().apply {
                arguments = Bundle().apply {
                    putDouble(ARG_LAT, lat)
                    putDouble(ARG_LNG, lng)
                    putBoolean(ARG_USE_CURRENT, false)
                    putInt(ARG_ENTITY_ID, entityId)
                    putString("name", name)
                    putString("description", description)
                }
            }
    }

    private var _binding: BottomSheetMarkLocationBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels(ownerProducer = { requireParentFragment() })

    private val pendingBitmaps = mutableListOf<Bitmap>()
    private val pendingPhotoPaths = mutableListOf<String>()
    private val keptPaths = mutableListOf<String>()
    private lateinit var photoAdapter: LocationPhotoAdapter

    private var cameraOutputUri: Uri? = null
    private var isCurrentLocationApplied = false
    private var currentLat = 0.0
    private var currentLng = 0.0

    private val isEditMode get() = (arguments?.getInt(ARG_ENTITY_ID, -1) ?: -1) != -1

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraOutputUri?.let { launchUCrop(it) }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { launchUCrop(it) }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) launchCamera() }

    private val galleryPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) pickImage.launch("image/*") }

    private val cropResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == AppCompatActivity.RESULT_OK) {
            val uri = UCrop.getOutput(result.data ?: return@registerForActivityResult) ?: return@registerForActivityResult
            val bitmap = BitmapFactory.decodeStream(
                requireContext().contentResolver.openInputStream(uri)
            ) ?: return@registerForActivityResult
            val photoPath = uri.path ?: return@registerForActivityResult
            pendingPhotoPaths.add(photoPath)
            photoAdapter.addBitmap(bitmap)
            updatePhotoCounter()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BottomSheetMarkLocationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val argLat = arguments?.getDouble(ARG_LAT, 0.0) ?: 0.0
        val argLng = arguments?.getDouble(ARG_LNG, 0.0) ?: 0.0
        val useCurrentLocation = arguments?.getBoolean(ARG_USE_CURRENT, false) ?: false

        currentLat = argLat
        currentLng = argLng

        setupPhotoRecycler()
        restorePhotoState(savedInstanceState)

        binding.etLatitude.setText("%.5f".format(argLat))
        binding.etLongitude.setText("%.5f".format(argLng))
        binding.tilLatitude.isEnabled = false
        binding.tilLongitude.isEnabled = false

        if (isEditMode) {
            binding.tvSheetTitle.text = getString(R.string.map_edit_location)
            binding.chipUseLocation.visibility = android.view.View.GONE
            if (savedInstanceState == null) prefillEditMode()
        } else if (useCurrentLocation) {
            applyCurrentLocation()
            binding.chipUseLocation.isClickable = false
            binding.chipUseLocation.isFocusable = false
        } else {
            binding.chipUseLocation.setOnClickListener {
                if (isCurrentLocationApplied) {
                    currentLat = argLat
                    currentLng = argLng
                    binding.etLatitude.setText("%.5f".format(argLat))
                    binding.etLongitude.setText("%.5f".format(argLng))
                    resetChip()
                } else {
                    val loc = viewModel.currentGpsLocation
                    if (loc != null) {
                        currentLat = loc.latitude
                        currentLng = loc.longitude
                        binding.etLatitude.setText("%.5f".format(loc.latitude))
                        binding.etLongitude.setText("%.5f".format(loc.longitude))
                        applyCurrentLocation()
                    }
                }
            }
        }

        binding.btnSave.setOnClickListener { onSaveClicked() }
        binding.btnCancel.setOnClickListener { dismiss() }
        binding.btnClose.setOnClickListener { dismiss() }

        updatePhotoCounter()

        binding.etDescription.doOnTextChanged { text, _, _, _ ->
            binding.tvDescriptionCount.text = "${text?.length ?: 0}/200"
        }
        binding.tvDescriptionCount.text = "${binding.etDescription.text?.length ?: 0}/200"
    }

    private fun setupPhotoRecycler() {
        photoAdapter = LocationPhotoAdapter(
            bitmaps = pendingBitmaps,
            onRemove = { index ->
                if (isEditMode && index < keptPaths.size) keptPaths.removeAt(index)
                if (index in pendingPhotoPaths.indices) pendingPhotoPaths.removeAt(index)
                photoAdapter.removeBitmap(index)
                updatePhotoCounter()
            },
            onAddClick = { showPhotoSourceDialog() },
            onPhotoClick = { index -> showPhotoPreview(index) },
            maxPhotos = MAX_PHOTOS,
        )
        binding.rvPhotos.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.rvPhotos.adapter = photoAdapter
    }

    private fun updatePhotoCounter() {
        binding.tvPhotoCount.text = "${pendingBitmaps.size}/$MAX_PHOTOS"
    }

    private fun showPhotoSourceDialog() {
        if (pendingBitmaps.size >= MAX_PHOTOS) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.map_add_photo)
            .setItems(arrayOf(
                getString(R.string.profile_camera),
                getString(R.string.profile_gallery),
            )) { _, which ->
                when (which) {
                    0 -> checkCameraAndLaunch()
                    1 -> launchGallery()
                }
            }
            .show()
    }

    private fun checkCameraAndLaunch() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val tempFile = File(requireContext().cacheDir, "cam_${System.currentTimeMillis()}.jpg")
        cameraOutputUri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            tempFile,
        )
        takePicture.launch(cameraOutputUri)
    }

    private fun launchGallery() {
        val storagePerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            Manifest.permission.READ_MEDIA_IMAGES
        else
            Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(requireContext(), storagePerm) == PackageManager.PERMISSION_GRANTED) {
            pickImage.launch("image/*")
        } else {
            galleryPermissionLauncher.launch(storagePerm)
        }
    }

    private fun prefillEditMode() {
        val entity = viewModel.selectedFavoriteLocation.value ?: return
        binding.etName.setText(arguments?.getString("name") ?: entity.name)
        binding.etDescription.setText(arguments?.getString("description") ?: entity.description)
        keptPaths.addAll(entity.photoPaths)
        pendingPhotoPaths.addAll(entity.photoPaths)
        keptPaths.forEach { path ->
            BitmapFactory.decodeFile(path)?.let { bmp -> photoAdapter.addBitmap(bmp) }
        }
    }

    private fun restorePhotoState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        pendingPhotoPaths.addAll(savedInstanceState.getStringArrayList(STATE_PHOTO_PATHS).orEmpty())
        keptPaths.addAll(savedInstanceState.getStringArrayList(STATE_KEPT_PATHS).orEmpty())
        pendingPhotoPaths.forEach { path ->
            BitmapFactory.decodeFile(path)?.let(photoAdapter::addBitmap)
        }
        updatePhotoCounter()
    }

    private fun applyCurrentLocation() {
        isCurrentLocationApplied = true
        binding.chipUseLocation.setBackgroundResource(R.drawable.bg_chip_active)
        binding.ivChipIcon.setColorFilter(
            ContextCompat.getColor(requireContext(), R.color.on_secondary_container)
        )
        binding.tvChipLabel.setTextColor(
            ContextCompat.getColor(requireContext(), R.color.on_secondary_container)
        )
        val isLastKnown = viewModel.gpsBannerState.value == GpsBannerState.OffHasLocation
        binding.tvChipLabel.text = getString(
            if (isLastKnown) R.string.map_last_known_location_applied
            else R.string.map_current_location_applied
        )
    }

    private fun resetChip() {
        isCurrentLocationApplied = false
        binding.chipUseLocation.setBackgroundResource(R.drawable.bg_chip_static)
        binding.ivChipIcon.setColorFilter(
            ContextCompat.getColor(requireContext(), R.color.on_surface_variant)
        )
        binding.tvChipLabel.setTextColor(
            ContextCompat.getColor(requireContext(), R.color.on_surface_variant)
        )
        binding.tvChipLabel.text = getString(R.string.map_use_current_location)
    }

    private fun launchUCrop(source: Uri) {
        val dest = Uri.fromFile(File(requireContext().cacheDir, "crop_${System.currentTimeMillis()}.jpg"))
        val primary = ContextCompat.getColor(requireContext(), R.color.primary)
        val intent = UCrop.of(source, dest)
            .withMaxResultSize(MAX_CROP_DIMENSION_PX, MAX_CROP_DIMENSION_PX)
            .withOptions(UCrop.Options().apply {
                setCompressionQuality(85)
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setToolbarColor(primary)
                setToolbarWidgetColor(android.graphics.Color.WHITE)
                setActiveControlsWidgetColor(
                    ContextCompat.getColor(requireContext(), R.color.secondary_container)
                )
                setToolbarTitle(getString(R.string.map_add_photo))
                setFreeStyleCropEnabled(true)
            })
            .getIntent(requireContext())
        cropResult.launch(intent)
    }

    private fun showPhotoPreview(index: Int) {
        if (index !in pendingPhotoPaths.indices) return
        PhotoPreviewDialog.newInstance(
            photoPaths = pendingPhotoPaths,
            initialIndex = index,
        ).show(childFragmentManager, PhotoPreviewDialog.TAG)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList(STATE_PHOTO_PATHS, ArrayList(pendingPhotoPaths))
        outState.putStringArrayList(STATE_KEPT_PATHS, ArrayList(keptPaths))
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.expandForLandscape()
    }

    private fun onSaveClicked() {
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val latStr = binding.etLatitude.text?.toString()?.trim().orEmpty()
        val lngStr = binding.etLongitude.text?.toString()?.trim().orEmpty()

        if (name.isEmpty()) {
            binding.tilName.error = getString(R.string.map_name_required)
            return
        }
        binding.tilName.error = null

        val lat = latStr.toDoubleOrNull()
        val lng = lngStr.toDoubleOrNull()
        if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            binding.tilLatitude.error = getString(R.string.map_invalid_coords)
            binding.tilLongitude.error = getString(R.string.map_invalid_coords)
            return
        }
        binding.tilLatitude.error = null
        binding.tilLongitude.error = null

        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        if (isEditMode) {
            val entity = viewModel.selectedFavoriteLocation.value ?: return
            val newBitmaps = pendingBitmaps.drop(keptPaths.size)
            viewModel.updateFavoriteLocation(
                entity = entity,
                newName = name,
                newLat = lat,
                newLng = lng,
                newDescription = description,
                newBitmaps = newBitmaps,
                keptPaths = keptPaths.toList(),
            )
        } else {
            viewModel.saveFavoriteLocation(
                name = name,
                lat = lat,
                lng = lng,
                description = description,
                bitmaps = pendingBitmaps.toList(),
            )
        }
        dismiss()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
