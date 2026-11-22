package dev.dotfood

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*

private enum class Route(val title: String) {
    Catalog("Каталог"), RecipeDetails("Рецепт"), Favorites("Избранное"), Crafting("Крафтовый стол")
}

private val tabs = listOf(Route.Crafting, Route.Catalog, Route.Favorites)

@Composable
fun DotfoodApp() {
    var catalogReset by rememberSaveable { mutableIntStateOf(0) }
    val favoritesModel: FavoritesViewModel = viewModel()
    val favorites by favoritesModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(favoritesModel) {
        favoritesModel.errors.collect { snackbar.showSnackbar(it) }
    }
    val controller = rememberNavController()
    val openRecipe: (String) -> Unit = { id ->
        controller.navigate("${Route.RecipeDetails.name}/${Uri.encode(id)}") { launchSingleTop = true }
    }
    val changeFavorite: (String, Boolean) -> Unit = { id, saved -> favoritesModel.setSaved(id, saved) }
    val entry by controller.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: Route.Catalog.name
    val showingRecipe = current.substringBefore('/') == Route.RecipeDetails.name
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (current != Route.Catalog.name && !showingRecipe) BrandHeader()
        Box(Modifier.weight(1f)) {
            NavHost(
                controller, startDestination = Route.Catalog.name, modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(Motion.screen)) },
                exitTransition = { fadeOut(tween(Motion.screen)) }
            ) {
                composable(Route.Catalog.name) {
                    Catalog(catalogReset, openRecipe, favorites, changeFavorite)
                }
                composable(Route.Favorites.name) {
                    FavoritesScreen(favorites, openRecipe, changeFavorite, favoritesModel::retry)
                }
                composable(Route.Crafting.name) { Screen(Route.Crafting, "Раздел в разработке.") }
                composable(
                    "${Route.RecipeDetails.name}/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) {
                    RecipeDetails(
                        back = { controller.popBackStack() },
                        favorites = favorites,
                        onFavoriteChange = { recipe, saved -> favoritesModel.setSaved(recipe.id, saved, recipe) }
                    )
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        if (!showingRecipe) {
            FloatingTabs(current, Modifier.align(Alignment.CenterHorizontally)) { route ->
                if (current == route.name && route == Route.Catalog) {
                    catalogReset++
                } else if (current != route.name) controller.navigate(route.name) {
                    popUpTo(Route.Catalog.name) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }
}

@Composable
internal fun BrandHeader(modifier: Modifier = Modifier.padding(horizontal = Layout.margin)) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = Layout.gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("dotfood", style = Type.brand, color = colors.onBackground)
            Spacer(Modifier.width(Layout.grid))
            Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
private fun Screen(route: Route, message: String, content: @Composable ColumnScope.() -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Layout.margin)) {
        Text(route.title, style = Type.display, color = colors.onBackground)
        Spacer(Modifier.height(Layout.grid))
        Text(message, style = Type.body, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        content()
    }
}

@Composable
private fun FloatingTabs(current: String, modifier: Modifier, onSelect: (Route) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.padding(horizontal = Layout.gap, vertical = Layout.gap),
        shape = Layout.navigation, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant), shadowElevation = 3.dp
    ) {
        Row(Modifier.selectableGroup().padding(Layout.grid), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { route ->
                val selected = current == route.name
                val label = if (route == Route.Catalog) "Главная" else route.title
                val background by animateColorAsState(
                    if (selected) colors.primary else Color.Transparent, tween(Motion.select)
                )
                val tint = if (selected) colors.onPrimary else colors.onSurfaceVariant
                Row(
                    Modifier.clip(CircleShape).background(background)
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(route) })
                        .semantics { contentDescription = label }
                        .sizeIn(minHeight = 48.dp, minWidth = 48.dp)
                        .padding(horizontal = Layout.gap),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    when (route) {
                        Route.Catalog -> Box(Modifier.size(10.dp).background(tint, CircleShape))
                        Route.Favorites -> Icon(painterResource(R.drawable.ic_heart), null, tint = tint)
                        Route.Crafting -> Icon(painterResource(R.drawable.ic_crafting), null, tint = tint)
                        Route.RecipeDetails -> Unit
                    }
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = Type.caption, color = tint)
                    }
                }
            }
        }
    }
}
