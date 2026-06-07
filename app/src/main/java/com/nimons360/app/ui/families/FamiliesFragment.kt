package com.nimons360.app.ui.families

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nimons360.app.R
import com.nimons360.app.ui.theme.Nimons360Theme
import dagger.hilt.android.AndroidEntryPoint

private val familiesDisplayFont = FontFamily(Font(R.font.plus_jakarta_sans))
private val familiesHeaderStyle = TextStyle(
    fontFamily = familiesDisplayFont,
    fontWeight = FontWeight.Bold,
    fontSize = 32.sp,
    lineHeight = 40.sp,
    letterSpacing = (-0.64).sp
)
private val familiesSectionHeaderStyle = TextStyle(
    fontFamily = familiesDisplayFont,
    fontWeight = FontWeight.Bold,
    fontSize = 22.sp,
    lineHeight = 28.sp
)

@AndroidEntryPoint
class FamiliesFragment : Fragment() {

    private val viewModel: FamiliesViewModel by viewModels()

    private fun navigateToFamilyDetail(familyId: Int, familyName: String) {
        val action = FamiliesFragmentDirections.actionFamiliesFragmentToFamilyDetailFragment(
            familyId = familyId,
            familyName = familyName
        )
        findNavController().navigate(action)
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            Nimons360Theme {
                val viewState by viewModel.viewState.collectAsState()
                val listState = rememberLazyListState()
                val snackbarHostState = remember { SnackbarHostState() }
                val refreshState = rememberPullToRefreshState()
                val enterAnim = remember {
                    Animatable(if (savedInstanceState == null) 0f else 1f)
                }
                var previousFilterMode by rememberSaveable {
                    mutableStateOf(viewState.filterMode)
                }
                val retryLabel = stringResource(R.string.retry)

                LaunchedEffect(savedInstanceState) {
                    if (savedInstanceState == null) {
                        enterAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 300)
                        )
                    }
                }

                LaunchedEffect(viewState.filterMode) {
                    if (previousFilterMode != viewState.filterMode) {
                        listState.scrollToItem(0)
                        previousFilterMode = viewState.filterMode
                    }
                }

