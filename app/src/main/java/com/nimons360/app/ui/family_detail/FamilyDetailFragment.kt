package com.nimons360.app.ui.family_detail

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.compose.AsyncImage
import com.bumptech.glide.Glide
import com.nimons360.app.R
import com.nimons360.app.domain.model.FamilyDetail
import com.nimons360.app.domain.model.FamilyMember
import com.nimons360.app.ui.components.AvatarImage
import com.nimons360.app.ui.theme.Nimons360Theme
import com.nimons360.app.util.QrShareHelper
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormatSymbols
import java.util.Locale
import kotlin.OptIn

@AndroidEntryPoint
class FamilyDetailFragment : Fragment() {

    private val viewModel: FamilyDetailViewModel by viewModels()

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        val showCreatedSnackbar = arguments?.getBoolean(ARG_SHOW_CREATED_SNACKBAR, false) == true
        if (showCreatedSnackbar) {
            arguments?.remove(ARG_SHOW_CREATED_SNACKBAR)
        }

        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var showJoinDialog by rememberSaveable { mutableStateOf(false) }
            var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
            var showDeepLinkJoinDialog by rememberSaveable { mutableStateOf(false) }
            var showDeepLinkAlreadyMemberDialog by rememberSaveable { mutableStateOf(false) }
            var deepLinkJoinCode by rememberSaveable { mutableStateOf<String?>(null) }
            var deepLinkHandled by rememberSaveable { mutableStateOf(false) }
            var familyCodeInput by rememberSaveable { mutableStateOf("") }
            val clipboardManager = LocalClipboardManager.current
            val coroutineScope = rememberCoroutineScope()

            var showShareSheet by rememberSaveable { mutableStateOf(false) }
            var showSendNotificationSheet by rememberSaveable { mutableStateOf(false) }
            var selectedMemberIdForGreeting by rememberSaveable { mutableStateOf<Int?>(null) }
            var notificationMessage by rememberSaveable { mutableStateOf("") }

            val showMainContent = !uiState.isLoading && uiState.family != null
            val contentAlpha by animateFloatAsState(
                targetValue = if (showMainContent) 1f else 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                label = "familyDetailAlpha"
            )
            val contentOffsetY by animateFloatAsState(
                targetValue = if (showMainContent) 0f else 18f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                label = "familyDetailOffsetY"
            )

            LaunchedEffect(Unit) {
                if (showCreatedSnackbar) {
                    snackbarHostState.showSnackbar(getString(R.string.family_created_success))
                }

                viewModel.events.collect { event ->
                    when (event) {
                        is FamilyDetailEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                        is FamilyDetailEvent.JoinFamilySuccess -> {
                            showJoinDialog = false
                            showDeepLinkJoinDialog = false
                            deepLinkJoinCode = null
                            familyCodeInput = ""
                            snackbarHostState.showSnackbar(event.message)
                        }
                    }
                }
            }

            // Deep-link prompt: join confirmation or already-member message.
            LaunchedEffect(uiState.family, uiState.deepLinkFamilyCode) {
                if (deepLinkHandled) return@LaunchedEffect
                val family = uiState.family ?: return@LaunchedEffect

                val code = uiState.deepLinkFamilyCode
                if (!code.isNullOrBlank()) {
                    deepLinkJoinCode = code
                    showDeepLinkJoinDialog = true
                    viewModel.consumeDeepLinkCode()
                    deepLinkHandled = true
                    return@LaunchedEffect
                }

                if (uiState.openedFromDeepLink && family.isMember) {
                    showDeepLinkAlreadyMemberDialog = true
                    deepLinkHandled = true
                }
            }

