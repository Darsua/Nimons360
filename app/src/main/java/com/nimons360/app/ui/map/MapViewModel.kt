package com.nimons360.app.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.NotificationRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.MemberPresence
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.domain.model.User
import com.nimons360.app.util.BatteryInfoProvider
import com.nimons360.app.util.CustomPinManager
import com.nimons360.app.util.LivePresenceManager
import com.nimons360.app.util.LocationProvider
import com.nimons360.app.util.NetworkObserver
import com.nimons360.app.util.OrientationSensorManager
import com.nimons360.app.util.PhotoStorageHelper
import com.nimons360.app.util.PreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class MapEvent {
    data class ShowMessage(val message: String) : MapEvent()
}

@HiltViewModel
class MapViewModel @Inject constructor(
    private val livePresenceManager: LivePresenceManager,
    private val locationProvider: LocationProvider,
    private val orientationSensorManager: OrientationSensorManager,
    private val batteryInfoProvider: BatteryInfoProvider,
    private val networkObserver: NetworkObserver,
    private val userRepository: UserRepository,
    private val favoriteLocationDao: FavoriteLocationDao,
    private val familyRepository: FamilyRepository,
    private val notificationRepository: NotificationRepository,
    private val preferencesManager: PreferencesManager,
    private val photoStorageHelper: PhotoStorageHelper,
    customPinManager: CustomPinManager,
) : ViewModel() {

    private val _events = MutableSharedFlow<MapEvent>()
    val events: SharedFlow<MapEvent> = _events.asSharedFlow()

    val currentLocation = locationProvider.location
    val compassHeading = orientationSensorManager.heading

    val gpsBannerState: StateFlow<GpsBannerState> = combine(
        locationProvider.isGpsEnabled,
        locationProvider.location,
    ) { enabled, location ->
        when {
            enabled -> GpsBannerState.Hidden
            location == null -> GpsBannerState.OffNoLocation
            else -> GpsBannerState.OffHasLocation
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GpsBannerState.Hidden)

    val favoriteLocations: StateFlow<List<FavoriteLocationEntity>> = favoriteLocationDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isLocationSharingEnabled: StateFlow<Boolean> = preferencesManager.isLocationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val selectedCustomPinPath: StateFlow<String?> = customPinManager.selectedPinId
        .map { pinId -> customPinManager.downloadedFile(pinId)?.absolutePath }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _currentUser = userRepository.currentUser

    val selfPresence: StateFlow<MemberPresence?> = combine(
        _currentUser,
        locationProvider.location,
        orientationSensorManager.heading,
        batteryInfoProvider.state,
        networkObserver.networkType,
    ) { user, location, heading, battery, networkType ->
        if (user == null || location == null) null
        else MemberPresence(
            userId = user.id,
            email = user.email,
            fullName = user.fullName,
            latitude = location.latitude,
            longitude = location.longitude,
            rotation = heading,
            batteryLevel = battery.level,
            isCharging = battery.isCharging,
            internetStatus = if (networkType == "wifi") "wifi" else "mobile",
            lastSeenAtMs = System.currentTimeMillis(),
            profileImageUrl = user.profileImageUrl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _myFamilies = MutableStateFlow<List<MyFamily>>(emptyList())
    val myFamilies: StateFlow<List<MyFamily>> = _myFamilies.asStateFlow()

    private val _selectedFamilyId = MutableStateFlow<Int?>(null)
    val selectedFamilyId: StateFlow<Int?> = _selectedFamilyId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _uiState = MutableStateFlow<MapUiState>(MapUiState.Loading)
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private val _selectedPresence = MutableStateFlow<MemberPresence?>(null)
    val selectedPresence: StateFlow<MemberPresence?> = _selectedPresence.asStateFlow()

    val visiblePresences: StateFlow<Map<Int, MemberPresence>> = combine(
        livePresenceManager.memberPresences,
        _selectedFamilyId,
        _myFamilies,
        _currentUser,
    ) { presences, selectedId, families, currentUser ->
        val withLocation = presences.filter { (userId, presence) ->
            userId != currentUser?.id &&
                (presence.latitude != 0.0 || presence.longitude != 0.0)
        }
        if (selectedId == null) withLocation
        else {
            val family = families.find { it.id == selectedId }
            if (family == null) withLocation
            else withLocation.filter { (_, p) -> family.memberAvatars.any { it.name == p.fullName } }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val searchResults: StateFlow<List<SearchResult>> = combine(
        visiblePresences,
        favoriteLocations,
        _searchQuery,
    ) { presences, locations, query ->
        val normalizedQuery = query.trim()
        val matchedMembers = presences.values
            .asSequence()
            .filter { presence ->
                normalizedQuery.isBlank() ||
                    presence.fullName.contains(normalizedQuery, ignoreCase = true) ||
                    presence.email.contains(normalizedQuery, ignoreCase = true)
            }
            .map { presence ->
                SearchMember(
                    userId = presence.userId,
                    fullName = presence.fullName,
                    email = presence.email,
                    profileImageUrl = presence.profileImageUrl,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.fullName })
            .toList()
        val matchedLocations = locations
            .asSequence()
            .filter { location ->
                normalizedQuery.isBlank() ||
                    location.name.contains(normalizedQuery, ignoreCase = true)
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .toList()
        buildList {
            if (matchedMembers.isNotEmpty()) {
                add(SearchResult.Header("Members"))
                matchedMembers.forEach { member -> add(SearchResult.Member(member)) }
            }
            if (matchedLocations.isNotEmpty()) {
                add(SearchResult.Header("Saved Locations"))
                matchedLocations.forEach { location -> add(SearchResult.Location(location)) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        livePresenceManager.start()
        loadMyFamilies()
        loadCurrentUser()
        observeSelectedPresence()
    }

    private fun observeSelectedPresence() {
        viewModelScope.launch {
            combine(
                livePresenceManager.memberPresences,
                selfPresence,
            ) { members, self -> members to self }
                .collect { (members, self) ->
                    val selected = _selectedPresence.value ?: return@collect
                    val latest = if (selected.isSelf) {
                        self?.copy(isSelf = true)
                    } else {
                        members[selected.userId]
                    }
                    if (latest != null) _selectedPresence.value = latest
                }
        }
    }

    private fun loadMyFamilies() {
        viewModelScope.launch {
            familyRepository.getMyFamilies().onSuccess { _myFamilies.value = it }
        }
    }

    private fun loadCurrentUser() {
        viewModelScope.launch {
            userRepository.getMe()
        }
    }

    fun onPermissionGranted() {
        _uiState.value = MapUiState.Ready
    }

    fun onPermissionDenied() {
        _uiState.value = MapUiState.PermissionDenied
    }

    fun selectFamily(familyId: Int?) {
        _selectedFamilyId.value = familyId
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun saveFavoriteLocation(
        name: String,
        lat: Double,
        lng: Double,
        description: String,
        bitmaps: List<android.graphics.Bitmap>,
    ) {
        viewModelScope.launch {
            // Insert first to get the auto-generated id
            val entity = FavoriteLocationEntity(
                name = name,
                latitude = lat,
                longitude = lng,
                description = description,
            )
            favoriteLocationDao.insert(entity)
            // Retrieve the inserted entity to get its real id, then save photos
            val inserted = favoriteLocationDao.getLatest() ?: return@launch
            if (bitmaps.isNotEmpty()) {
                val paths = bitmaps.map { bmp ->
                    photoStorageHelper.savePhoto(inserted.id, bmp)
                }
                favoriteLocationDao.update(inserted.copy(photoPaths = paths))
            }
        }
    }

    fun updateFavoriteLocation(
        entity: FavoriteLocationEntity,
        newName: String,
        newLat: Double,
        newLng: Double,
        newDescription: String,
        newBitmaps: List<android.graphics.Bitmap>,
        keptPaths: List<String>,
    ) {
        viewModelScope.launch {
            val removedPaths = entity.photoPaths - keptPaths.toSet()
            photoStorageHelper.deletePhotos(removedPaths)
            val newPaths = newBitmaps.map { bmp ->
                photoStorageHelper.savePhoto(entity.id, bmp)
            }
            favoriteLocationDao.update(
                entity.copy(
                    name = newName,
                    latitude = newLat,
                    longitude = newLng,
                    description = newDescription,
                    photoPaths = keptPaths + newPaths,
                )
            )
        }
    }

    fun deleteFavoriteLocation(entity: FavoriteLocationEntity) {
        viewModelScope.launch {
            photoStorageHelper.deletePhotos(entity.photoPaths)
            favoriteLocationDao.delete(entity)
        }
    }

    fun setSelectedPresence(presence: MemberPresence?) {
        _selectedPresence.value = when {
            presence == null -> null
            presence.isSelf -> selfPresence.value?.copy(isSelf = true) ?: presence
            else -> livePresenceManager.memberPresences.value[presence.userId] ?: presence
        }
    }

    private val _selectedFavoriteLocation = MutableStateFlow<FavoriteLocationEntity?>(null)
    val selectedFavoriteLocation: StateFlow<FavoriteLocationEntity?> = _selectedFavoriteLocation.asStateFlow()

    fun setSelectedFavoriteLocation(entity: FavoriteLocationEntity?) {
        _selectedFavoriteLocation.value = entity
    }

    fun sendBroadcast(familyId: Int, message: String) {
        viewModelScope.launch {
            notificationRepository.sendFamilyNotification(familyId, message)
                .onSuccess { _events.emit(MapEvent.ShowMessage("Broadcast sent!")) }
                .onFailure { _events.emit(MapEvent.ShowMessage(it.message ?: "Failed to send broadcast")) }
        }
    }

    fun sendGreeting(familyId: Int, targetUserId: Int, message: String) {
        viewModelScope.launch {
            notificationRepository.sendGreetingToFamilyMember(familyId, targetUserId, message)
                .onSuccess { _events.emit(MapEvent.ShowMessage("Greeting sent!")) }
                .onFailure { _events.emit(MapEvent.ShowMessage(it.message ?: "Failed to send greeting")) }
        }
    }

    val currentGpsLocation: android.location.Location?
        get() = locationProvider.location.value
}
