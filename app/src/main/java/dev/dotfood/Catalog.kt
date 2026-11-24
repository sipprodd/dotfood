package dev.dotfood

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.first
import dev.dotfood.data.Recipe

@Composable
internal fun Catalog(
    resetRequest: Int,
    onOpen: (String) -> Unit,
    onSettings: (SettingsPanel) -> Unit,
    favorites: FavoritesState,
    onFavoriteChange: (String, Boolean) -> Unit,
    home: HomeViewModel = viewModel()
) {
    val observedState by home.state.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    val colors = MaterialTheme.colorScheme
    val query = rememberTextFieldState()
    var filters by rememberSaveable(stateSaver = FilterSelectionSaver) { mutableStateOf(emptyMap()) }
    val criteria = SearchCriteria(query.text.toString().trim(), filters.recipeFilters())
    val allergens = filters.excludedAllergens()
    val requestedState = observedState.takeIf { it.criteria == criteria && it.allergens == allergens }
        ?: CatalogState(allergens = allergens)
    var lastShown by remember { mutableStateOf<CatalogState?>(null) }
    if (!requestedState.loading || requestedState.recipes.isNotEmpty()) {
        SideEffect { lastShown = requestedState }
    }
    val state = if (requestedState.loading && requestedState.recipes.isEmpty()) {
        // Keep the scroll anchor while the new query loads, provided the recipes
        // were checked against the same allergen exclusions.
        val previous = lastShown?.takeIf { it.allergens == allergens }
        requestedState.copy(
            recipes = previous?.recipes.orEmpty(),
            allergenCheckIncomplete = previous?.allergenCheckIncomplete == true
        )
    } else requestedState
    LaunchedEffect(home) {
        snapshotFlow { SearchCriteria(query.text.toString().trim(), filters.recipeFilters()) to filters.excludedAllergens() }
            .collect { (selection, excluded) -> home.updateSearch(selection, excluded) }
    }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var lastReset by rememberSaveable { mutableIntStateOf(resetRequest) }
    val keyboard = LocalSoftwareKeyboardController.current
    val inputFocused = remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(resetRequest) {
        if (lastReset != resetRequest) {
            lastReset = resetRequest
            focus.clearFocus(force = true)
            keyboard?.hide()
            showFilters = false
            grid.animateScrollToItem(0)
        }
    }
    val pinned by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    LaunchedEffect(grid, state.page, state.recipes.size, state.hasMore, state.loading, state.error) {
        if (state.hasMore && !state.loading && !state.error) {
            snapshotFlow {
                val layout = grid.layoutInfo
                val last = layout.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
                last >= 0 && last >= layout.totalItemsCount - 8
            }.collect { nearEnd -> if (nearEnd) home.loadMore() }
        }
    }
    KeepSearchScrollPosition(inputFocused) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2), state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Layout.margin, end = Layout.margin, bottom = Layout.margin),
            verticalArrangement = Arrangement.spacedBy(Layout.gap),
            horizontalArrangement = Arrangement.spacedBy(Layout.gap)
        ) {
            item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
                DotfoodHeader(
                    R.string.catalog, Modifier.fillMaxWidth(),
                    followingItemSpacing = Layout.gap, onSettings = onSettings
                )
            }
            stickyHeader(key = "controls") {
                CatalogControls(
                    query, pinned, filters,
                    onOpenFilters = {
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                        showFilters = true
                    },
                    onRemove = { section, label -> filters = filters.toggle(section, label) },
                    onFocus = { inputFocused.value = it }
                )
            }
            if (state.allergenCheckIncomplete) {
                item(key = "allergen-check-incomplete", span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.allergen_check_incomplete),
                        style = Type.caption, color = colors.onSurfaceVariant)
                }
            }
            items(state.recipes, key = { "meal-${it.id}" }, contentType = { "recipe" }) { recipe ->
                var details by remember(recipe.id) { mutableStateOf<Recipe?>(null) }
                LaunchedEffect(recipe.id, recipe.category, recipe.area) {
                    if ((recipe.category.isNullOrBlank() || recipe.area.isNullOrBlank()) && details == null) {
                        val key = "meal-${recipe.id}"
                        snapshotFlow { grid.layoutInfo.visibleItemsInfo.any { it.key == key } }.first { it }
                        details = home.cardDetails(recipe.id)
                    }
                }
                RecipeCard(
                    recipe, favorites.isSaved(recipe.id), favorites.canChange(recipe.id),
                    { onOpen(recipe.id) }, { onFavoriteChange(recipe.id, it) }, details
                ) {
                    RecipePhoto(recipe.photo)
                }
            }
            if (state.loading) {
                if (state.recipes.isEmpty()) {
                    items(6, key = { "skeleton-$it" }, contentType = { "skeleton" }) { index ->
                        val modifier = if (index == 0) {
                            val label = stringResource(R.string.loading_recipes)
                            Modifier.semantics { contentDescription = label }
                        } else Modifier
                        Skeleton(modifier)
                    }
                } else {
                    item(key = "loading-more", span = { GridItemSpan(maxLineSpan) }) {
                        val label = stringResource(R.string.loading_recipes)
                        Box(Modifier.fillMaxWidth().padding(vertical = Layout.inlineGap),
                            contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                Modifier.size(24.dp).semantics { contentDescription = label },
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            } else if (state.error) {
                item(key = "catalog-error", span = { GridItemSpan(maxLineSpan) }) {
                    RetryMessage(
                        stringResource(if (state.recipes.isEmpty()) R.string.load_catalog_error else R.string.load_categories_error),
                        home::retry, networkError = true
                    )
                }
            } else if (state.recipes.isEmpty()) {
                item(key = "catalog-empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyMessage(if (criteria.active || allergens.isNotEmpty()) R.string.no_results else R.string.no_recipes)
                }
            }
        }
    }
    if (showFilters) {
        CatalogFilterSheet(
            applied = filters,
            onDismiss = { showFilters = false },
            onApply = {
                filters = it
                showFilters = false
            }
        )
    }
}

@Composable
private fun Skeleton(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(Layout.card).background(colors.surface)) {
        Spacer(Modifier.fillMaxWidth().aspectRatio(1.25f).background(colors.surfaceContainerHigh))
        Column(Modifier.padding(Layout.gap).clearAndSetSemantics { }) {
            Box(contentAlignment = androidx.compose.ui.Alignment.CenterStart) {
                Text("", Modifier.fillMaxWidth().alpha(0f), style = Type.card, minLines = 2, maxLines = 2)
                Spacer(Modifier.fillMaxWidth(.8f).height(16.dp).background(colors.surfaceContainerHigh, CircleShape))
            }
            Spacer(Modifier.height(Layout.grid))
            Box(contentAlignment = androidx.compose.ui.Alignment.CenterStart) {
                Text("", Modifier.fillMaxWidth().alpha(0f), style = Type.caption, maxLines = 1)
                Spacer(Modifier.fillMaxWidth(.5f).height(12.dp).background(colors.surfaceContainerHigh, CircleShape))
            }
        }
    }
}

@Composable
internal fun EmptyMessage(label: Int) {
    Text(
        stringResource(label),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun RetryMessage(message: String, retry: () -> Unit, networkError: Boolean = false) {
    val text = if (networkError && noInternetConnection()) stringResource(R.string.no_internet) else message
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Layout.grid)) {
        Text(text, style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = retry) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun noInternetConnection(): Boolean {
    val context = LocalContext.current
    // Read once when an actionable network error enters composition.
    return remember(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        if (connectivity == null) false
        else {
            val network = connectivity.activeNetwork
            network == null || connectivity.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == false
        }
    }
}
