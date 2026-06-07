package com.nimons360.app.util

import com.nimons360.app.data.local.TokenManager
import com.nimons360.app.data.repository.LocationHistoryRepository
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.LiveBadge
import com.nimons360.app.domain.model.MemberPresence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LivePresenceManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val tokenManager: TokenManager,
    private val networkObserver: NetworkObserver,
    private val userRepository: UserRepository,
    private val locationProvider: LocationProvider,
    private val orientationSensorManager: OrientationSensorManager,
    private val batteryInfoProvider: BatteryInfoProvider,
    private val preferencesManager: PreferencesManager,
    private val locationHistoryRepository: LocationHistoryRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _liveFamilyBadges = MutableStateFlow<Map<Int, LiveBadge>>(emptyMap())
    val liveFamilyBadges: StateFlow<Map<Int, LiveBadge>> = _liveFamilyBadges.asStateFlow()

    private val _memberPresences = MutableStateFlow<Map<Int, MemberPresence>>(emptyMap())
    val memberPresences: StateFlow<Map<Int, MemberPresence>> = _memberPresences.asStateFlow()

    @Volatile private var isLocationSharingEnabled = true

    init {
        scope.launch {
            preferencesManager.isLocationSharingEnabled.collect { enabled ->
                isLocationSharingEnabled = enabled
            }
        }
        scope.launch {
            userRepository.currentUser.collect { user ->
                if (user != null && user.fullName.isNotBlank()) {
                    currentUserName = user.fullName
                }
            }
        }
    }

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var isStarted = false
    @Volatile private var isConnecting = false
    @Volatile private var isLocationTrackingActive = false
    @Volatile private var broadcastingFamilyId: Int? = null
    @Volatile private var broadcastingStartedAtMs: Long? = null
    @Volatile private var currentUserName: String = "User"
    @Volatile private var didRequestCurrentUser = false

    private var senderJob: Job? = null
    private var heartbeatJob: Job? = null
    private var cleanupJob: Job? = null
    private var reconnectJob: Job? = null

    fun start() {
        isStarted = true
        loadCurrentUserNameIfNeeded()
        connectWebSocket()
    }

    fun startLocationTracking() {
        isLocationTrackingActive = true
        start()
        sendPresenceUpdate()
    }

    fun stopLocationTracking() {
        if (!isLocationTrackingActive) return
        isLocationTrackingActive = false
        sendPresenceUpdate()
    }

    fun stop() {
        isStarted = false
        isConnecting = false
        isLocationTrackingActive = false
        broadcastingFamilyId = null
        broadcastingStartedAtMs = null
        currentUserName = "User"
        didRequestCurrentUser = false
        reconnectJob?.cancel()
        reconnectJob = null
        val socket = webSocket
        webSocket = null
        socket?.close(NORMAL_CLOSURE_CODE, "Presence stopped")
        clearSocketLoops()
        _memberPresences.value = emptyMap()
        _liveFamilyBadges.value = emptyMap()
    }

    private fun loadCurrentUserNameIfNeeded() {
        if (didRequestCurrentUser) return
        didRequestCurrentUser = true
        scope.launch {
            userRepository.getMe()
                .onSuccess { user ->
                    if (user.fullName.isNotBlank()) currentUserName = user.fullName
                }
                .onFailure { didRequestCurrentUser = false }
        }
    }

    fun setBroadcastingState(familyId: Int, active: Boolean) {
        if (active) {
            broadcastingFamilyId = familyId
            if (broadcastingStartedAtMs == null) broadcastingStartedAtMs = System.currentTimeMillis()
        } else if (broadcastingFamilyId == familyId) {
            broadcastingFamilyId = null
            broadcastingStartedAtMs = null
        }
        start()
        sendPresenceUpdate()
    }

    private fun connectWebSocket() {
        if (!isStarted || isConnecting || webSocket != null) return
        if (!networkObserver.isConnected()) { scheduleReconnect(); return }
        val token = tokenManager.getToken()
        if (token.isNullOrBlank()) { scheduleReconnect(); return }

        isConnecting = true
        val request = Request.Builder()
            .url(Constants.WS_URL)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!isStarted || this@LivePresenceManager.webSocket !== webSocket) {
                    webSocket.close(NORMAL_CLOSURE_CODE, "Presence stopped")
                    return
                }
                isConnecting = false
                startSenderLoop()
                startHeartbeatLoop()
                startCleanupLoop()
                sendPresenceUpdate()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingMessage(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (clearSocketAndLoops(webSocket)) {
                    isConnecting = false
                    scheduleReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (clearSocketAndLoops(webSocket)) {
                    isConnecting = false
                    scheduleReconnect()
                }
            }
        })
    }

    private fun startSenderLoop() {
        senderJob?.cancel()
        senderJob = scope.launch {
            while (isStarted && webSocket != null) {
                sendPresenceUpdate()
                kotlinx.coroutines.delay(Constants.WS_PRESENCE_INTERVAL_MS)
            }
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isStarted && webSocket != null) {
                sendPing()
                kotlinx.coroutines.delay(Constants.WS_PING_INTERVAL_MS)
            }
        }
    }

    private fun startCleanupLoop() {
        cleanupJob?.cancel()
        cleanupJob = scope.launch {
            while (isStarted) {
                val now = System.currentTimeMillis()

                val freshBadges = _liveFamilyBadges.value.filterValues {
                    now - it.lastSeenAtMs <= Constants.WS_OFFLINE_THRESHOLD_MS
                }
                if (freshBadges.size != _liveFamilyBadges.value.size) {
                    _liveFamilyBadges.value = freshBadges
                }

                val freshPresences = _memberPresences.value.filterValues {
                    now - it.lastSeenAtMs <= Constants.WS_OFFLINE_THRESHOLD_MS
                }
                if (freshPresences.size != _memberPresences.value.size) {
                    _memberPresences.value = freshPresences
                }

                kotlinx.coroutines.delay(Constants.WS_CLEANUP_INTERVAL_MS)
            }
        }
    }

    private fun scheduleReconnect() {
        if (!isStarted || reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            kotlinx.coroutines.delay(Constants.WS_RECONNECT_DELAY_MS)
            reconnectJob = null
            connectWebSocket()
        }
    }

    private fun clearSocketAndLoops(closedSocket: WebSocket): Boolean {
        if (webSocket !== closedSocket) return false
        webSocket = null
        clearSocketLoops()
        return true
    }

    private fun clearSocketLoops() {
        senderJob?.cancel()
        senderJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        cleanupJob?.cancel()
        cleanupJob = null
    }

    private fun sendPresenceUpdate() {
        val socket = webSocket ?: return
        val location = if (isLocationTrackingActive && isLocationSharingEnabled) {
            locationProvider.location.value
        } else {
            null
        }

        // Save to history for analytics
        location?.let {
            scope.launch {
                val userId = userRepository.currentUser.value?.id ?: 0
                locationHistoryRepository.saveLocation(userId, it.latitude, it.longitude, System.currentTimeMillis())
            }
        }

        val familyId = broadcastingFamilyId
        val battery = batteryInfoProvider.state.value

        val streamingObject = JSONObject().apply {
            put("active", familyId != null)
            put("familyId", familyId ?: JSONObject.NULL)
            put(
                "startedAt",
                broadcastingStartedAtMs?.let { Instant.ofEpochMilli(it).toString() }
                    ?: JSONObject.NULL,
            )
        }

        val envelope = JSONObject().apply {
            put("type", "update_presence")
            put("payload", JSONObject().apply {
                put("name", currentUserName)
                put("latitude", location?.latitude ?: 0.0)
                put("longitude", location?.longitude ?: 0.0)
                put("rotation", orientationSensorManager.heading.value.toDouble())
                put("batteryLevel", battery.level)
                put("isCharging", battery.isCharging)
                put("internetStatus", resolveInternetStatus())
                put("metadata", JSONObject().apply { put("streaming", streamingObject) })
            })
            put("timestamp", Instant.now().toString())
        }

        socket.send(envelope.toString())
    }

    private fun sendPing() {
        val socket = webSocket ?: return
        val envelope = JSONObject().apply {
            put("type", "ping")
            put("payload", JSONObject())
            put("timestamp", Instant.now().toString())
        }
        socket.send(envelope.toString())
    }

    private fun resolveInternetStatus(): String {
        val type = networkObserver.getNetworkType()
        return if (type == "wifi") "wifi" else "mobile"
    }

    private fun handleIncomingMessage(raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (root.optString("type")) {
            "member_presence_updated" -> handlePresenceUpdate(root)
            "pong" -> Unit
        }
    }

    private fun handlePresenceUpdate(root: JSONObject) {
        val payload = root.optJSONObject("payload") ?: return
        val now = System.currentTimeMillis()

        val broadcasterName = payload.optString("fullName").ifBlank { payload.optString("name") }
        val userId = payload.optInt("userId", -1).takeIf { it > 0 }
        val avatarTimestampMs = root.optString("timestamp")
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: now
        val avatarVersion = currentAvatarCacheVersion(avatarTimestampMs)

        if (userId != null) {
            val presence = MemberPresence(
                userId = userId,
                email = payload.optString("email"),
                fullName = broadcasterName,
                latitude = payload.optDouble("latitude", 0.0),
                longitude = payload.optDouble("longitude", 0.0),
                rotation = payload.optDouble("rotation", 0.0).toFloat(),
                batteryLevel = payload.optInt("batteryLevel", 0),
                isCharging = payload.optBoolean("isCharging", false),
                internetStatus = payload.optString("internetStatus", "mobile"),
                lastSeenAtMs = now,
                profileImageUrl = payload.optString("profileImageUrl")
                    .toVersionedAvatarUrl(avatarVersion),
            )
            _memberPresences.value = _memberPresences.value + (userId to presence)
        }

        val metadata = payload.extractMetadata() ?: return
        val streaming = metadata.optJSONObject("streaming") ?: return
        val streamFamilyId = streaming.optInt("familyId", -1).takeIf { it > 0 } ?: run {
            if (!streaming.optBoolean("active", false) && userId != null) {
                // active=false with no familyId, find and remove any badge for this broadcaster
                _liveFamilyBadges.value = _liveFamilyBadges.value.filterValues {
                    it.broadcasterIdentity != userId.toString()
                }
            }
            return
        }

        if (!streaming.optBoolean("active", false)) {
            _liveFamilyBadges.value = _liveFamilyBadges.value - streamFamilyId
            return
        }

        val startedAtMs = streaming.optString("startedAt")
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

        _liveFamilyBadges.value = _liveFamilyBadges.value.toMutableMap().apply {
            put(
                streamFamilyId,
                LiveBadge(
                    familyId = streamFamilyId,
                    broadcasterName = broadcasterName.ifBlank { null },
                    broadcasterIdentity = userId?.toString(),
                    startedAtMs = startedAtMs,
                    lastSeenAtMs = now,
                ),
            )
        }
    }

    private fun JSONObject.extractMetadata(): JSONObject? {
        optJSONObject("metadata")?.let { return it }
        val text = optString("metadata").takeIf { it.isNotBlank() } ?: return null
        return runCatching { JSONObject(text) }.getOrNull()
    }

    private companion object {
        const val NORMAL_CLOSURE_CODE = 1000
    }
}