                LaunchedEffect(viewState.error) {
                    viewState.error?.let { message ->
                        val result = snackbarHostState.showSnackbar(
                            message = message,
                            actionLabel = retryLabel
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.fetchFamilies()
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 16.dp)
                            .graphicsLayer {
                                alpha = enterAnim.value
                                translationY = (1f - enterAnim.value) * 18f
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.families),
                            style = familiesHeaderStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 16.dp)
                        )

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            if (maxWidth >= 600.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    FamilySearchField(
                                        query = viewState.searchQuery,
                                        onQueryChanged = viewModel::onSearchQueryChanged,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FamilyFilters(
                                        selectedMode = viewState.filterMode,
                                        onModeSelected = viewModel::onFilterModeChanged
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    FamilySearchField(
                                        query = viewState.searchQuery,
                                        onQueryChanged = viewModel::onSearchQueryChanged,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    FamilyFilters(
                                        selectedMode = viewState.filterMode,
                                        onModeSelected = viewModel::onFilterModeChanged
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        PullToRefreshBox(
                            state = refreshState,
                            isRefreshing = viewState.isRefreshing,
                            onRefresh = { viewModel.fetchFamilies(isRefresh = true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            indicator = {
                                PullToRefreshDefaults.Indicator(
                                    modifier = Modifier.align(Alignment.TopCenter),
                                    isRefreshing = viewState.isRefreshing,
                                    state = refreshState,
                                    color = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                )
                            }
                        ) {
                            when {
                                viewState.isLoading && viewState.filteredFamiliesCount == 0 -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }

                                viewState.filteredFamiliesCount == 0 -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.no_families_discover),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                else -> {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .simpleVerticalScrollbar(listState),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            bottom = 120.dp
                                        )
                                    ) {
                                        if (viewState.pinnedFamilies.isNotEmpty()) {
                                            item(key = "header_pinned_${viewState.filterMode}") {
                                                Text(
                                                    text = stringResource(R.string.pinned),
                                                    style = familiesSectionHeaderStyle,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier
                                                        .animateItem()
                                                        .padding(bottom = 6.dp, top = 12.dp)
                                                )
                                            }
                                            items(
                                                viewState.pinnedFamilies,
                                                key = { "pinned_${viewState.filterMode}_${it.id}" }
                                            ) { family ->
                                                FamilyItemCard(
                                                    family = family,
                                                    onPinClick = {
                                                        viewModel.togglePin(family.id, family.isPinned)
                                                    },
                                                    onClick = {
                                                        navigateToFamilyDetail(family.id, family.name)
                                                    },
                                                    modifier = Modifier
                                                        .animateItem()
                                                        .zIndex(1f)
                                                )
                                            }
                                        }

                                        if (viewState.otherFamilies.isNotEmpty()) {
                                            item(key = "header_all_${viewState.filterMode}") {
                                                Text(
                                                    text = stringResource(R.string.all_families),
                                                    style = familiesSectionHeaderStyle,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier
                                                        .animateItem()
                                                        .padding(bottom = 6.dp, top = 12.dp)
                                                )
                                            }

                                            items(
                                                viewState.otherFamilies,
                                                key = { "other_${viewState.filterMode}_${it.id}" }
                                            ) { family ->
                                                FamilyItemCard(
                                                    family = family,
                                                    onPinClick = {
                                                        viewModel.togglePin(family.id, family.isPinned)
                                                    },
                                                    onClick = {
                                                        navigateToFamilyDetail(family.id, family.name)
                                                    },
                                                    modifier = Modifier
                                                        .animateItem()
                                                        .zIndex(0f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 80.dp)
                    )
                }
            }
        }
    }

    @Composable
    private fun FamilySearchField(
        query: String,
        onQueryChanged: (String) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            modifier = modifier,
            placeholder = { Text(stringResource(R.string.search_by_family_name)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.search)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )
    }

    @Composable
    private fun FamilyFilters(
        selectedMode: FilterMode,
        onModeSelected: (FilterMode) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedMode == FilterMode.ALL,
                onClick = { onModeSelected(FilterMode.ALL) },
                label = { Text(stringResource(R.string.all_families)) }
            )
            FilterChip(
                selected = selectedMode == FilterMode.MY_FAMILIES,
                onClick = { onModeSelected(FilterMode.MY_FAMILIES) },
                label = { Text(stringResource(R.string.my_families)) }
            )
        }
    }
}

@Composable
fun FamilyItemCard(
    family: UiFamily,
    onPinClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(family.iconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = family.name, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = onPinClick) {
                Icon(
                    imageVector = if (family.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = "Pin"
                )
            }
        }
    }
}

@Composable
fun Modifier.simpleVerticalScrollbar(
    state: LazyListState,
    width: Dp = 4.dp
): Modifier {
    val targetAlpha = if (state.isScrollInProgress) 1f else 0f
    val duration = if (state.isScrollInProgress) 150 else 500

    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration),
        label = "familiesScrollbarAlpha"
    )

    return drawWithContent {
        drawContent()

        val firstVisibleElementIndex = state.layoutInfo.visibleItemsInfo.firstOrNull()?.index
        if (firstVisibleElementIndex == null || state.layoutInfo.totalItemsCount == 0) return@drawWithContent

        val totalItems = state.layoutInfo.totalItemsCount
        val visibleItems = state.layoutInfo.visibleItemsInfo.size

        if (visibleItems >= totalItems) return@drawWithContent

        val scrollbarHeight = size.height * (visibleItems.toFloat() / totalItems)
        val scrollPercentage = state.firstVisibleItemIndex.toFloat() / (totalItems - visibleItems)
        val scrollY = (size.height - scrollbarHeight) * scrollPercentage

        drawRoundRect(
            color = Color.LightGray.copy(alpha = alpha * 0.7f),
            topLeft = Offset(this.size.width - width.toPx(), scrollY),
            size = Size(width.toPx(), scrollbarHeight),
            cornerRadius = CornerRadius(width.toPx() / 2, width.toPx() / 2)
        )
    }
}