            Nimons360Theme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = Color.Transparent
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        colorResource(R.color.auth_bg_start),
                                        colorResource(R.color.auth_bg_end)
                                    )
                                )
                            )
                            .padding(innerPadding)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
                        ) {
                            when {
                                uiState.isLoading -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        TopBar(onBack = { findNavController().navigateUp() })
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(strokeWidth = 2.5.dp)
                                        }
                                    }
                                }

                                uiState.errorMessage != null -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        TopBar(onBack = { findNavController().navigateUp() })
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(22.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                shadowElevation = 1.dp
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(16.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = uiState.errorMessage.orEmpty(),
                                                        color = MaterialTheme.colorScheme.error,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Button(
                                                        onClick = { viewModel.loadFamilyDetail() },
                                                        shape = RoundedCornerShape(14.dp)
                                                    ) {
                                                        Text(text = stringResource(R.string.retry))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                uiState.family != null -> {
                                    val family = requireNotNull(uiState.family)
                                    FamilyDetailContent(
                                        uiState = uiState,
                                        onBack = { findNavController().navigateUp() },
                                        onShare = if (
                                            family.isMember &&
                                            !family.familyCode.isNullOrBlank()
                                        ) {
                                            { showShareSheet = true }
                                        } else {
                                            null
                                        },
                                        onCopyCode = {
                                            clipboardManager.setText(
                                                AnnotatedString(family.familyCode.orEmpty())
                                            )
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(
                                                    getString(R.string.family_code_copied)
                                                )
                                            }
                                        },
                                        onMemberClick = { member ->
                                            if (member.id != uiState.currentUserId) {
                                                selectedMemberIdForGreeting = member.id
                                                showSendNotificationSheet = true
                                            }
                                        },
                                        onBroadcast = {
                                            selectedMemberIdForGreeting = null
                                            showSendNotificationSheet = true
                                        },
                                        onLiveAction = {
                                            val destination = if (uiState.isLive) {
                                                R.id.viewerFragment
                                            } else {
                                                R.id.broadcastFragment
                                            }
                                            findNavController().navigate(
                                                destination,
                                                bundleOf("familyId" to family.id),
                                            )
                                        },
                                        onLeave = { showLeaveDialog = true },
                                        onJoin = { showJoinDialog = true },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                alpha = contentAlpha,
                                                translationY = contentOffsetY
                                            )
                                    )
                                }
                            }
                        }

                        if (showJoinDialog) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (!uiState.isSubmitting) {
                                        showJoinDialog = false
                                        viewModel.clearJoinCodeError()
                                    }
                                },
                                shape = RoundedCornerShape(20.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                title = { Text(text = stringResource(R.string.join_family)) },
                                text = {
                                    Column {
                                        Text(
                                            text = stringResource(R.string.enter_family_code),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = familyCodeInput,
                                            onValueChange = {
                                                familyCodeInput = it
                                                    .filter { char -> char.isLetter() }
                                                    .uppercase()
                                                    .take(6)
                                                viewModel.clearJoinCodeError()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            isError = !uiState.joinCodeError.isNullOrBlank(),
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                            ),
                                            placeholder = {
                                                Text(text = stringResource(R.string.family_code_placeholder))
                                            },
                                            supportingText = {
                                                val joinCodeError = uiState.joinCodeError
                                                if (!joinCodeError.isNullOrBlank()) {
                                                    Text(text = joinCodeError)
                                                }
                                            }
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { viewModel.joinFamily(familyCodeInput) },
                                        enabled = familyCodeInput.length == 6 && !uiState.isSubmitting,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(text = stringResource(R.string.join))
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { showJoinDialog = false },
                                        enabled = !uiState.isSubmitting
                                    ) {
                                        Text(text = stringResource(R.string.cancel))
                                    }
                                }
                            )
                        }

                        if (showDeepLinkJoinDialog) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (!uiState.isSubmitting) showDeepLinkJoinDialog = false
                                },
                                shape = RoundedCornerShape(20.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                title = { Text(text = stringResource(R.string.deep_link_join_title)) },
                                text = {
                                    Text(
                                        text = stringResource(
                                            R.string.deep_link_join_message,
                                            uiState.family?.name ?: uiState.familyNameFallback,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            val code = deepLinkJoinCode ?: return@Button
                                            viewModel.joinFamily(code, showErrorAsSnackbar = true)
                                        },
                                        enabled = deepLinkJoinCode != null && !uiState.isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text(text = stringResource(R.string.join))
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { showDeepLinkJoinDialog = false },
                                        enabled = !uiState.isSubmitting,
                                    ) {
                                        Text(text = stringResource(R.string.cancel))
                                    }
                                }
                            )
                        }

                        if (showDeepLinkAlreadyMemberDialog) {
                            AlertDialog(
                                onDismissRequest = { showDeepLinkAlreadyMemberDialog = false },
                                shape = RoundedCornerShape(20.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                title = { Text(text = stringResource(R.string.deep_link_already_member_title)) },
                                text = {
                                    Text(
                                        text = stringResource(
                                            R.string.deep_link_already_member_message,
                                            uiState.family?.name ?: uiState.familyNameFallback,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = { showDeepLinkAlreadyMemberDialog = false }) {
                                        Text(text = stringResource(android.R.string.ok))
                                    }
                                },
                            )
                        }

                        val family = uiState.family
                        if (showSendNotificationSheet && family != null) {
                            SendNotificationBottomSheet(
                                isBroadcast = selectedMemberIdForGreeting == null,
                                onDismiss = {
                                    showSendNotificationSheet = false
                                    selectedMemberIdForGreeting = null
                                    notificationMessage = ""
                                },
                                message = notificationMessage,
                                onMessageChange = { notificationMessage = it },
                                onSend = {
                                    val msg = notificationMessage.takeIf { it.isNotBlank() } ?: getDefaultGreeting()
                                    if (selectedMemberIdForGreeting != null) {
                                        viewModel.sendGreeting(selectedMemberIdForGreeting!!, msg)
                                    } else {
                                        viewModel.sendBroadcastMessage(msg)
                                    }
                                    showSendNotificationSheet = false
                                    selectedMemberIdForGreeting = null
                                    notificationMessage = ""
                                }
                            )
                        }

                        if (showShareSheet && family != null && !family.familyCode.isNullOrBlank()) {
                            val context = LocalContext.current
                            val deepLink = "nimons360://family/${family.id}?code=${family.familyCode}"
                            ShareFamilyBottomSheet(
                                family = family,
                                deepLink = deepLink,
                                onDismiss = { showShareSheet = false },
                                onShareLink = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, deepLink)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, getString(R.string.share_family))
                                    )
                                    showShareSheet = false
                                },
                                onShareImage = { iconBmp, qrBmp ->
                                    coroutineScope.launch {
                                        val card = withContext(Dispatchers.IO) {
                                            QrShareHelper.buildShareCard(
                                                familyName = family.name,
                                                iconBitmap = iconBmp,
                                                qrBitmap = qrBmp,
                                            )
                                        }
                                        val uri = withContext(Dispatchers.IO) {
                                            QrShareHelper.saveToCacheAndGetUri(context, card, family.id)
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(intent, getString(R.string.share_family))
                                        )
                                        showShareSheet = false
                                    }
                                }
                            )
                        }

                        if (showLeaveDialog) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (!uiState.isSubmitting) showLeaveDialog = false
                                },
                                shape = RoundedCornerShape(20.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                title = { Text(text = stringResource(R.string.leave_family)) },
                                text = {
                                    Text(
                                        text = stringResource(
                                            R.string.leave_family_confirmation,
                                            uiState.family?.name ?: uiState.familyNameFallback
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            viewModel.leaveFamily()
                                            showLeaveDialog = false
                                        },
                                        enabled = !uiState.isSubmitting,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        )
                                    ) {
                                        Text(text = stringResource(R.string.leave))
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { showLeaveDialog = false },
                                        enabled = !uiState.isSubmitting
                                    ) {
                                        Text(text = stringResource(R.string.cancel))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun getDefaultGreeting(): String {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..11 -> "Good Morning!"
            in 12..17 -> "Good Afternoon!"
            else -> "Good Night!"
        }
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    private fun SendNotificationBottomSheet(
        isBroadcast: Boolean,
        onDismiss: () -> Unit,
        message: String,
        onMessageChange: (String) -> Unit,
        onSend: () -> Unit
    ) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val configuration = LocalConfiguration.current
        val minimumSheetHeight = if (
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            configuration.screenHeightDp.dp * 0.72f
        } else {
            0.dp
        }

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minimumSheetHeight)
                    .padding(start = 20.dp, end = 20.dp, bottom = 36.dp)
            ) {
                Text(
                    text = if (isBroadcast) "Broadcast Message" else "Send Greeting",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val quickGreeting = when (hour) {
                        in 0..11 -> "Good Morning!"
                        in 12..17 -> "Good Afternoon!"
                        else -> "Good Night!"
                    }
                    Button(
                        onClick = {
                            onMessageChange(quickGreeting)
                            onSend()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                    ) {
                        Text("Quick: $quickGreeting")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = message,
                    onValueChange = onMessageChange,
                    placeholder = { Text("Custom message...") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onSend,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = message.isNotBlank()
                ) {
                    Text("Send")
                }
            }
        }
    }

    @Composable
    private fun FamilyDetailContent(
        uiState: FamilyDetailUiState,
        onBack: () -> Unit,
        onShare: (() -> Unit)?,
        onCopyCode: () -> Unit,
        onMemberClick: (FamilyMember) -> Unit,
        onBroadcast: () -> Unit,
        onLiveAction: () -> Unit,
        onLeave: () -> Unit,
        onJoin: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val family = requireNotNull(uiState.family)

        BoxWithConstraints(modifier = modifier) {
            val useTwoPaneLayout = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(
                    onBack = onBack,
                    onShare = onShare,
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (useTwoPaneLayout) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        val actionScrollState = rememberScrollState()
                        val actionScrollScope = rememberCoroutineScope()
                        val actionScrollStepPx = with(LocalDensity.current) {
                            180.dp.roundToPx()
                        }
                        Box(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(actionScrollState)
                                    .padding(bottom = 64.dp),
                            ) {
                                FamilyIdentitySection(family = family)
                                FamilyInviteSection(
                                    family = family,
                                    onCopyCode = onCopyCode,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                FamilyActions(
                                    uiState = uiState,
                                    onBroadcast = onBroadcast,
                                    onLiveAction = onLiveAction,
                                    onLeave = onLeave,
                                    onJoin = onJoin,
                                )
                            }

                            if (family.isMember && actionScrollState.canScrollForward) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.background,
                                                )
                                            )
                                        )
                                        .clickable {
                                            actionScrollScope.launch {
                                                actionScrollState.animateScrollTo(
                                                    (actionScrollState.value + actionScrollStepPx)
                                                        .coerceAtMost(actionScrollState.maxValue)
                                                )
                                            }
                                        }
                                        .padding(top = 24.dp, bottom = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.more_actions),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        MembersSection(
                            family = family,
                            currentUserId = uiState.currentUserId,
                            onMemberClick = onMemberClick,
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxSize()
                                .padding(bottom = 12.dp),
                            expandList = true,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        FamilyIdentitySection(family = family)
                        FamilyInviteSection(
                            family = family,
                            onCopyCode = onCopyCode,
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        MembersSection(
                            family = family,
                            currentUserId = uiState.currentUserId,
                            onMemberClick = onMemberClick,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        FamilyActions(
                            uiState = uiState,
                            onBroadcast = onBroadcast,
                            onLiveAction = onLiveAction,
                            onLeave = onLeave,
                            onJoin = onJoin,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun FamilyInviteSection(
        family: FamilyDetail,
        onCopyCode: () -> Unit,
    ) {
        if (family.isMember && !family.familyCode.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            FamilyInviteCodeCard(
                code = family.familyCode.orEmpty(),
                onCopyCode = onCopyCode,
            )
        }
    }

    @Composable
    private fun FamilyActions(
        uiState: FamilyDetailUiState,
        onBroadcast: () -> Unit,
        onLiveAction: () -> Unit,
        onLeave: () -> Unit,
        onJoin: () -> Unit,
    ) {
        val family = requireNotNull(uiState.family)

        if (family.isMember) {
            OutlinedButton(
                onClick = onBroadcast,
                enabled = !uiState.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_notifications),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Broadcast Message",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onLiveAction,
                enabled = !uiState.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.isLive) {
                        colorResource(R.color.primary)
                    } else {
                        colorResource(R.color.secondary_container)
                    },
                    contentColor = if (uiState.isLive) {
                        colorResource(R.color.on_primary)
                    } else {
                        colorResource(R.color.on_secondary_container)
                    },
                ),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_videocam),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isLive) {
                        uiState.liveHostName
                            ?.takeIf { it.isNotBlank() }
                            ?.let { getString(R.string.watch_member_live, it) }
                            ?: getString(R.string.watch_live)
                    } else {
                        getString(R.string.go_live)
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onLeave,
                enabled = !uiState.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorResource(R.color.signout_container),
                    contentColor = colorResource(R.color.signout_text),
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = colorResource(R.color.signout_text),
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_logout),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.leave_family),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            Button(
                onClick = onJoin,
                enabled = !uiState.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.join_family),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    @Composable
    private fun TopBar(
        onBack: () -> Unit,
        modifier: Modifier = Modifier,
        onShare: (() -> Unit)? = null,
    ) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shadowElevation = 2.dp,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (onShare != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp,
                ) {
                    IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.share_family),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun FamilyIdentitySection(family: FamilyDetail) {
        val createdDateLabel = remember(family.createdAt) {
            formatCreatedDateLabel(family.createdAt)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = family.iconUrl,
                contentDescription = stringResource(R.string.families),
                modifier = Modifier.size(96.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = family.name,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (createdDateLabel != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.created_on, createdDateLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    private fun formatCreatedDateLabel(rawTimestamp: String): String? {
        val datePart = rawTimestamp.substringBefore('T', rawTimestamp).trim()
        val dateParts = datePart.split('-')
        if (dateParts.size != 3) return datePart.ifBlank { null }

        val year = dateParts[0]
        val month = dateParts[1].toIntOrNull() ?: return datePart.ifBlank { null }
        val day = dateParts[2].toIntOrNull() ?: return datePart.ifBlank { null }

        if (month !in 1..12 || day !in 1..31) return datePart.ifBlank { null }

        val shortMonths = DateFormatSymbols.getInstance(Locale.getDefault()).shortMonths
        val monthLabel = shortMonths
            .getOrNull(month - 1)
            ?.replace(".", "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: month.toString().padStart(2, '0')

        return String.format(Locale.getDefault(), "%02d %s %s", day, monthLabel, year)
    }

    @Composable
    private fun FamilyInviteCodeCard(code: String, onCopyCode: () -> Unit) {
        var isRevealed by rememberSaveable(code) { mutableStateOf(false) }
        val normalizedCode = code
            .uppercase(Locale.getDefault())
            .filter { it.isLetterOrDigit() }
            .take(6)
        val spacedCode = normalizedCode.toCharArray().joinToString(" ")
        val codeCornerRadius = 18.dp

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.family_invite_code),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(6.dp))

                val dashedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                val borderShape = RoundedCornerShape(codeCornerRadius)
                Box(
                    modifier = Modifier
                        .widthIn(min = 166.dp, max = 186.dp)
                        .height(52.dp)
                        .drawBehind {
                            val strokeWidth = 1.dp.toPx()
                            val dashLength = 8.dp.toPx()
                            val gapLength = 6.dp.toPx()
                            drawRoundRect(
                                color = dashedBorderColor,
                                topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
                                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                cornerRadius = CornerRadius(
                                    codeCornerRadius.toPx(),
                                    codeCornerRadius.toPx()
                                ),
                                style = Stroke(
                                    width = strokeWidth,
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(dashLength, gapLength),
                                        0f
                                    )
                                )
                            )
                        }
                        .clickable { isRevealed = !isRevealed },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(borderShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f))
                            .then(if (isRevealed) Modifier else Modifier.blur(8.dp))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = spacedCode,
                            style = MaterialTheme.typography.headlineSmall,
                            letterSpacing = 0.14.em,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!isRevealed) {
                        Text(
                            text = stringResource(R.string.tap_to_reveal),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                TextButton(onClick = onCopyCode) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_content_copy),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.copy_code),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    @Composable
    private fun MembersSection(
        family: FamilyDetail,
        currentUserId: Int?,
        onMemberClick: (FamilyMember) -> Unit,
        modifier: Modifier = Modifier,
        expandList: Boolean = false,
    ) {
        Column(modifier = modifier) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.family_members),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = resources.getQuantityString(
                        R.plurals.member_count,
                        family.members.size,
                        family.members.size
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (family.isMember) {
                if (family.members.isEmpty()) {
                    Surface(
                        modifier = if (expandList) {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        } else {
                            Modifier.fillMaxWidth()
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp
                    ) {
                        Text(
                            text = stringResource(R.string.no_members_available),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    val listModifier = if (expandList) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 152.dp)
                    }
                    MemberList(
                        members = family.members,
                        currentUserId = currentUserId,
                        onMemberClick = onMemberClick,
                        modifier = listModifier,
                    )
                }
            } else {
                Surface(
                    modifier = if (expandList) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .then(if (expandList) Modifier.fillMaxSize() else Modifier)
                            .padding(14.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.not_a_member),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (family.members.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_members_available),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            val listModifier = if (expandList) {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 152.dp)
                            }
                            MemberList(
                                members = family.members,
                                currentUserId = currentUserId,
                                onMemberClick = onMemberClick,
                                modifier = listModifier,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.join_to_unlock_members),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun MemberList(
        members: List<FamilyMember>,
        currentUserId: Int?,
        onMemberClick: (FamilyMember) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(top = 2.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(
                items = members,
                key = { index, member ->
                    val identity = member.id?.toString()
                        ?: member.email.takeIf { it.isNotBlank() }
                        ?: "unknown"
                    "member-$index-$identity"
                },
            ) { _, member ->
                MemberRow(
                    member = member,
                    isCurrentUser = currentUserId != null && currentUserId == member.id,
                    onClick = { onMemberClick(member) },
                )
            }
        }
    }

    @Composable
    private fun MemberRow(
        member: FamilyMember,
        isCurrentUser: Boolean,
        onClick: () -> Unit = {}
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp,
            modifier = Modifier.clickable { onClick() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AvatarImage(
                        name = member.fullName,
                        photoUrl = member.profileImageUrl,
                        modifier = Modifier.size(36.dp),
                        textStyle = MaterialTheme.typography.labelMedium,
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = member.fullName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = member.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isCurrentUser) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = stringResource(R.string.you),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ShareFamilyBottomSheet(
        family: FamilyDetail,
        deepLink: String,
        onDismiss: () -> Unit,
        onShareLink: () -> Unit,
        onShareImage: (iconBitmap: Bitmap?, qrBitmap: Bitmap) -> Unit,
    ) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val coroutineScope = rememberCoroutineScope()
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val minimumSheetHeight = if (isLandscape) {
            configuration.screenHeightDp.dp * 0.72f
        } else {
            0.dp
        }
        val scrollState = rememberScrollState()
        val appLogoBitmap = remember(context) { QrShareHelper.loadAppLogoBitmap(context) }

        var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
        var iconBitmap by remember { mutableStateOf<Bitmap?>(null) }

        // Generate QR + load icon on first composition
        LaunchedEffect(deepLink) {
            val (qr, icon) = withContext(Dispatchers.IO) {
                val loadedIcon = runCatching {
                    Glide.with(context).asBitmap().load(family.iconUrl).submit().get()
                }.getOrNull()
                val generatedQr = QrShareHelper.generateQrBitmap(
                    deepLink,
                    appLogoBitmap ?: loadedIcon,
                )
                generatedQr to loadedIcon
            }
            qrBitmap = qr
            iconBitmap = icon
        }

        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minimumSheetHeight)
                    .padding(start = 20.dp, end = 20.dp, bottom = 36.dp)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.share_family),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                )

                // Invite card preview
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        // Gradient header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            colorResource(R.color.secondary_container),
                                            colorResource(R.color.primary),
                                        )
                                    )
                                )
                                .padding(vertical = if (isLandscape) 16.dp else 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(
                                    if (isLandscape) 8.dp else 10.dp,
                                ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(76.dp),
                                    ) {}
                                    AsyncImage(
                                        model = family.iconUrl,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape),
                                    )
                                }
                                Text(
                                    text = family.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.scan_to_join),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.75f),
                                )
                            }
                        }

                        // QR code
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .padding(if (isLandscape) 14.dp else 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = qrBitmap
                            if (bmp == null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(48.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.share_family),
                                    modifier = Modifier.size(if (isLandscape) 160.dp else 200.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 12.dp else 20.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val qr = qrBitmap ?: return@OutlinedButton
                            onShareImage(iconBitmap, qr)
                        },
                        enabled = qrBitmap != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.share_qr),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    Button(
                        onClick = onShareLink,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_send),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.share_link),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_SHOW_CREATED_SNACKBAR = "showCreatedSnackbar"
    }
}
