package dev.dotfood

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun FavoritesScreen(
    state: FavoritesState,
    onOpen: (String) -> Unit,
    onFavoriteChange: (String, Boolean) -> Unit,
    retry: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val recipes = state.recipes?.values.orEmpty().toList()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Layout.margin),
        horizontalArrangement = Arrangement.spacedBy(Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.gap)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Избранное", style = Type.display, color = colors.onBackground)
        }
        when {
            state.loadError -> item(span = { GridItemSpan(maxLineSpan) }) {
                RetryMessage("Не удалось загрузить избранное.", retry)
            }
            state.recipes == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            recipes.isEmpty() && state.unreadableIds.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.grid)) {
                    Text("Пока нет избранных рецептов", style = Type.section, color = colors.onBackground)
                    Text(
                        "Нажмите на сердечко, чтобы сохранить понравившийся рецепт",
                        style = Type.body, color = colors.onSurfaceVariant
                    )
                }
            }
        }
        items(state.unreadableIds.toList(), span = { GridItemSpan(maxLineSpan) }) { id ->
            UnreadableFavorite(id, state.canChange(id)) { onFavoriteChange(id, false) }
        }
        items(recipes, key = { it.id }) { recipe ->
            RecipeCard(
                recipe, state.isSaved(recipe.id), state.canChange(recipe.id),
                { onOpen(recipe.id) }, { onFavoriteChange(recipe.id, it) }
            ) { RecipePhoto(recipe.photo) }
        }
    }
}
