package com.nimons360.app.util

import com.nimons360.app.data.local.TokenManager
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.domain.model.LiveBadge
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
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _liveFamilyBadges = MutableStateFlow<Map<Int, LiveBadge>>(emptyMap())
    val liveFamilyBadges: StateFlow<Map<Int, LiveBadge>> = _liveFamilyBadges.asStateFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var isStarted = false

    @Volatile
    private var isConnecting = false

    private var senderJob: Job? = null
    private var cleanupJob: Job? = null
    private var reconnectJob: Job? = null

    @Volatile
    private var broadcastingFamilyId: Int? = null

    @Volatile
    private var broadcastingStartedAtMs: Long? = null

    @Volatile
    private var currentUserName: String = "User"

    @Volatile
    private var didRequestCurrentUser = false

    fun start() {
        isStarted = true
        loadCurrentUserNameIfNeeded()
        connectWebSocket()
    }

    private fun loadCurrentUserNameIfNeeded() {
        if (didRequestCurrentUser) return
        didRequestCurrentUser = true

        scope.launch {
            userRepository.getMe()
                .onSuccess { user ->
                    if (user.fullName.isNotBlank()) {
                        currentUserName = user.fullName
                    }
                }
                .onFailure {
                    didRequestCurrentUser = false
                }
        }
    }

    fun setBroadcastingState(familyId: Int, active: Boolean) {
        if (active) {
            broadcastingFamilyId = familyId
            if (broadcastingStartedAtMs == null) {
                broadcastingStartedAtMs = System.currentTimeMillis()
            }
        } else if (broadcastingFamilyId == familyId) {
            broadcastingFamilyId = null
            broadcastingStartedAtMs = null
        }

        sendPresenceUpdate()
    }

    private fun connectWebSocket() {
        if (!isStarted || isConnecting || webSocket != null) return

        if (!networkObserver.isConnected()) {
            scheduleReconnect()
            return
        }

        val token = tokenManager.getToken()
        if (token.isNullOrBlank()) {
            scheduleReconnect()
            return
        }

        isConnecting = true

        val request = Request.Builder()
            .url(Constants.WS_URL)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    isConnecting = false
                    startSenderLoop()
                    startCleanupLoop()
                    sendPresenceUpdate()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingPresence(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    isConnecting = false
                    clearSocketAndLoops()
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    isConnecting = false
                    clearSocketAndLoops()
                    scheduleReconnect()
                }
            },
        )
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

    private fun startCleanupLoop() {
        cleanupJob?.cancel()
        cleanupJob = scope.launch {
            while (isStarted) {
                val now = System.currentTimeMillis()
                val filtered = _liveFamilyBadges.value.filterValues {
                    now - it.lastSeenAtMs <= Constants.WS_OFFLINE_THRESHOLD_MS
                }
                if (filtered.size != _liveFamilyBadges.value.size) {
                    _liveFamilyBadges.value = filtered
                }
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    private fun scheduleReconnect() {
        if (!isStarted) return
        if (reconnectJob?.isActive == true) return

        reconnectJob = scope.launch {
            kotlinx.coroutines.delay(1_500L)
            connectWebSocket()
        }
    }

    private fun clearSocketAndLoops() {
        webSocket = null
        senderJob?.cancel()
        senderJob = null
    }

    private fun sendPresenceUpdate() {
        val socket = webSocket ?: return
        val familyId = broadcastingFamilyId
        val isStreaming = familyId != null

        val streamingObject = JSONObject().apply {
            put("active", isStreaming)
            put("familyId", familyId ?: JSONObject.NULL)
            put(
                "startedAt",
                (broadcastingStartedAtMs?.let { Instant.ofEpochMilli(it).toString() })
                    ?: JSONObject.NULL,
            )
        }

        val metadataObject = JSONObject().apply {
            put("streaming", streamingObject)
        }

        val payload = JSONObject().apply {
            put("name", currentUserName)
            put("latitude", 0.0)
            put("longitude", 0.0)
            put("rotation", 0.0)
            put("batteryLevel", 0)
            put("isCharging", false)
            put("internetStatus", toContractInternetStatus())
            put("metadata", metadataObject)
        }

        val envelope = JSONObject().apply {
            put("type", "update_presence")
            put("payload", payload)
            put("timestamp", Instant.now().toString())
        }

        socket.send(envelope.toString())
    }

    private fun toContractInternetStatus(): String {
        return if (networkObserver.getNetworkType() == "wifi") "wifi" else "mobile"
    }

    private fun handleIncomingPresence(raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return

        val type = root.optString("type")
        if (type != "member_presence_updated") {
            return
        }

        val payload = root.optJSONObject("payload") ?: return
        val metadata = payload.extractMetadata() ?: return
        val streaming = metadata.optJSONObject("streaming") ?: return

        val familyId = streaming.optInt("familyId", -1)
        if (familyId <= 0) return

        val active = streaming.optBoolean("active", false)

        if (!active) {
            _liveFamilyBadges.value = _liveFamilyBadges.value - familyId
            return
        }

        val now = System.currentTimeMillis()

        val startedAtMs = streaming.optString("startedAt")
            .takeIf { it.isNotBlank() }
            ?.let { timestamp -> runCatching { Instant.parse(timestamp).toEpochMilli() }.getOrNull() }

        val broadcasterName = payload.optString("fullName").ifBlank {
            payload.optString("name").ifBlank { null }
        }

        val broadcasterIdentity = payload.opt("userId")?.toString()?.ifBlank { null }

        _liveFamilyBadges.value = _liveFamilyBadges.value.toMutableMap().apply {
            put(
                familyId,
                LiveBadge(
                    familyId = familyId,
                    broadcasterName = broadcasterName,
                    broadcasterIdentity = broadcasterIdentity,
                    startedAtMs = startedAtMs,
                    lastSeenAtMs = now,
                ),
            )
        }
    }

    private fun JSONObject.extractMetadata(): JSONObject? {
        val metadataObj = optJSONObject("metadata")
        if (metadataObj != null) return metadataObj

        val metadataText = optString("metadata")
        if (metadataText.isBlank()) return null

        return runCatching { JSONObject(metadataText) }.getOrNull()
    }
}
