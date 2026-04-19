package com.nimons360.app.ui.family_detail

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.compose.AsyncImage
import com.nimons360.app.R
import com.nimons360.app.domain.model.FamilyDetail
import com.nimons360.app.domain.model.FamilyMember
import com.nimons360.app.ui.theme.Nimons360Theme
import com.nimons360.app.util.toAvatarColor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols
import java.util.Locale

@AndroidEntryPoint
class FamilyDetailFragment : Fragment() {

    private val viewModel: FamilyDetailViewModel by viewModels()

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
            var familyCodeInput by rememberSaveable { mutableStateOf("") }
            val clipboardManager = LocalClipboardManager.current
            val coroutineScope = rememberCoroutineScope()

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
                            familyCodeInput = ""
                            snackbarHostState.showSnackbar(event.message)
                        }
                    }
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
                                    val familyScrollState = rememberScrollState()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                alpha = contentAlpha,
                                                translationY = contentOffsetY
                                            )
                                            .verticalScroll(familyScrollState)
                                    ) {
                                        TopBar(
                                            onBack = { findNavController().navigateUp() },
                                            modifier = Modifier
                                                .zIndex(10f)
                                                .graphicsLayer {
                                                    translationY = familyScrollState.value.toFloat()
                                                }
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))

                                        FamilyIdentitySection(family = family)

                                        if (family.isMember && !family.familyCode.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            FamilyInviteCodeCard(
                                                code = family.familyCode.orEmpty(),
                                                onCopyCode = {
                                                    clipboardManager.setText(AnnotatedString(family.familyCode.orEmpty()))
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            getString(R.string.family_code_copied)
                                                        )
                                                    }
                                                }
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(20.dp))

                                        MembersSection(
                                            family = family,
                                            currentUserId = uiState.currentUserId
                                        )

                                        Spacer(modifier = Modifier.height(16.dp))

                                        if (family.isMember) {
                                            Button(
                                                onClick = {
                                                    if (uiState.isLive) {
                                                        findNavController().navigate(
                                                            R.id.viewerFragment,
                                                            bundleOf("familyId" to family.id),
                                                        )
                                                    } else {
                                                        findNavController().navigate(
                                                            R.id.broadcastFragment,
                                                            bundleOf("familyId" to family.id),
                                                        )
                                                    }
                                                },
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
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = if (uiState.isLive) {
                                                        uiState.liveHostName?.takeIf { it.isNotBlank() }
                                                            ?.let {
                                                                getString(
                                                                    R.string.watch_member_live,
                                                                    it,
                                                                )
                                                            }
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
                                                onClick = { showLeaveDialog = true },
                                                enabled = !uiState.isSubmitting,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(52.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = colorResource(R.color.signout_container),
                                                    contentColor = colorResource(R.color.signout_text)
                                                ),
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = colorResource(R.color.signout_text)
                                                ),
                                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_logout),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = stringResource(R.string.leave_family),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = { showJoinDialog = true },
                                                enabled = !uiState.isSubmitting,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(54.dp),
                                                shape = RoundedCornerShape(20.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                )
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.join_family),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(24.dp))
                                    }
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

    @Composable
    private fun TopBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
        Surface(
            modifier = modifier,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 2.dp
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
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
        currentUserId: Int?
    ) {
        Column {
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
                        modifier = Modifier.fillMaxWidth(),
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 152.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 2.dp, bottom = 6.dp)
                    ) {
                        family.members.forEachIndexed { index, member ->
                            MemberRow(
                                member = member,
                                isCurrentUser = currentUserId != null && currentUserId == member.id
                            )
                            if (index < family.members.lastIndex) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 152.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = 2.dp, bottom = 6.dp)
                            ) {
                                family.members.forEachIndexed { index, member ->
                                    MemberRow(member = member, isCurrentUser = false)
                                    if (index < family.members.lastIndex) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                }
                            }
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
    private fun MemberRow(member: FamilyMember, isCurrentUser: Boolean) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 1.dp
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
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = Color(member.fullName.toAvatarColor())
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = member.fullName.firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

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

    companion object {
        private const val ARG_SHOW_CREATED_SNACKBAR = "showCreatedSnackbar"
    }
}
