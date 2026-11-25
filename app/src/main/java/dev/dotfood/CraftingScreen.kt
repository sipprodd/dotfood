package dev.dotfood

import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
internal fun CraftingScreen(
    favoritesState: StateFlow<FavoritesState>,
    openRecipe: (String) -> Unit,
    changeFavorite: (String, Boolean) -> Unit,
    onSettings: (SettingsPanel) -> Unit,
    model: CraftingViewModel = viewModel()
) {
    val slots by model.slots.collectAsStateWithLifecycle()
    val onlyComplete by model.onlyComplete.collectAsStateWithLifecycle()
    val favorites by favoritesState.collectAsStateWithLifecycle()
    val resultFlow = remember(model, favoritesState) { model.results(favoritesState) }
    val results by resultFlow.collectAsStateWithLifecycle()
    val selected = remember(slots) { craftingSelection(slots) }
    val current = results.takeIf { it.selection == selected }
    val matches = (if (onlyComplete) current?.completeMatches else current?.matches).orEmpty()
    val status = when {
        selected.isEmpty() -> CraftingStatus.EmptySelection
        current == null -> CraftingStatus.Loading
        else -> current.status
    }
    var showRecipes by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<ProductCategory?>(null) }
    var highlight by remember { mutableIntStateOf(-1) }
    var pulse by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val fullMessage = stringResource(R.string.craft_full)
    val focus = LocalFocusManager.current
    val searchFocused = remember { mutableStateOf(false) }
    val productGrid = rememberLazyGridState()
    val recipeList = rememberLazyListState()
    val resources = LocalResources.current
    val names = remember(resources) {
        CraftingProductCatalog.products.associate { it.id to resources.getString(it.label) }
    }
    fun requirementName(ingredient: String) =
        CraftingProductCatalog.reliableProduct(ingredient)?.let { names.getValue(it.id) } ?: ingredient
    val displayRequirement: (String) -> String = remember(names) { ::requirementName }
    val filtered = remember(query, category, names) {
        CraftingProductCatalog.products.filter { product ->
            (category == null || product.category == category) && product.matchesQuery(query, names.getValue(product.id))
        }
    }
    LaunchedEffect(pulse) {
        if (highlight >= 0) {
            delay(420)
            highlight = -1
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minProductWidth = 92.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val gridWidth = maxWidth - Layout.margin * 2
        val columns = if (gridWidth >= minProductWidth * 3 + Layout.inlineGap * 2) 3 else 2
        val header: @Composable () -> Unit = {
            DotfoodHeader(R.string.crafting_title, Modifier.fillMaxWidth(), followingItemSpacing = Layout.inlineGap, onSettings = onSettings)
        }
        val workspace: @Composable () -> Unit = {
            CraftingWorkspace(
                slots, highlight, names, onlyComplete, model::setOnlyComplete,
                reset = { model.reset(); highlight = -1 },
                onSlot = { index ->
                    if (slots[index].isEmpty()) showRecipes = false
                    else model.remove(index)
                }
            )
        }
        val tabs: @Composable () -> Unit = {
            CraftingTabs(showRecipes, matches.size, status) {
                if (it) focus.clearFocus(force = true)
                showRecipes = it
            }
        }
        Column {
            if (showRecipes) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f), state = recipeList,
                    verticalArrangement = Arrangement.spacedBy(Layout.inlineGap),
                    contentPadding = PaddingValues(start = Layout.margin, end = Layout.margin, bottom = Layout.inlineGap)
                ) {
                    item(key = "heading") { header() }
                    item(key = "workspace") { workspace() }
                    stickyHeader(key = "tabs") { tabs() }
                    if (selected.isEmpty()) {
                        item(key = "add-products") { EmptyMessage(R.string.craft_add_products) }
                    } else {
                        if (current?.networkError == true) {
                            item(key = "network-error") { RetryMessage(stringResource(R.string.craft_network_error), model::retryResults, networkError = true) }
                        }
                        if (status == CraftingStatus.Success && matches.isEmpty()) {
                            item(key = "no-matches") { EmptyMessage(R.string.craft_no_matches) }
                        }
                        if (current?.limited == true) {
                            item { CraftingMessage(R.string.craft_limited) }
                        }
                    }
                    items(matches, key = { it.recipe.id }, contentType = { "craft-recipe" }) { match ->
                        val id = match.recipe.id
                        CraftingResultCard(
                            match, displayRequirement, favorites.isSaved(id), favorites.canChange(id),
                            { openRecipe(id) }, { changeFavorite(id, it) }
                        )
                    }
                }
            } else {
                KeepSearchScrollPosition(searchFocused) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns), state = productGrid,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(start = Layout.margin, end = Layout.margin, bottom = Layout.inlineGap),
                        verticalArrangement = Arrangement.spacedBy(Layout.inlineGap),
                        horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)
                    ) {
                        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) { header() }
                        item(key = "workspace", span = { GridItemSpan(maxLineSpan) }) { workspace() }
                        stickyHeader(key = "search") {
                            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                                tabs()
                                OutlinedTextField(
                                    value = query, onValueChange = { query = it }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = Layout.grid)
                                        .onFocusChanged { searchFocused.value = it.isFocused },
                                    shape = Layout.field,
                                    label = { Text(stringResource(R.string.craft_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                                    trailingIcon = {
                                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                            Icon(painterResource(R.drawable.ic_clear), stringResource(R.string.clear_search))
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })
                                )
                            }
                        }
                        item(key = "product-categories", span = { GridItemSpan(maxLineSpan) }) {
                            ProductCategories(category) { category = it }
                        }
                        if (selected.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) { CraftingMessage(R.string.craft_add_products) }
                        }
                        if (filtered.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                EmptyMessage(R.string.craft_no_products)
                            }
                        }
                        items(filtered, key = { it.id }) { product ->
                            IngredientCard(product.emoji, names.getValue(product.id)) {
                                focus.clearFocus(force = true)
                                val index = model.add(product.id)
                                if (index == null) {
                                    if (snackbar.currentSnackbarData == null) scope.launch {
                                        snackbar.showSnackbar(fullMessage)
                                    }
                                } else {
                                    highlight = index
                                    pulse++
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun CraftingWorkspace(
    slots: List<String>,
    highlight: Int,
    names: Map<String, String>,
    complete: Boolean,
    onComplete: (Boolean) -> Unit,
    reset: () -> Unit,
    onSlot: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Layout.grid)
    ) {
        val slotSize = maxOf(Layout.touch, with(LocalDensity.current) { Type.section.lineHeight.toDp() } + Layout.grid * 2)
        Column(
            Modifier.widthIn(max = slotSize * 3 + Layout.grid * 2).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Layout.grid)
        ) {
            for (row in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(Layout.grid)) {
                    for (column in 0..2) {
                        val index = row * 3 + column
                        val product = CraftingProductCatalog.byId[slots[index]]
                        val label = if (product == null) stringResource(R.string.craft_empty_slot, index + 1)
                            else stringResource(R.string.craft_remove_slot, names.getValue(product.id))
                        val background by animateColorAsState(
                            if (index == highlight) colors.primary else colors.surface
                        )
                        Surface(
                            onClick = { onSlot(index) },
                            modifier = Modifier.weight(1f).aspectRatio(1f).semantics { contentDescription = label },
                            shape = Layout.field, color = background, border = BorderStroke(1.dp, colors.outlineVariant)
                        ) {
                            Box(Modifier.padding(Layout.grid), contentAlignment = Alignment.Center) {
                                Text(
                                    product?.emoji ?: "+",
                                    Modifier.clearAndSetSemantics { },
                                    style = Type.section,
                                    color = if (index == highlight) colors.onPrimary else colors.onSurface,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val toggle: @Composable (Modifier) -> Unit = { modifier ->
                Row(
                    modifier.heightIn(min = Layout.touch)
                        .toggleable(complete, role = Role.Switch, onValueChange = onComplete),
                    horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.craft_only_complete), Modifier.weight(1f),
                        style = Type.body, color = colors.onBackground)
                    Switch(checked = complete, onCheckedChange = null)
                }
            }
            val resetButton: @Composable () -> Unit = {
                TextButton(onClick = reset, enabled = slots.any(String::isNotEmpty)) {
                    Text(stringResource(R.string.reset), style = Type.caption)
                }
            }
            if (maxWidth >= 260.dp * fontScale) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap),
                    verticalAlignment = Alignment.CenterVertically) {
                    toggle(Modifier.weight(1f))
                    resetButton()
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    toggle(Modifier.fillMaxWidth())
                    resetButton()
                }
            }
        }
    }
}

