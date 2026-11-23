package dev.dotfood

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.dotfood.data.Recipe

@Composable
internal fun RecipeCard(
    recipe: Recipe,
    marked: Boolean,
    markEnabled: Boolean,
    onOpen: () -> Unit,
    onMarkChange: (Boolean) -> Unit,
    photo: @Composable BoxScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .98f else 1f, tween(Motion.select))
    Surface(onClick = onOpen, interactionSource = interaction,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, shape = Layout.card, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.25f).background(colors.surfaceContainerHigh)) {
                photo()
                FavoriteButton(marked, markEnabled, onMarkChange, Modifier.align(Alignment.TopEnd))
            }
            Column(Modifier.padding(Layout.gap)) {
                Text(visibleRecipeTitle(recipe), style = Type.card, color = colors.onSurface, minLines = 2,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Layout.grid))
                Text(recipe.category?.let { categoryLabel(it) }.orEmpty(), style = Type.caption, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun FavoriteButton(
    saved: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    IconToggleButton(checked = saved, onCheckedChange = onChange, enabled = enabled,
        modifier = modifier.size(48.dp)) {
        Box(Modifier.size(32.dp).background(colors.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                if (saved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                stringResource(if (saved) R.string.favorite_remove else R.string.favorite_add),
                Modifier.size(20.dp),
                tint = if (saved) colors.primary else colors.onSurface
            )
        }
    }
}

@Composable
internal fun BoxScope.RecipePhoto(url: String?) {
    val colors = MaterialTheme.colorScheme
    var failed by remember(url) { mutableStateOf(false) }
    AsyncImage(
        model = url, contentDescription = null, modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop, onError = { failed = true }, onSuccess = { failed = false }
    )
    if (failed || url == null) {
        Text(stringResource(R.string.no_photo), Modifier.align(Alignment.Center).padding(Layout.grid), style = Type.caption,
            color = colors.onSurfaceVariant)
    }
}
