package com.nimons360.app.ui.families

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import coil.compose.AsyncImage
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialFilter = arguments?.getString(ARG_INITIAL_FILTER).orEmpty()
        if (initialFilter.equals(FILTER_MY_FAMILIES, ignoreCase = true)) {
            viewModel.onFilterModeChanged(FilterMode.MY_FAMILIES)
        }
    }

    private fun navigateToFamilyDetail(familyId: Int, familyName: String) {
        val action = FamiliesFragmentDirections.actionFamiliesFragmentToFamilyDetailFragment(
            familyId = familyId,
            familyName = familyName
        )
        findNavController().navigate(action)
    }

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
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_INITIAL_FILTER = "initialFilter"
        private const val FILTER_MY_FAMILIES = "my_families"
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
                model = family.iconUrl,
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