@Composable
private fun CraftingTabs(showRecipes: Boolean, count: Int, status: CraftingStatus, select: (Boolean) -> Unit) {
    val resultsLabel = when (status) {
        CraftingStatus.EmptySelection -> stringResource(R.string.craft_results_title)
        CraftingStatus.Loading -> ""
        CraftingStatus.Error -> stringResource(R.string.craft_results_error)
        CraftingStatus.Partial -> if (count == 0) stringResource(R.string.craft_results_partial)
            else pluralStringResource(R.plurals.craft_results, count, count)
        CraftingStatus.Success -> pluralStringResource(R.plurals.craft_results, count, count)
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.background).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Layout.grid)
    ) {
        listOf(false, true).forEach { recipes ->
            val active = recipes == showRecipes
            Box(
                Modifier.weight(1f).heightIn(min = Layout.touch).clip(Layout.field)
                    .background(if (active) colors.surfaceContainerHigh else colors.background)
                    .selectable(active, role = Role.Tab, onClick = { select(recipes) })
                    .padding(Layout.inlineGap),
                contentAlignment = Alignment.Center
            ) {
                if (recipes && status == CraftingStatus.Loading) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Layout.grid),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.craft_results_loading), style = Type.card,
                            color = if (active) colors.primary else colors.onSurfaceVariant)
                    }
                } else {
                    Text(
                        if (recipes) resultsLabel else stringResource(R.string.craft_products),
                        style = Type.card, color = if (active) colors.primary else colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductCategories(selected: ProductCategory?, onSelect: (ProductCategory?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().nestedScroll(HorizontalRowScroll).horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)
    ) {
        (listOf(null) + ProductCategory.entries).forEach { item ->
            FilterChip(
                selected = selected == item, onClick = { onSelect(item) },
                label = { Text(stringResource(item?.label ?: R.string.craft_category_all), style = Type.caption) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary
                )
            )
        }
    }
}

@Composable
private fun IngredientCard(emoji: String, label: String, onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val emojiHeight = with(density) { 38.sp.toDp() }.coerceAtLeast(44.dp)
    val labelHeight = with(density) { Type.caption.lineHeight.toDp() * 2 }
    Surface(
        onClick = onAdd, shape = Layout.field, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(Layout.grid), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(emojiHeight), contentAlignment = Alignment.Center) {
                Text(emoji, Modifier.clearAndSetSemantics { }, fontSize = 30.sp)
            }
            Box(Modifier.fillMaxWidth().height(labelHeight), contentAlignment = Alignment.Center) {
                Text(label, style = Type.caption, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, color = colors.onSurface)
            }
        }
    }
}

