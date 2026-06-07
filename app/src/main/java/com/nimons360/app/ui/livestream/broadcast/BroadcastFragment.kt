package com.nimons360.app.ui.livestream.broadcast

import android.Manifest
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import androidx.appcompat.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.nimons360.app.R
import com.nimons360.app.databinding.BottomSheetLivestreamViewersBinding
import com.nimons360.app.databinding.FragmentBroadcastBinding
import com.nimons360.app.service.BroadcastForegroundService
import com.nimons360.app.ui.livestream.interaction.LivestreamChatAdapter
import com.nimons360.app.ui.livestream.interaction.LivestreamChatItem
import com.nimons360.app.ui.livestream.interaction.LivestreamChatItemType
import com.nimons360.app.ui.livestream.interaction.LivestreamInteractionCodec
import com.nimons360.app.ui.livestream.interaction.LivestreamInteractionEvent
import com.nimons360.app.ui.livestream.interaction.ReactionType
import com.nimons360.app.util.LivePresenceManager
import com.nimons360.app.util.expandForLandscape
import dagger.hilt.android.AndroidEntryPoint
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import livekit.org.webrtc.RendererCommon
import javax.inject.Inject
import kotlin.random.Random

@AndroidEntryPoint
class BroadcastFragment : Fragment() {

    private companion object {
        const val INTERACTION_TOPIC = "nimons360.livestream.interaction.v1"
        const val COMMENT_MAX_LENGTH = 160
        const val COMMENT_COOLDOWN_MS = 800L
        const val REACTION_COOLDOWN_MS = 120L
        const val FEED_MAX_ITEMS = 24
        const val REACTION_BUBBLE_ANIMATION_MS = 1_500L
        const val CHAT_IDLE_ALPHA = 0.55f
        const val CHAT_ACTIVE_ALPHA = 1f
        const val CHAT_FADE_DELAY_MS = 2_000L
        const val CONTROL_AUTO_HIDE_DELAY_MS = 3_500L
        const val CONTROL_HIDDEN_ALPHA = 0.22f
        const val LOW_BATTERY_THRESHOLD_PERCENT = 15
    }

    @Inject
    lateinit var livePresenceManager: LivePresenceManager

    private var _binding: FragmentBroadcastBinding? = null
    private val binding get() = _binding!!

    private val viewModel: BroadcastViewModel by viewModels()

    private var room: Room? = null
    private var roomEventsJob: Job? = null
    private var connectJob: Job? = null
    private var localVideoTrack: LocalVideoTrack? = null

    private val chatAdapter = LivestreamChatAdapter()
    private var lastCommentSentAtMs = 0L
    private var lastReactionSentAtMs = 0L
    private var chatFadeJob: Job? = null
    private var controlAutoHideJob: Job? = null
    private var wasBroadcasting = false
    private var foregroundServiceRunning = false
    private var viewersBottomSheetDialog: BottomSheetDialog? = null
    private var viewersBottomSheetBinding: BottomSheetLivestreamViewersBinding? = null
    private var viewersBottomSheetAdapter: LivestreamViewerAdapter? = null

    private var currentViewers: List<LivestreamViewerItem> = emptyList()
    private val connectedViewerIdentities = linkedSetOf<String>()
    private val viewerNamesByIdentity = mutableMapOf<String, String>()

    private var baseInteractionBottomMargin = 0
    private var baseControlBottomMargin = 0
    private var baseStartBottomMargin = 0
    private var baseChatBottomMargin = 0
    private var baseReactionBottomMargin = 0

