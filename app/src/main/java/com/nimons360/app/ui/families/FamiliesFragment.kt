package com.nimons360.app.ui.families

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.compose.AsyncImage
import com.nimons360.app.R
import coil.request.ImageRequest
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

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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

                val enterAnim = remember { Animatable(0f) }

                LaunchedEffect(Unit) {
                    enterAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 320,
                            easing = { fraction ->
                                android.view.animation.OvershootInterpolator().getInterpolation(fraction)
                            }
                        )
                    )
                }

                LaunchedEffect(viewState.filterMode) {
                    listState.scrollToItem(0)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.families),
                        style = familiesHeaderStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    OutlinedTextField(
                        value = viewState.searchQuery,
                        onValueChange = { viewModel.onSearchQueryChanged(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search by family name") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = viewState.filterMode == FilterMode.ALL,
                            onClick = { viewModel.onFilterModeChanged(FilterMode.ALL) },
                            label = { Text("All") }
                        )
                        FilterChip(
                            selected = viewState.filterMode == FilterMode.MY_FAMILIES,
                            onClick = { viewModel.onFilterModeChanged(FilterMode.MY_FAMILIES) },
                            label = { Text("My Families") }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (viewState.isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (viewState.error != null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = viewState.error.orEmpty(),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        val filteredList = viewState.families.filter {
                            val matchesSearch =
                                it.name.contains(viewState.searchQuery, ignoreCase = true)
                            val matchesTab =
                                if (viewState.filterMode == FilterMode.MY_FAMILIES) it.isMyFamily else true
                            matchesSearch && matchesTab
                        }

                        val pinnedFamilies = filteredList.filter { it.isPinned }
                        val otherFamilies = filteredList.filterNot { it.isPinned }

                        @OptIn(ExperimentalFoundationApi::class)
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (pinnedFamilies.isNotEmpty()) {
                                item(key = "header_pinned") {
                                    Text(
                                        text = stringResource(R.string.pinned),
                                        style = familiesSectionHeaderStyle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .animateItem()
                                            .padding(bottom = 6.dp, top = 12.dp)
                                    )
                                }
                                items(pinnedFamilies, key = { it.id }) { family ->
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

                            if (otherFamilies.isNotEmpty()) {
                                item(key = "header_all") {
                                    Text(
                                        text = stringResource(R.string.all_families),
                                        style = familiesSectionHeaderStyle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .animateItem()
                                            .padding(bottom = 6.dp, top = 12.dp)
                                    )
                                }

                                items(otherFamilies, key = { it.id }) { family ->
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
                LaunchedEffect(viewState.error) {
                    viewState.error?.let {
                        val result = snackbarHostState.showSnackbar(
                            message = it,
                            actionLabel = "Retry"
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.fetchFamilies()
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(vertical = 16.dp)
                            .graphicsLayer {
                                alpha = enterAnim.value
                                translationY = (1f - enterAnim.value) * 18f
                            }
                    ) {
                        Text(
                            text = "Families",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp).padding(bottom = 16.dp)
                        )

                        OutlinedTextField(
                            value = viewState.searchQuery,
                            onValueChange = { viewModel.onSearchQueryChanged(it) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 0.dp),
                            placeholder = { Text("Search by family name") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = viewState.filterMode == FilterMode.ALL,
                                onClick = { viewModel.onFilterModeChanged(FilterMode.ALL) },
                                label = { Text("All") }
                            )
                            FilterChip(
                                selected = viewState.filterMode == FilterMode.MY_FAMILIES,
                                onClick = { viewModel.onFilterModeChanged(FilterMode.MY_FAMILIES) },
                                label = { Text("My Families") }
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        val refreshState = rememberPullToRefreshState()
                        PullToRefreshBox(
                            state = refreshState,
                            isRefreshing = viewState.isRefreshing,
                            onRefresh = { viewModel.fetchFamilies(isRefresh = true) },
                            modifier = Modifier.fillMaxSize(),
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
                            if (viewState.isLoading && viewState.filteredFamiliesCount == 0) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            } else if (viewState.filteredFamiliesCount == 0) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(64.dp).padding(bottom = 16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "No families found",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                @OptIn(ExperimentalFoundationApi::class)
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .simpleVerticalScrollbar(listState),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp)
                                ) {
                                    if (viewState.pinnedFamilies.isNotEmpty()) {
                                        item(key = "header_pinned_${viewState.filterMode}") {
                                            Text(
                                                text = "Pinned",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .animateItem()
                                                    .padding(bottom = 6.dp, top = 12.dp)
                                            )
                                        }
                                        items(viewState.pinnedFamilies, key = { "${viewState.filterMode}_${it.id}" }) { family ->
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
                                                text = "All Families",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .animateItem()
                                                    .padding(bottom = 6.dp, top = 12.dp)
                                            )
                                        }

                                        items(viewState.otherFamilies, key = { "${viewState.filterMode}_${it.id}" }) { family ->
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
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)
                    )
                }
            }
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
    state: androidx.compose.foundation.lazy.LazyListState,
    width: androidx.compose.ui.unit.Dp = 4.dp
): Modifier {
    val targetAlpha = if (state.isScrollInProgress) 1f else 0f
    val duration = if (state.isScrollInProgress) 150 else 500

    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration)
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