@Composable
private fun CraftingResultCard(
    match: CraftingMatch,
    name: (String) -> String,
    saved: Boolean,
    enabled: Boolean,
    open: () -> Unit,
    save: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = open, shape = Layout.card, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(Layout.inlineGap), verticalArrangement = Arrangement.spacedBy(Layout.grid)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(Layout.field).background(colors.surfaceContainerHigh)) {
                    RecipePhoto(match.recipe.photo)
                }
                Column(Modifier.weight(1f)) {
                    Text(match.recipe.name, style = Type.card, color = colors.onSurface,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (!match.recipe.category.isNullOrBlank() || !match.recipe.area.isNullOrBlank()) {
                        RecipeCardMetadata(match.recipe.category, match.recipe.area)
                    }
                }
                FavoriteButton(saved, enabled, save)
            }
            Text(stringResource(R.string.craft_progress, match.matched, match.total),
                style = Type.caption, color = colors.onSurfaceVariant)
            if (match.missing.isEmpty()) {
                Text(stringResource(R.string.craft_ready), style = Type.body, color = colors.primary)
            } else {
                val missingText = remember(match.missing, name) { match.missing.joinToString(", ", transform = name) }
                Text(stringResource(R.string.craft_missing, match.missing.size, missingText),
                    style = Type.body, color = colors.onSurface)
                if (match.conditional.isNotEmpty()) {
                    val conditionalText = remember(match.conditional) { match.conditional.joinToString(", ") }
                    Text(stringResource(R.string.craft_check_variety, conditionalText),
                        style = Type.caption, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CraftingMessage(resource: Int) {
    Text(stringResource(resource), style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