    private val cameraMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissionResult ->
        if (hasCameraAndMicPermission()) {
            maybeRequestNotificationThenStart()
        } else if (hasPermanentlyDeniedCameraOrMicPermission(permissionResult)) {
            showPermissionsSettingsDialog()
        } else {
            viewModel.onError(getString(R.string.broadcaster_permissions_required))
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Notification denial should not block livestream start.
        startBroadcastWithPrechecks()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBroadcastBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.localRenderer.isVisible = false
        binding.localRenderer.setOnClickListener {
            revealControlsTemporarily()
        }

        binding.btnBack.setOnClickListener {
            revealControlsTemporarily()
            if (viewModel.uiState.value.isBroadcasting) {
                confirmEndStream {
                    binding.btnBack.performHapticFeedback(HapticFeedbackConstants.REJECT)
                    stopBroadcast("Broadcast ended") {
                        findNavController().navigateUp()
                    }
                }
            } else {
                findNavController().navigateUp()
            }
        }

        binding.btnStart.setOnClickListener {
            revealControlsTemporarily()
            ensurePermissionsAndStart()
        }

        binding.btnRetry.setOnClickListener {
            revealControlsTemporarily()
            tearDownRoom()
            ensurePermissionsAndStart()
        }

        binding.btnMic.setOnClickListener {
            revealControlsTemporarily()
            toggleMic()
        }

        binding.btnCamera.setOnClickListener {
            revealControlsTemporarily()
            toggleCamera()
        }

        binding.btnFlipCamera.setOnClickListener {
            revealControlsTemporarily()
            localVideoTrack?.switchCamera()
        }

        binding.btnEnd.setOnClickListener {
            revealControlsTemporarily()
            confirmEndStream {
                binding.btnEnd.performHapticFeedback(HapticFeedbackConstants.REJECT)
                stopBroadcast("Broadcast ended")
            }
        }

        binding.tvViewerCount.setOnClickListener {
            revealControlsTemporarily()
            showViewersBottomSheet()
        }

        setupKeyboardInsets()
        setupChatHistory()
        setupInteractionActions()

        observeUiState()
    }

    private fun setupKeyboardInsets() {
        baseInteractionBottomMargin = (binding.interactionPanel.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseControlBottomMargin = (binding.controlRow.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseStartBottomMargin = (binding.btnStart.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseChatBottomMargin = (binding.rvChatHistory.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseReactionBottomMargin = (binding.reactionBubbleLayer.layoutParams as FrameLayout.LayoutParams).bottomMargin

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val systemBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val keyboardBottomInset = (imeBottom - systemBottom).coerceAtLeast(0)

            (binding.interactionPanel.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseInteractionBottomMargin + keyboardBottomInset
            }.also { binding.interactionPanel.layoutParams = it }

            (binding.controlRow.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseControlBottomMargin + keyboardBottomInset
            }.also { binding.controlRow.layoutParams = it }

            (binding.btnStart.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseStartBottomMargin + keyboardBottomInset
            }.also { binding.btnStart.layoutParams = it }

            (binding.rvChatHistory.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseChatBottomMargin + keyboardBottomInset
            }.also { binding.rvChatHistory.layoutParams = it }

            (binding.reactionBubbleLayer.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseReactionBottomMargin + keyboardBottomInset
            }.also { binding.reactionBubbleLayer.layoutParams = it }

            insets
        }

        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun setupChatHistory() {
        binding.rvChatHistory.apply {
            layoutManager = LinearLayoutManager(requireContext()).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
            itemAnimator = null
            alpha = CHAT_IDLE_ALPHA
            setOnTouchListener { _, _ ->
                activateChatHistory()
                scheduleChatHistoryFade()
                false
            }
            addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                            scheduleChatHistoryFade()
                        } else {
                            activateChatHistory()
                        }
                    }
                },
            )
        }
        binding.rvChatHistory.isVisible = false

        val existing = viewModel.getChatItems()
        if (existing.isNotEmpty()) {
            chatAdapter.submitList(existing)
            binding.rvChatHistory.isVisible = true
            binding.rvChatHistory.scrollToPosition(existing.size - 1)
            scheduleChatHistoryFade()
        }
    }

