package dev.dotfood

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
internal fun Catalog(
    resetRequest: Int,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    favorites: FavoritesState,
    onFavoriteChange: (String, Boolean) -> Unit,
    intro: MotionIntro,
    home: HomeViewModel = viewModel()
) {
    val observedState by home.state.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    val colors = MaterialTheme.colorScheme
    val query = rememberTextFieldState()
    var filters by rememberSaveable(stateSaver = FilterSelectionSaver) { mutableStateOf(emptyMap()) }
    val criteria = SearchCriteria(query.text.toString().trim(), filters.recipeFilters())
    val allergens = filters.excludedAllergens()
    val state = observedState.takeIf { it.criteria == criteria && it.allergens == allergens }
        ?: CatalogState()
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
            query.clearText()
            filters = emptyMap()
            showFilters = false
            grid.scrollToItem(0)
        }
    }
    val dismissKeyboardOnDrag = remember(focus) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (inputFocused.value && source == NestedScrollSource.UserInput && available.y != 0f) {
                    focus.clearFocus()
                }
                return Offset.Zero
            }
        }
    }
    val pinned by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    LaunchedEffect(grid, state.recipes.size, state.hasMore, state.loading, state.error) {
        if (state.hasMore && !state.loading && !state.error) {
            snapshotFlow {
                val layout = grid.layoutInfo
                val last = layout.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
                last >= 0 && last >= layout.totalItemsCount - 8
            }.collect { nearEnd -> if (nearEnd) home.loadMore() }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2), state = grid, modifier = Modifier.fillMaxSize().nestedScroll(dismissKeyboardOnDrag),
        contentPadding = PaddingValues(start = Layout.margin, end = Layout.margin, bottom = Layout.margin),
        verticalArrangement = Arrangement.spacedBy(Layout.gap),
        horizontalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                BrandHeader(Modifier.fillMaxWidth(), onSettings, intro)
                Text(stringResource(R.string.catalog), Modifier.padding(top = Layout.margin)
                    .introReveal(intro, 1350, 1700).semantics { heading() },
                    style = Type.display.copy(lineHeight = 42.sp), color = colors.onBackground)
            }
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
                onFocus = { inputFocused.value = it },
                intro = intro
            )
        }
        if (state.allergenCheckIncomplete) {
            item(key = "allergen-check-incomplete", span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.allergen_check_incomplete),
                    style = Type.caption, color = colors.onSurfaceVariant)
            }
        }
        itemsIndexed(state.recipes, key = { _, recipe -> "meal-${recipe.id}" },
            contentType = { _, _ -> "recipe" }) { index, recipe ->
            Box(Modifier.fillMaxWidth().then(if (index < 6) Modifier.introReveal(intro, 1400, 1850)
                else Modifier)) {
                RecipeCard(
                    recipe, favorites.isSaved(recipe.id), favorites.canChange(recipe.id),
                    { onOpen(recipe.id) }, { onFavoriteChange(recipe.id, it) }
                ) {
                    RecipePhoto(recipe.photo)
                }
            }
        }
        if (state.loading) {
            if (state.recipes.isEmpty()) {
                item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    val label = stringResource(R.string.loading_recipes)
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = label })
                }
            }
            items(if (state.recipes.isEmpty()) 6 else 2,
                key = { "skeleton-$it" }, contentType = { "skeleton" }) { Skeleton() }
        } else if (state.error) {
            item(key = "catalog-error", span = { GridItemSpan(maxLineSpan) }) {
                RetryMessage(
                    stringResource(if (state.recipes.isEmpty()) R.string.load_catalog_error else R.string.load_categories_error),
                    home::retry
                )
            }
        } else if (state.recipes.isEmpty()) {
            item(key = "catalog-empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(if (criteria.active || allergens.isNotEmpty()) R.string.no_results else R.string.no_recipes),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = Type.body, color = colors.onSurfaceVariant
                )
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
private fun Skeleton() {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(Layout.card).background(colors.surface)) {
        Spacer(Modifier.fillMaxWidth().aspectRatio(1.25f).background(colors.surfaceContainerHigh))
        Column(Modifier.padding(Layout.gap), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.fillMaxWidth(.8f).height(16.dp).background(colors.surfaceContainerHigh, CircleShape))
            Spacer(Modifier.fillMaxWidth(.5f).height(12.dp).background(colors.surfaceContainerHigh, CircleShape))
        }
    }
}

@Composable
internal fun RetryMessage(message: String, retry: () -> Unit) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Layout.grid)) {
        Text(message, style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = retry) { Text(stringResource(R.string.retry)) }
    }
}
