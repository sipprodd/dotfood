package dev.dotfood

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
internal fun FavoritesScreen(
    state: FavoritesState,
    onOpen: (String) -> Unit,
    onFavoriteChange: (String, Boolean) -> Unit,
    retry: () -> Unit,
    onSettings: (SettingsPanel) -> Unit
) {
    val recipes = state.recipes?.values.orEmpty().toList()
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
        items(recipes, key = { it.id }) { recipe ->
            RecipeCard(
                recipe, state.isSaved(recipe.id), state.canChange(recipe.id),
                { onOpen(recipe.id) }, { onFavoriteChange(recipe.id, it) }
            ) { RecipePhoto(recipe.photo) }
        }
    }
}