    private fun setupInteractionActions() {
        binding.etComment.filters = arrayOf(InputFilter.LengthFilter(COMMENT_MAX_LENGTH))
        binding.etComment.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                activateChatHistory()
            }
            scheduleChatHistoryFade()
        }
        binding.btnSendComment.setOnClickListener { sendComment() }
        binding.btnLike.setOnClickListener { sendReaction(ReactionType.Like) }
        binding.btnLove.setOnClickListener { sendReaction(ReactionType.Love) }
        binding.etComment.setOnEditorActionListener { _, actionId, event ->
            if (isSendAction(actionId, event)) {
                sendComment()
                true
            } else {
                false
            }
        }
    }

    private fun isSendAction(actionId: Int, event: KeyEvent?): Boolean {
        return actionId == EditorInfo.IME_ACTION_SEND ||
            actionId == EditorInfo.IME_ACTION_DONE ||
            (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_ENTER)
    }

    private fun activateChatHistory() {
        if (!binding.rvChatHistory.isVisible) return
        binding.rvChatHistory.animate().alpha(CHAT_ACTIVE_ALPHA).setDuration(120).start()
        chatFadeJob?.cancel()
    }

    private fun scheduleChatHistoryFade() {
        chatFadeJob?.cancel()
        if (!binding.rvChatHistory.isVisible) return

        chatFadeJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(CHAT_FADE_DELAY_MS)
            if (isAdded && _binding != null && binding.rvChatHistory.isVisible) {
                binding.rvChatHistory.animate().alpha(CHAT_IDLE_ALPHA).setDuration(220).start()
            }
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderState(state)

                        val payload = state.tokenPayload
                        if (payload != null && room == null && connectJob == null) {
                            connectAndPublish(payload.url, payload.token)
                        }
                    }
                }
                launch {
                    viewModel.familyMembers.collect {
                        updateViewersBottomSheetContent()
                        chatAdapter.submitList(viewModel.refreshChatProfileImages())
                    }
                }
            }
        }
    }

    private fun renderState(state: BroadcastUiState) {
        val loading = state.isFetchingToken || state.isConnecting
        binding.progress.isVisible = loading

        val statusText = when {
            state.errorMessage != null -> state.errorMessage
            state.isConnectionPoor -> getString(R.string.broadcaster_poor_connection)
            state.isBroadcasting -> ""
            else -> state.infoMessage ?: getString(R.string.broadcaster_ready)
        }
        binding.tvStatus.text = statusText

        val showStatusCard = loading ||
            state.errorMessage != null ||
            state.isConnectionPoor ||
            (!state.isBroadcasting && statusText.isNotBlank())
        binding.statusCard.isVisible = showStatusCard

        binding.tvViewerCount.text = state.viewerCount.toString()
        binding.btnRetry.isVisible = state.errorMessage != null

        binding.btnStart.isVisible = !state.isBroadcasting && !state.isConnecting && !state.isFetchingToken
        binding.controlRow.isVisible = state.isBroadcasting
        binding.interactionPanel.isVisible = state.isBroadcasting

        if (state.isBroadcasting && !wasBroadcasting) {
            revealControlsTemporarily()
            binding.btnStart.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
        if (!state.isBroadcasting) {
            controlAutoHideJob?.cancel()
            binding.controlRow.alpha = 1f
        }
        wasBroadcasting = state.isBroadcasting

        if (!state.isBroadcasting && !state.isConnecting && !state.isFetchingToken) {
            stopBroadcastForegroundService()
        }

        if (state.isMicEnabled) {
            binding.btnMic.setImageResource(R.drawable.ic_mic)
            binding.btnMic.setBackgroundResource(R.drawable.bg_chip_active)
            binding.btnMic.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.on_secondary_container),
            )
            binding.btnMic.contentDescription = getString(R.string.broadcaster_mic_on)
        } else {
            binding.btnMic.setImageResource(R.drawable.ic_mic_off)
            binding.btnMic.setBackgroundResource(R.drawable.bg_signout_soft)
            binding.btnMic.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.signout_text),
            )
            binding.btnMic.contentDescription = getString(R.string.broadcaster_mic_off)
        }

        val interactionEnabled = state.isBroadcasting
        binding.etComment.isEnabled = interactionEnabled
        binding.btnSendComment.isEnabled = interactionEnabled
        binding.btnLike.isEnabled = interactionEnabled
        binding.btnLove.isEnabled = interactionEnabled
        binding.btnCamera.isEnabled = interactionEnabled

        if (state.isCameraEnabled) {
            binding.btnCamera.setImageResource(R.drawable.ic_videocam)
            binding.btnCamera.setBackgroundResource(R.drawable.bg_surface_panel)
            binding.btnCamera.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.primary),
            )
            binding.btnCamera.contentDescription = getString(R.string.broadcaster_camera_on)
        } else {
            binding.btnCamera.setImageResource(R.drawable.ic_videocam_off)
            binding.btnCamera.setBackgroundResource(R.drawable.bg_signout_soft)
            binding.btnCamera.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.signout_text),
            )
            binding.btnCamera.contentDescription = getString(R.string.broadcaster_camera_off)
        }
    }

    private fun ensurePermissionsAndStart() {
        if (!hasCameraAndMicPermission()) {
            cameraMicPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.RECORD_AUDIO,
                ),
            )
            return
        }

        maybeRequestNotificationThenStart()
    }

    private fun maybeRequestNotificationThenStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        startBroadcastWithPrechecks()
    }

    private fun startBroadcastWithPrechecks() {
        if (isLowBatteryAndNotCharging()) {
            showLowBatteryWarningDialog {
                startForegroundAndBroadcast()
            }
            return
        }

        startForegroundAndBroadcast()
    }

    private fun startForegroundAndBroadcast() {
        if (!startBroadcastForegroundService()) {
            viewModel.onError(getString(R.string.broadcaster_service_start_failed))
            return
        }

        livePresenceManager.start()
        viewModel.startBroadcast()
    }

    private fun hasCameraAndMicPermission(): Boolean {
        val context = requireContext()
        val cameraGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        return cameraGranted && micGranted
    }

    private fun hasPermanentlyDeniedCameraOrMicPermission(permissionResult: Map<String, Boolean>): Boolean {
        val cameraDenied = permissionResult[Manifest.permission.CAMERA] == false
        val micDenied = permissionResult[Manifest.permission.RECORD_AUDIO] == false

        val cameraPermanent = cameraDenied && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        val micPermanent = micDenied && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        return cameraPermanent || micPermanent
    }

    private fun showPermissionsSettingsDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.broadcaster_permissions_settings_title)
            .setMessage(R.string.broadcaster_permissions_settings_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.broadcaster_permissions_settings_action) { _, _ ->
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null),
                )
                startActivity(intent)
            }
            .show()
    }

    private fun isLowBatteryAndNotCharging(): Boolean {
        val batteryIntent = requireContext().registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ) ?: return false

        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level <= 0 || scale <= 0) return false

        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val percent = (level * 100) / scale
        return !isCharging && percent < LOW_BATTERY_THRESHOLD_PERCENT
    }

    private fun showLowBatteryWarningDialog(onContinue: () -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.broadcaster_low_battery_title)
            .setMessage(R.string.broadcaster_low_battery_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.broadcaster_low_battery_action) { _, _ ->
                onContinue()
            }
            .show()
    }

    private fun startBroadcastForegroundService(): Boolean {
        if (foregroundServiceRunning) return true

        return try {
            ContextCompat.startForegroundService(
                requireContext().applicationContext,
                BroadcastForegroundService.createStartIntent(requireContext().applicationContext),
            )
            foregroundServiceRunning = true
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun stopBroadcastForegroundService() {
        if (!foregroundServiceRunning) return

        try {
            requireContext().applicationContext.startService(
                BroadcastForegroundService.createStopIntent(requireContext().applicationContext),
            )
        } catch (_: Exception) {
            requireContext().applicationContext.stopService(
                BroadcastForegroundService.createStartIntent(requireContext().applicationContext),
            )
        }
        foregroundServiceRunning = false
    }

    private fun connectAndPublish(url: String, token: String) {
        connectJob?.cancel()

        val localRoom = LiveKit.create(requireContext().applicationContext)
        initRendererSafely(localRoom)

        room = localRoom
        roomEventsJob?.cancel()
        roomEventsJob = viewLifecycleOwner.lifecycleScope.launch {
            localRoom.events.collect { event ->
                when (event) {
                    is RoomEvent.ParticipantConnected,
                    is RoomEvent.ParticipantDisconnected -> {
                        syncViewerSnapshot(localRoom, emitJoinLeaveLogs = true)
                    }

                    is RoomEvent.Reconnecting -> {
                        viewModel.setConnectionPoor(true)
                    }

                    is RoomEvent.Reconnected -> {
                        viewModel.setConnectionPoor(false)
                        syncViewerSnapshot(localRoom, emitJoinLeaveLogs = false)
                    }

                    is RoomEvent.FailedToConnect -> {
                        viewModel.onError(event.error.message ?: getString(R.string.viewer_connect_failed))
                        tearDownRoom()
                    }

                    is RoomEvent.Disconnected -> {
                        if (viewModel.uiState.value.isBroadcasting) {
                            viewModel.onBroadcastStopped(getString(R.string.viewer_broadcast_ended))
                        }
                        tearDownRoom()
                    }

                    is RoomEvent.DataReceived -> {
                        handleIncomingInteraction(event)
                    }

                    else -> Unit
                }
            }
        }

        connectJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                localRoom.connect(url, token, ConnectOptions(autoSubscribe = false))

                if (hasRemoteBroadcaster(localRoom)) {
                    viewModel.onError(getString(R.string.broadcaster_already_live))
                    tearDownRoom()
                    return@launch
                }

                localRoom.localParticipant.setCameraEnabled(viewModel.uiState.value.isCameraEnabled)
                localRoom.localParticipant.setMicrophoneEnabled(viewModel.uiState.value.isMicEnabled)

                val cameraTrack = localRoom.localParticipant
                    .getTrackPublication(Track.Source.CAMERA)
                    ?.track as? LocalVideoTrack

                if (cameraTrack != null) {
                    localVideoTrack = cameraTrack
                    if (viewModel.uiState.value.isCameraEnabled) {
                        binding.localRenderer.setScalingType(
                            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
                            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
                        )
                        cameraTrack.addRenderer(binding.localRenderer)
                        binding.localRenderer.isVisible = true
                    } else {
                        binding.localRenderer.isVisible = false
                    }
                }

                viewModel.uiState.value.familyId?.let { familyId ->
                    livePresenceManager.setBroadcastingState(familyId, active = true)
                }

                viewModel.onBroadcastConnected()
                syncViewerSnapshot(localRoom, emitJoinLeaveLogs = false)
                revealControlsTemporarily()
            } catch (e: Exception) {
                viewModel.onError(e.message ?: getString(R.string.viewer_connect_failed))
                tearDownRoom()
            }
        }
    }

    private fun initRendererSafely(localRoom: Room) {
        try {
            localRoom.initVideoRenderer(binding.localRenderer)
        } catch (e: IllegalStateException) {
            if (e.message.orEmpty().contains("already initialized", ignoreCase = true)) {
                binding.localRenderer.release()
                localRoom.initVideoRenderer(binding.localRenderer)
            } else {
                throw e
            }
        }

        binding.localRenderer.setEnableHardwareScaler(false)
        binding.localRenderer.setScalingType(
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
        )
    }

    private fun hasRemoteBroadcaster(room: Room): Boolean {
        return room.remoteParticipants.values.any { participant ->
            participant.getTrackPublication(Track.Source.CAMERA) != null
        }
    }

    private fun toggleMic() {
        val currentState = viewModel.uiState.value
        if (!currentState.isBroadcasting) return

        val target = !currentState.isMicEnabled
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                room?.localParticipant?.setMicrophoneEnabled(target)
                viewModel.setMicEnabled(target)
            } catch (e: Exception) {
                viewModel.onError(e.message ?: getString(R.string.broadcaster_mic_toggle_failed))
            }
        }
    }

    private fun toggleCamera() {
        val currentState = viewModel.uiState.value
        if (!currentState.isBroadcasting) return

        val target = !currentState.isCameraEnabled
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                room?.localParticipant?.setCameraEnabled(target)
                if (target) {
                    val cameraTrack = room?.localParticipant
                        ?.getTrackPublication(Track.Source.CAMERA)
                        ?.track as? LocalVideoTrack

                    if (cameraTrack != null) {
                        localVideoTrack?.removeRenderer(binding.localRenderer)
                        localVideoTrack = cameraTrack
                        binding.localRenderer.setScalingType(
                            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
                            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
                        )
                        cameraTrack.addRenderer(binding.localRenderer)
                    }
                    binding.localRenderer.isVisible = true
                } else {
                    localVideoTrack?.removeRenderer(binding.localRenderer)
                    binding.localRenderer.isVisible = false
                }
                viewModel.setCameraEnabled(target)
            } catch (e: Exception) {
                viewModel.onError(e.message ?: getString(R.string.viewer_connect_failed))
            }
        }
    }

    private fun stopBroadcast(message: String, onStopped: (() -> Unit)? = null) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                room?.localParticipant?.setMicrophoneEnabled(false)
                room?.localParticipant?.setCameraEnabled(false)
            } catch (_: Exception) {
                // Best effort shutdown before disconnecting room.
            }

            tearDownRoom()
            viewModel.onBroadcastStopped(message)
            onStopped?.invoke()
        }
    }

    private fun revealControlsTemporarily() {
        if (!viewModel.uiState.value.isBroadcasting || _binding == null) return

        binding.controlRow.animate().alpha(1f).setDuration(120).start()
        scheduleControlAutoHide()
    }

    private fun scheduleControlAutoHide() {
        controlAutoHideJob?.cancel()
        if (!viewModel.uiState.value.isBroadcasting || _binding == null) return

        controlAutoHideJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(CONTROL_AUTO_HIDE_DELAY_MS)
            if (isAdded && _binding != null && viewModel.uiState.value.isBroadcasting) {
                binding.controlRow.animate().alpha(CONTROL_HIDDEN_ALPHA).setDuration(220).start()
            }
        }
    }

    private fun confirmEndStream(onConfirmed: () -> Unit) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.broadcaster_end_confirm_title)
            .setMessage(R.string.broadcaster_end_confirm_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.broadcaster_end_confirm_action) { _, _ ->
                onConfirmed()
            }
            .show()
    }

    private fun sendComment() {
        if (!viewModel.uiState.value.isBroadcasting) {
            showInteractionStatus(getString(R.string.livestream_interaction_unavailable))
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastCommentSentAtMs < COMMENT_COOLDOWN_MS) {
            showInteractionStatus(getString(R.string.livestream_slow_down))
            return
        }

        val message = binding.etComment.text
            ?.toString()
            ?.replace("\n", " ")
            ?.trim()
            .orEmpty()
        if (message.isBlank()) return
        if (message.length > COMMENT_MAX_LENGTH) {
            showInteractionStatus(getString(R.string.livestream_comment_too_long, COMMENT_MAX_LENGTH))
            return
        }

        val event = LivestreamInteractionEvent.Comment(
            familyId = viewModel.uiState.value.familyId ?: return,
            senderIdentity = room?.localParticipant?.identity?.toString().orEmpty().ifBlank { "local" },
            senderName = getLocalSenderName(),
            message = message,
            sentAtMs = System.currentTimeMillis(),
        )

        publishInteraction(event) {
            lastCommentSentAtMs = now
            binding.etComment.text?.clear()
        }
    }

    private fun sendReaction(reactionType: ReactionType) {
        if (!viewModel.uiState.value.isBroadcasting) {
            showInteractionStatus(getString(R.string.livestream_interaction_unavailable))
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastReactionSentAtMs < REACTION_COOLDOWN_MS) {
            showInteractionStatus(getString(R.string.livestream_slow_down))
            return
        }

        val event = LivestreamInteractionEvent.Reaction(
            familyId = viewModel.uiState.value.familyId ?: return,
            senderIdentity = room?.localParticipant?.identity?.toString().orEmpty().ifBlank { "local" },
            senderName = getLocalSenderName(),
            reaction = reactionType,
            sentAtMs = System.currentTimeMillis(),
        )

        publishInteraction(event) {
            lastReactionSentAtMs = now
        }
    }

    private fun publishInteraction(event: LivestreamInteractionEvent, onSuccess: () -> Unit) {
        val localRoom = room ?: return

        viewLifecycleOwner.lifecycleScope.launch {
            val payload = LivestreamInteractionCodec.encode(event).encodeToByteArray()
            val result = localRoom.localParticipant.publishData(
                data = payload,
                topic = INTERACTION_TOPIC,
            )

            result.onSuccess {
                showInteractionFeed(event)
                onSuccess()
            }.onFailure {
                showInteractionStatus(getString(R.string.livestream_send_failed))
            }
        }
    }

    private fun handleIncomingInteraction(event: RoomEvent.DataReceived) {
        if (event.topic != null && event.topic != INTERACTION_TOPIC) return

        val decoded = LivestreamInteractionCodec.decode(event.data.toString(Charsets.UTF_8)) ?: return
        if (decoded.familyId != viewModel.uiState.value.familyId) return

        val localIdentity = room?.localParticipant?.identity?.toString()
        if (!localIdentity.isNullOrBlank() && decoded.senderIdentity == localIdentity) return

        showInteractionFeed(decoded)
    }

    private fun getLocalSenderName(): String {
        val localName = room?.localParticipant?.name
        return if (localName.isNullOrBlank()) getString(R.string.you) else localName
    }

    private fun showInteractionFeed(event: LivestreamInteractionEvent) {
        when (event) {
            is LivestreamInteractionEvent.Comment -> {
                appendCommentToHistory(
                    senderIdentity = event.senderIdentity,
                    senderName = event.senderName.ifBlank { getString(R.string.you) },
                    message = event.message,
                )
            }

            is LivestreamInteractionEvent.Reaction -> {
                spawnReactionBubble(event.reaction)
            }
        }
    }

    private fun appendCommentToHistory(
        senderIdentity: String,
        senderName: String,
        message: String,
    ) {
        val updated = viewModel.appendChatItem(
            LivestreamChatItem(
                id = System.currentTimeMillis() + Random.nextLong(0, 1000),
                senderIdentity = senderIdentity,
                senderName = senderName,
                message = message,
                profileImageUrl = viewModel.profileImageUrlFor(senderIdentity, senderName),
            ),
            FEED_MAX_ITEMS,
        )

        chatAdapter.submitList(updated) {
            if (chatAdapter.itemCount > 0) {
                binding.rvChatHistory.scrollToPosition(chatAdapter.itemCount - 1)
            }
        }
        binding.rvChatHistory.isVisible = updated.isNotEmpty()
        scheduleChatHistoryFade()
    }

    private fun appendSystemLogToHistory(message: String) {
        val updated = viewModel.appendChatItem(
            LivestreamChatItem(
                id = System.currentTimeMillis() + Random.nextLong(0, 1000),
                senderName = "",
                message = message,
                type = LivestreamChatItemType.SystemLog,
            ),
            FEED_MAX_ITEMS,
        )

        chatAdapter.submitList(updated) {
            if (chatAdapter.itemCount > 0) {
                binding.rvChatHistory.scrollToPosition(chatAdapter.itemCount - 1)
            }
        }
        binding.rvChatHistory.isVisible = updated.isNotEmpty()
        scheduleChatHistoryFade()
    }

    private fun syncViewerSnapshot(localRoom: Room, emitJoinLeaveLogs: Boolean) {
        val viewers = localRoom.remoteParticipants.values
            .map { participant ->
                val identity = normalizeParticipantIdentity(participant.identity.toString())
                val displayName = participant.name.orEmpty().ifBlank { abbreviateIdentity(identity) }
                LivestreamViewerItem(
                    identity = identity,
                    displayName = displayName,
                    secondaryText = toFriendlySecondary(identity),
                    profileImageUrl = viewModel.profileImageUrlFor(identity, displayName),
                )
            }
            .sortedBy { item -> item.displayName.lowercase() }

        val newIdentitySet = viewers.map { it.identity }.toSet()
        val previousIdentitySet = connectedViewerIdentities.toSet()

        if (emitJoinLeaveLogs) {
            (newIdentitySet - previousIdentitySet).forEach { joinedIdentity ->
                val joinedName = viewers.firstOrNull { it.identity == joinedIdentity }?.displayName
                    ?: abbreviateIdentity(joinedIdentity)
                appendSystemLogToHistory(
                    getString(
                        R.string.livestream_viewer_joined_log,
                        abbreviateNameForSystemLog(joinedName),
                    ),
                )
            }

            (previousIdentitySet - newIdentitySet).forEach { leftIdentity ->
                val leftName = viewerNamesByIdentity[leftIdentity] ?: abbreviateIdentity(leftIdentity)
                appendSystemLogToHistory(
                    getString(
                        R.string.livestream_viewer_left_log,
                        abbreviateNameForSystemLog(leftName),
                    ),
                )
            }
        }

        connectedViewerIdentities.clear()
        connectedViewerIdentities.addAll(newIdentitySet)
        viewerNamesByIdentity.clear()
        viewers.forEach { viewer ->
            viewerNamesByIdentity[viewer.identity] = viewer.displayName
        }
        currentViewers = viewers
        viewModel.setViewerCount(viewers.size)
        updateViewersBottomSheetContent()
    }

    private fun showViewersBottomSheet() {
        if (!isAdded || _binding == null) return

        if (viewersBottomSheetDialog?.isShowing == true) {
            updateViewersBottomSheetContent()
            return
        }

        val sheetBinding = BottomSheetLivestreamViewersBinding.inflate(layoutInflater)
        val sheetAdapter = LivestreamViewerAdapter()

        sheetBinding.rvViewers.layoutManager = LinearLayoutManager(requireContext())
        sheetBinding.rvViewers.adapter = sheetAdapter

        viewersBottomSheetBinding = sheetBinding
        viewersBottomSheetAdapter = sheetAdapter

        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(sheetBinding.root)
        dialog.setOnDismissListener {
            viewersBottomSheetDialog = null
            viewersBottomSheetBinding = null
            viewersBottomSheetAdapter = null
        }
        viewersBottomSheetDialog = dialog

        updateViewersBottomSheetContent()
        dialog.show()
        dialog.expandForLandscape()
    }

    private fun updateViewersBottomSheetContent() {
        val sheetBinding = viewersBottomSheetBinding ?: return
        sheetBinding.tvSubtitle.text = getString(R.string.livestream_viewers_sheet_count, currentViewers.size)
        sheetBinding.tvEmpty.isVisible = currentViewers.isEmpty()
        sheetBinding.rvViewers.isVisible = currentViewers.isNotEmpty()
        viewersBottomSheetAdapter?.submitList(
            currentViewers.map { viewer ->
                viewer.copy(
                    profileImageUrl = viewModel.profileImageUrlFor(
                        viewer.identity,
                        viewer.displayName,
                    ) ?: viewer.profileImageUrl
                )
            }
        )
    }

    private fun abbreviateIdentity(identity: String): String {
        val trimmed = identity.trim()
        if (trimmed.isBlank()) return "viewer"
        return if (trimmed.length <= 18) trimmed else "${trimmed.take(15)}..."
    }

    private fun abbreviateNameForSystemLog(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return "viewer"
        return if (trimmed.length <= 16) trimmed else "${trimmed.take(13)}..."
    }

    private fun normalizeParticipantIdentity(rawIdentity: String): String {
        val trimmed = rawIdentity.trim()
        if (trimmed.startsWith("Identity(value=") && trimmed.endsWith(")")) {
            return trimmed
                .removePrefix("Identity(value=")
                .removeSuffix(")")
                .trim()
        }
        return trimmed
    }

    private fun toFriendlySecondary(identity: String): String? {
        val normalized = identity.trim()
        return normalized.takeIf { it.contains("@") }
    }

    private fun spawnReactionBubble(reactionType: ReactionType) {
        val layer = binding.reactionBubbleLayer
        val context = requireContext()

        val bubble = TextView(context).apply {
            text = when (reactionType) {
                ReactionType.Love -> "❤"
                ReactionType.Like -> "👍"
            }
            textSize = 28f
            setTextColor(
                when (reactionType) {
                    ReactionType.Love -> Color.WHITE
                    ReactionType.Like -> Color.WHITE
                },
            )
            setShadowLayer(10f, 0f, 0f, Color.BLACK)
            alpha = 0.95f
        }

        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply {
            bottomMargin = 220
        }

        layer.addView(bubble, params)

        val width = if (layer.width > 0) layer.width else resources.displayMetrics.widthPixels
        val maxOffset = (width * 0.32f).toInt().coerceAtLeast(24)
        bubble.translationX = Random.nextInt(-maxOffset, maxOffset + 1).toFloat()
        bubble.translationY = 0f

        bubble.animate()
            .translationY(-220f)
            .alpha(0f)
            .setDuration(REACTION_BUBBLE_ANIMATION_MS)
            .withEndAction {
                layer.removeView(bubble)
            }
            .start()
    }

    private fun showInteractionStatus(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun tearDownRoom(clearChat: Boolean = true) {
        viewModel.uiState.value.familyId?.let { familyId ->
            livePresenceManager.setBroadcastingState(familyId, active = false)
        }

        stopBroadcastForegroundService()

        viewersBottomSheetDialog?.dismiss()
        viewersBottomSheetDialog = null
        viewersBottomSheetBinding = null
        viewersBottomSheetAdapter = null
        currentViewers = emptyList()
        connectedViewerIdentities.clear()
        viewerNamesByIdentity.clear()

        chatFadeJob?.cancel()
        chatFadeJob = null
        controlAutoHideJob?.cancel()
        controlAutoHideJob = null

        if (clearChat) {
            viewModel.clearChatItems()
        }
        chatAdapter.submitList(emptyList())
        binding.rvChatHistory.isVisible = false
        binding.localRenderer.isVisible = false
        binding.reactionBubbleLayer.removeAllViews()
        binding.tvViewerCount.text = "0"

        connectJob?.cancel()
        connectJob = null

        localVideoTrack?.removeRenderer(binding.localRenderer)
        localVideoTrack = null

        roomEventsJob?.cancel()
        roomEventsJob = null

        room?.disconnect()
        room?.release()
        room = null
    }

    override fun onDestroyView() {
        val clearChat = activity?.isChangingConfigurations != true
        tearDownRoom(clearChat = clearChat)
        _binding = null
        super.onDestroyView()
    }
}
