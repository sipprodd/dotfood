package dev.dotfood

import android.net.Uri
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
import androidx.compose.ui.layout.onSizeChanged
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
    details: Recipe? = null,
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
                Text(recipe.name, style = Type.card, color = colors.onSurface, minLines = 2,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Layout.grid))
                RecipeCardMetadata(
                    recipe.category?.takeIf(String::isNotBlank) ?: details?.category,
                    recipe.area?.takeIf(String::isNotBlank) ?: details?.area
                )
            }
        }
    }
}

@Composable
internal fun RecipeCardMetadata(category: String?, area: String?) {
    val dishType = category?.takeIf(String::isNotBlank)?.let { categoryLabel(it) }
    val country = area?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
        ?.let { cuisineLabel(it) }
    Text(
        if (dishType != null && country != null) {
            stringResource(R.string.recipe_card_metadata, dishType, country)
        } else dishType ?: country.orEmpty(),
        style = Type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis
    )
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
        modifier = modifier.size(Layout.touch)) {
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
internal fun BoxScope.RecipePhoto(url: String?, originalSize: Boolean = false) {
    if (originalSize || url == null) {
        RecipePhotoImage(url, url)
    } else {
        var edgePx by remember { mutableIntStateOf(0) }
        Box(Modifier.matchParentSize().onSizeChanged { size ->
            edgePx = maxOf(size.width, size.height)
        }) {
            if (edgePx > 0) {
                val preview = remember(url, edgePx) { mealPreviewUrl(url, edgePx) }
                RecipePhotoImage(url, preview)
            }
        }
    }
}

private val mealPhotoPath = Regex("/images/media/meals/[^/]+[.](jpg|jpeg|png|webp)", RegexOption.IGNORE_CASE)

private fun mealPreviewUrl(url: String, edgePx: Int): String {
    val size = when (edgePx) {
        in 1..150 -> "small"
        in 151..350 -> "medium"
        in 351..500 -> "large"
        else -> return url
    }
    val uri = Uri.parse(url)
    if (uri.scheme != "https" && uri.scheme != "http") return url
    if (!uri.host.equals("www.themealdb.com", ignoreCase = true) &&
        !uri.host.equals("themealdb.com", ignoreCase = true)) return url
    if (!mealPhotoPath.matches(uri.path.orEmpty())) return url
    return uri.buildUpon().appendPath(size).build().toString()
}

@Composable
private fun BoxScope.RecipePhotoImage(original: String?, preferred: String?) {
    val colors = MaterialTheme.colorScheme
    val state = remember(original, preferred) {
        mutableStateOf(if (preferred == null) PhotoAttempt.Failed else PhotoAttempt.Preferred)
    }
    val attempt = state.value
    if (attempt == PhotoAttempt.Failed) {
        Text(stringResource(R.string.no_photo), Modifier.align(Alignment.Center).padding(Layout.grid),
            color = colors.onSurfaceVariant, style = Type.caption)
    } else {
        val url = if (attempt == PhotoAttempt.Preferred) preferred else original
        AsyncImage(
            model = url, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onError = {
                if (state.value == attempt) {
                    state.value = if (attempt == PhotoAttempt.Preferred && preferred != original) {
                        PhotoAttempt.Original
                    } else PhotoAttempt.Failed
                }
            }
        )
    }
}

private enum class PhotoAttempt { Preferred, Original, Failed }
