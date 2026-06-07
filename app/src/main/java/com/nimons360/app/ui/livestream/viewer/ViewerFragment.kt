package com.nimons360.app.ui.livestream.viewer

import android.graphics.Color
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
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
import com.nimons360.app.databinding.FragmentViewerBinding
import com.nimons360.app.ui.livestream.broadcast.LivestreamViewerAdapter
import com.nimons360.app.ui.livestream.broadcast.LivestreamViewerItem
import com.nimons360.app.ui.livestream.interaction.LivestreamChatAdapter
import com.nimons360.app.ui.livestream.interaction.LivestreamChatItem
import com.nimons360.app.ui.livestream.interaction.LivestreamChatItemType
import com.nimons360.app.ui.livestream.interaction.LivestreamInteractionCodec
import com.nimons360.app.ui.livestream.interaction.LivestreamInteractionEvent
import com.nimons360.app.ui.livestream.interaction.ReactionType
import com.nimons360.app.util.loadAvatar
import com.nimons360.app.util.expandForLandscape
import dagger.hilt.android.AndroidEntryPoint
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import java.net.UnknownHostException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import livekit.org.webrtc.RendererCommon
import kotlin.random.Random

@AndroidEntryPoint
class ViewerFragment : Fragment() {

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
    }

    private var _binding: FragmentViewerBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ViewerViewModel by viewModels()

    private var room: Room? = null
    private var roomEventsJob: Job? = null
    private var connectJob: Job? = null
    private var remoteTrack: VideoTrack? = null

    private val chatAdapter = LivestreamChatAdapter()
    private var lastCommentSentAtMs = 0L
    private var lastReactionSentAtMs = 0L
    private var chatFadeJob: Job? = null
    private var viewersBottomSheetDialog: BottomSheetDialog? = null
    private var viewersBottomSheetBinding: BottomSheetLivestreamViewersBinding? = null
    private var viewersBottomSheetAdapter: LivestreamViewerAdapter? = null
    private var currentViewers: List<LivestreamViewerItem> = emptyList()
    private var currentBroadcaster: LivestreamViewerItem? = null
    private val connectedViewerIdentities = linkedSetOf<String>()
    private val viewerNamesByIdentity = mutableMapOf<String, String>()

    private var baseInteractionBottomMargin = 0
    private var baseChatBottomMargin = 0
    private var baseReactionBottomMargin = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentViewerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.remoteRenderer.isVisible = false

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }
        binding.btnRetry.setOnClickListener {
            tearDownRoom()
            viewModel.retry()
        }
        binding.tvViewerCount.setOnClickListener {
            showViewersBottomSheet()
        }

        setupKeyboardInsets()
        setupChatHistory()
        setupInteractionActions()

        observeUiState()
    }

    private fun setupKeyboardInsets() {
        baseInteractionBottomMargin = (binding.interactionPanel.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseChatBottomMargin = (binding.rvChatHistory.layoutParams as FrameLayout.LayoutParams).bottomMargin
        baseReactionBottomMargin = (binding.reactionBubbleLayer.layoutParams as FrameLayout.LayoutParams).bottomMargin

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val systemBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val keyboardBottomInset = (imeBottom - systemBottom).coerceAtLeast(0)

            (binding.interactionPanel.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = baseInteractionBottomMargin + keyboardBottomInset
            }.also { binding.interactionPanel.layoutParams = it }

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
                            connectToRoom(payload.url, payload.token)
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

    private fun renderState(state: ViewerUiState) {
        val loading = state.isFetchingToken || state.isConnecting || state.isReconnecting
        binding.progress.isVisible = loading

        val statusText = when {
            state.errorMessage != null -> state.errorMessage
            state.isSubscribed -> ""
            else -> state.infoMessage ?: getString(R.string.viewer_waiting_for_stream)
        }
        binding.tvStatus.text = statusText

        val showStatusCard = loading ||
            state.errorMessage != null ||
            state.isStreamEnded ||
            (!state.isSubscribed && statusText.isNotBlank())
        binding.statusCard.isVisible = showStatusCard

        binding.tvStatus.isVisible = statusText.isNotBlank()
        binding.btnRetry.isVisible = state.errorMessage != null || state.isStreamEnded

        val interactionEnabled = state.isSubscribed
        binding.interactionPanel.alpha = if (interactionEnabled) 1f else 0.6f
        binding.etComment.isEnabled = interactionEnabled
        binding.btnSendComment.isEnabled = interactionEnabled
        binding.btnLike.isEnabled = interactionEnabled
        binding.btnLove.isEnabled = interactionEnabled
    }

    private fun connectToRoom(url: String, token: String) {
        viewModel.onConnecting()

        connectJob?.cancel()

        val localRoom = LiveKit.create(requireContext().applicationContext)
        room = localRoom
        initRendererSafely(localRoom)

        roomEventsJob?.cancel()
        roomEventsJob = viewLifecycleOwner.lifecycleScope.launch {
            localRoom.events.collect { event ->
                when (event) {
                    is RoomEvent.TrackSubscribed -> {
                        val track = event.track
                        if (track is VideoTrack) {
                            attachRemoteTrack(track)
                            viewModel.onSubscribed()
                            updateAudienceSnapshot(localRoom)
                        }
                    }

                    is RoomEvent.ParticipantConnected -> {
                        updateAudienceSnapshot(localRoom, emitJoinLeaveLogs = true)
                    }

                    is RoomEvent.Reconnecting -> viewModel.onReconnecting()
                    is RoomEvent.Reconnected -> {
                        viewModel.onReconnected()
                        updateAudienceSnapshot(localRoom, emitJoinLeaveLogs = false)
                        val existingTrack = getFirstRemoteCameraTrack(localRoom)
                        if (existingTrack != null) {
                            attachRemoteTrack(existingTrack)
                            viewModel.onSubscribed()
                        } else {
                            clearRemoteTrack()
                            viewModel.onWaitingForStream()
                        }
                    }

                    is RoomEvent.TrackUnsubscribed -> {
                        if (event.track is VideoTrack && event.track == remoteTrack) {
                            clearRemoteTrack()
                            viewModel.onWaitingForStream()
                        }
                    }

                    is RoomEvent.ParticipantDisconnected -> {
                        updateAudienceSnapshot(localRoom, emitJoinLeaveLogs = true)
                        if (localRoom.remoteParticipants.isEmpty()) {
                            clearRemoteTrack()
                            viewModel.onWaitingForStream()
                        }
                    }

                    is RoomEvent.Disconnected -> {
                        clearRemoteTrack()
                        val message = event.error?.message ?: getString(R.string.viewer_broadcast_ended)
                        viewModel.onStreamEnded(message)
                    }

                    is RoomEvent.DataReceived -> {
                        handleIncomingInteraction(event)
                    }

                    is RoomEvent.FailedToConnect -> {
                        onConnectionFailure(event.error.message ?: getString(R.string.viewer_connect_failed))
                    }

                    else -> Unit
                }
            }
        }

        connectJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                localRoom.connect(url, token)

                val existingTrack = getFirstRemoteCameraTrack(localRoom)

                if (existingTrack != null) {
                    attachRemoteTrack(existingTrack)
                    viewModel.onSubscribed()
                } else {
                    viewModel.onWaitingForStream()
                }
                updateAudienceSnapshot(localRoom, emitJoinLeaveLogs = false)
            } catch (e: Exception) {
                if (e is UnknownHostException ||
                    e.message.orEmpty().contains("unable to resolve host", ignoreCase = true)
                ) {
                    // DNS can fail transiently on first connect on some networks.
                    delay(500)
                    try {
                        localRoom.connect(url, token)
                        val existingTrack = getFirstRemoteCameraTrack(localRoom)
                        if (existingTrack != null) {
                            attachRemoteTrack(existingTrack)
                            viewModel.onSubscribed()
                        } else {
                            viewModel.onWaitingForStream()
                        }
                        updateAudienceSnapshot(localRoom, emitJoinLeaveLogs = false)
                    } catch (retryError: Exception) {
                        onConnectionFailure(
                            retryError.message ?: getString(R.string.viewer_connect_failed),
                        )
                    }
                } else {
                    onConnectionFailure(e.message ?: getString(R.string.viewer_connect_failed))
                }
            }
        }
    }

    private fun initRendererSafely(localRoom: Room) {
        try {
            localRoom.initVideoRenderer(binding.remoteRenderer)
        } catch (e: IllegalStateException) {
            if (e.message.orEmpty().contains("already initialized", ignoreCase = true)) {
                binding.remoteRenderer.release()
                localRoom.initVideoRenderer(binding.remoteRenderer)
            } else {
                throw e
            }
        }

        binding.remoteRenderer.setEnableHardwareScaler(false)
        binding.remoteRenderer.setScalingType(
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
        )
    }

    private fun onConnectionFailure(message: String) {
        viewModel.onConnectionError(message)
        tearDownRoom()
    }

    private fun sendComment() {
        if (!viewModel.uiState.value.isSubscribed) {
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
        if (!viewModel.uiState.value.isSubscribed) {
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

    private fun updateAudienceSnapshot(localRoom: Room, emitJoinLeaveLogs: Boolean = false) {
        val participants = localRoom.remoteParticipants.values.map { participant ->
            val identity = normalizeParticipantIdentity(participant.identity.toString())
            val displayName = participant.name.orEmpty().ifBlank { abbreviateIdentity(identity) }
            LivestreamViewerItem(
                identity = identity,
                displayName = displayName,
                secondaryText = toFriendlySecondary(identity),
                profileImageUrl = viewModel.profileImageUrlFor(identity, displayName),
            )
        }

        val broadcasterIdentity = localRoom.remoteParticipants.values
            .firstOrNull { it.getTrackPublication(Track.Source.CAMERA) != null }
            ?.let { normalizeParticipantIdentity(it.identity.toString()) }

        if (broadcasterIdentity == null) {
            currentBroadcaster = null
            currentViewers = emptyList()
            connectedViewerIdentities.clear()
            viewerNamesByIdentity.clear()
            binding.tvViewerCount.text = "0"
            updateViewersBottomSheetContent()
            return
        }

        currentBroadcaster = participants.firstOrNull { it.identity == broadcasterIdentity }

        val localIdentity = normalizeParticipantIdentity(localRoom.localParticipant.identity.toString())
        val localViewer = LivestreamViewerItem(
            identity = localIdentity,
            displayName = getString(R.string.you),
            secondaryText = toFriendlySecondary(localIdentity),
            profileImageUrl = viewModel.profileImageUrlFor(localIdentity, ""),
        )

        val viewers = participants
            .asSequence()
            .filterNot { it.identity == broadcasterIdentity }
            .sortedBy { it.displayName.lowercase() }
            .toList()
        currentViewers = buildList {
            add(localViewer)
            addAll(viewers.filterNot { it.identity == localIdentity })
        }

        val newIdentitySet = currentViewers.map { it.identity }.toSet()
        val previousIdentitySet = connectedViewerIdentities.toSet()

        if (emitJoinLeaveLogs) {
            (newIdentitySet - previousIdentitySet)
                .filterNot { it == localIdentity }
                .forEach { joinedIdentity ->
                    val joinedName = currentViewers.firstOrNull { it.identity == joinedIdentity }?.displayName
                        ?: abbreviateIdentity(joinedIdentity)
                    appendSystemLogToHistory(
                        getString(
                            R.string.livestream_viewer_joined_log,
                            abbreviateNameForSystemLog(joinedName),
                        ),
                    )
                }

            (previousIdentitySet - newIdentitySet)
                .filterNot { it == localIdentity }
                .forEach { leftIdentity ->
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
        currentViewers.forEach { viewer ->
            viewerNamesByIdentity[viewer.identity] = viewer.displayName
        }

        val count = currentViewers.size
        binding.tvViewerCount.text = count.toString()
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
        val viewersWithPhotos = currentViewers.map { viewer ->
            viewer.copy(
                profileImageUrl = viewModel.profileImageUrlFor(
                    viewer.identity,
                    viewer.displayName.takeUnless { it == getString(R.string.you) }.orEmpty(),
                ) ?: viewer.profileImageUrl
            )
        }
        viewersBottomSheetAdapter?.submitList(viewersWithPhotos)

        val broadcaster = currentBroadcaster
        if (broadcaster != null) {
            sheetBinding.layoutBroadcasterInfo.isVisible = true

            val source = broadcaster.displayName.ifBlank { getString(R.string.viewer_title) }
            sheetBinding.ivBroadcasterAvatar.loadAvatar(
                source,
                viewModel.profileImageUrlFor(broadcaster.identity, source)
                    ?: broadcaster.profileImageUrl,
            )
            sheetBinding.tvBroadcasterName.text = source

            val secondary = broadcaster.secondaryText.orEmpty().trim()
            sheetBinding.tvBroadcasterSecondary.text = secondary
            sheetBinding.tvBroadcasterSecondary.isVisible = secondary.isNotBlank()
        } else {
            sheetBinding.layoutBroadcasterInfo.isVisible = false
            sheetBinding.tvBroadcasterSecondary.isVisible = false
        }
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
            bottomMargin = 120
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

    private fun attachRemoteTrack(track: VideoTrack) {
        if (remoteTrack == track) return

        remoteTrack?.removeRenderer(binding.remoteRenderer)
        remoteTrack = track
        binding.remoteRenderer.setScalingType(
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
            RendererCommon.ScalingType.SCALE_ASPECT_FIT,
        )
        track.addRenderer(binding.remoteRenderer)
        binding.remoteRenderer.isVisible = true

        binding.progress.isVisible = false
    }

    private fun clearRemoteTrack() {
        remoteTrack?.removeRenderer(binding.remoteRenderer)
        remoteTrack = null
        binding.remoteRenderer.isVisible = false
    }

    private fun getFirstRemoteCameraTrack(room: Room): VideoTrack? {
        return room.remoteParticipants.values.firstOrNull()
            ?.getTrackPublication(Track.Source.CAMERA)
            ?.track as? VideoTrack
    }

    private fun tearDownRoom(clearChat: Boolean = true) {
        viewersBottomSheetDialog?.dismiss()
        viewersBottomSheetDialog = null
        viewersBottomSheetBinding = null
        viewersBottomSheetAdapter = null
        currentViewers = emptyList()
        currentBroadcaster = null
        connectedViewerIdentities.clear()
        viewerNamesByIdentity.clear()

        chatFadeJob?.cancel()
        chatFadeJob = null

        if (clearChat) {
            viewModel.clearChatItems()
        }
        chatAdapter.submitList(emptyList())
        binding.rvChatHistory.isVisible = false
        binding.remoteRenderer.isVisible = false
        binding.reactionBubbleLayer.removeAllViews()
        binding.tvViewerCount.text = "0"

        connectJob?.cancel()
        connectJob = null

        remoteTrack?.removeRenderer(binding.remoteRenderer)
        remoteTrack = null

        roomEventsJob?.cancel()
        roomEventsJob = null

        room?.disconnect()
        room?.release()
        room = null
    }

    override fun onDestroyView() {
        super.onDestroyView()

        val clearChat = activity?.isChangingConfigurations != true
        tearDownRoom(clearChat = clearChat)

        _binding = null
    }
}
