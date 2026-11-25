package dev.dotfood

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import dev.dotfood.data.Recipe
import java.util.Locale
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal enum class FavoritesSort(val label: Int) {
    Recent(R.string.sort_recent), Oldest(R.string.sort_oldest), NameAsc(R.string.sort_name_asc),
    NameDesc(R.string.sort_name_desc), Category(R.string.sort_category), Cuisine(R.string.cuisine);

    fun groupLabel(recipe: Recipe): String? = when (this) {
        Category -> recipe.category
        Cuisine -> recipe.area
        else -> null
    }?.trim()?.takeIf { it.isNotEmpty() }

    fun order(recipes: Collection<Recipe>): List<Recipe> {
        // Room supplies savedAt DESC, id ASC; the snapshot map retains that order.
        if (this == Recent) return recipes.toList()
        if (this == Oldest) return recipes.reversed()
        val byName = compareBy<Recipe> { it.name.trim().lowercase(Locale.ROOT) }
        val comparator = when (this) {
            Category, Cuisine -> compareBy<Recipe, String?>(nullsLast(naturalOrder<String>())) {
                groupLabel(it)?.lowercase(Locale.ROOT)
            }.then(byName)
            NameDesc -> byName.reversed()
            else -> byName
        }
        return recipes.sortedWith(comparator.thenBy { it.id })
    }
}

@Composable
internal fun FavoritesScreen(
    state: FavoritesState,
    sort: FavoritesSort,
    onSort: (FavoritesSort) -> Unit,
    onOpen: (String) -> Unit,
    onFavoriteChange: (String, Boolean) -> Unit,
    retry: () -> Unit,
    onSettings: (SettingsPanel) -> Unit
) {
    val recipes = remember(state.recipes, sort) { sort.order(state.recipes?.values.orEmpty()) }
    val grouped = sort == FavoritesSort.Category || sort == FavoritesSort.Cuisine
    val sections = remember(recipes, sort) {
        if (grouped) recipes.groupBy { sort.groupLabel(it)?.lowercase(Locale.ROOT) }
        else mapOf(null to recipes)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Layout.margin, end = Layout.margin, bottom = Layout.margin),
        horizontalArrangement = Arrangement.spacedBy(Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
            DotfoodHeader(R.string.favorites, Modifier.fillMaxWidth(), followingItemSpacing = Layout.gap, onSettings = onSettings)
        }
        if (recipes.isNotEmpty()) item(key = "sort", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Box {
                    val menu = remember { MutableTransitionState(false) }
                    TextButton(onClick = { menu.targetState = true }) {
                        Text(stringResource(R.string.favorites_sort_by, stringResource(sort.label)), style = Type.caption)
                        PanelIcon(R.drawable.ic_panel_chevron)
                    }
                    SettingsMenu(menu) {
                        FavoritesSort.entries.forEachIndexed { index, option ->
                            if (index > 0) SettingsDivider()
                            SettingsRow(stringResource(option.label), Modifier.selectable(
                                selected = sort == option, role = Role.RadioButton,
                                onClick = { onSort(option); menu.targetState = false }
                            )) {
                                if (sort == option) PanelIcon(R.drawable.ic_panel_check)
                            }
                        }
                    }
                }
            }
        }
        when {
            state.loadError -> item(span = { GridItemSpan(maxLineSpan) }) {
                RetryMessage(stringResource(R.string.favorite_load_error), retry)
            }
            state.recipes == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                val label = stringResource(R.string.loading_favorites)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = label })
            }
            recipes.isEmpty() && state.unreadableIds.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyMessage(R.string.favorites_empty)
            }
        }
        items(state.unreadableIds.toList(), key = { "unreadable:$it" }, span = { GridItemSpan(maxLineSpan) }) { id ->
            UnreadableFavorite(state.canChange(id)) { onFavoriteChange(id, false) }
        }
        sections.forEach { (key, section) ->
            if (grouped) {
                item(key = "group:${sort.name}:${key.orEmpty()}", contentType = "group",
                    span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Layout.inlineGap)) {
                        Text(sort.groupLabel(section.first()) ?: stringResource(R.string.sort_unspecified),
                            Modifier.semantics { heading() }, style = Type.card,
                            color = MaterialTheme.colorScheme.onBackground)
                        Box(Modifier.weight(1f)) { SettingsDivider() }
                    }
                }
            }
            items(section, key = { it.id }) { recipe ->
                RecipeCard(
                    recipe, state.isSaved(recipe.id), state.canChange(recipe.id),
                    { onOpen(recipe.id) }, { onFavoriteChange(recipe.id, it) }
                ) { RecipePhoto(recipe.photo) }
            }
        }
    }
}
