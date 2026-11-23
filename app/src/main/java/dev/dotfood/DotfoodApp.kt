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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private enum class Route(val label: Int?) {
    Catalog(R.string.home), RecipeDetails(null), Favorites(R.string.favorites), Crafting(R.string.crafting),
    Settings(null), Faq(null), Feedback(null), About(null)
}

private val tabs = listOf(Route.Crafting, Route.Catalog, Route.Favorites)

@Composable
fun DotfoodApp(introEnabled: Boolean = false) {
    val intro = remember { MotionIntro(introEnabled) }
    LaunchedEffect(intro) {
        if (!intro.complete) {
            val measured = withTimeoutOrNull(350) { snapshotFlow { intro.measured }.first { it } }
            if (measured == true) intro.play() else intro.skip()
        }
    }
    var catalogReset by rememberSaveable { mutableIntStateOf(0) }
    val favoritesModel: FavoritesViewModel = viewModel()
    val translation: RecipeTranslationViewModel = viewModel()
    val favorites by favoritesModel.state.collectAsStateWithLifecycle()
    val locales = LocalConfiguration.current.locales
    val russian = locales[0]?.language == dev.dotfood.data.TRANSLATION_LANGUAGE
    val offer by translation.offer.collectAsStateWithLifecycle()
    val modelState by translation.model.collectAsStateWithLifecycle()
    val snackbar = remember(locales) { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(favoritesModel, context, locales) {
        favoritesModel.errors.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    LaunchedEffect(translation, context, locales) {
        translation.errors.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    val controller = rememberNavController()
    val openRecipe: (String) -> Unit = { id ->
        controller.navigate("${Route.RecipeDetails.name}/${Uri.encode(id)}") { launchSingleTop = true }
    }
    val changeFavorite: (String, Boolean) -> Unit = { id, saved -> favoritesModel.setSaved(id, saved) }
    val entry by controller.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: Route.Catalog.name
    LaunchedEffect(current) { if (current != Route.Catalog.name) intro.skip() }
    val offerAllowed = russian && current == Route.Catalog.name
    LaunchedEffect(offerAllowed, modelState) {
        translation.updateOffer(offerAllowed)
    }
    LaunchedEffect(offerAllowed, offer, modelState) {
        if (offerAllowed && offer && modelState != TranslationModelState.Downloading) {
            delay(10_000)
            translation.dismissOffer()
        }
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalRecipeTranslationModel provides translation) {
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (current == Route.Favorites.name) BrandHeader()
        Box(Modifier.weight(1f)) {
            NavHost(
                controller, startDestination = Route.Catalog.name, modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(Motion.screen)) },
                exitTransition = { fadeOut(tween(Motion.screen)) }
            ) {
                composable(Route.Catalog.name) {
                    Catalog(catalogReset, openRecipe, { controller.navigate(Route.Settings.name) },
                        favorites, changeFavorite, intro)
                }
                composable(Route.Favorites.name) {
                    FavoritesScreen(favorites, openRecipe, changeFavorite, favoritesModel::retry)
                }
                composable(Route.Crafting.name) { CraftingScreen(favorites, openRecipe, changeFavorite) }
                composable(Route.Settings.name) {
                    SettingsScreen(
                        back = { controller.popBackStack() },
                        openFaq = { controller.navigate(Route.Faq.name) },
                        openFeedback = { controller.navigate(Route.Feedback.name) },
                        openAbout = { controller.navigate(Route.About.name) },
                        model = translation
                    )
                }
                composable(Route.Faq.name) { FaqScreen { controller.popBackStack() } }
                composable(Route.Feedback.name) { FeedbackScreen { controller.popBackStack() } }
                composable(Route.About.name) { AboutScreen { controller.popBackStack() } }
                composable(
                    "${Route.RecipeDetails.name}/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) {
                    RecipeDetails(
                        back = { controller.popBackStack() },
                        favorites = favorites,
                        translationModel = translation,
                        onFavoriteChange = { recipe, saved -> favoritesModel.setSaved(recipe.id, saved, recipe) }
                    )
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        if (offerAllowed && offer) TranslationOffer(translation::download, translation::dismissOffer)
        if (tabs.any { it.name == current }) {
            FloatingTabs(current, Modifier.align(Alignment.CenterHorizontally)
                .introReveal(intro, 1200, 1550, 16f)) { route ->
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
    if (!intro.complete && current == Route.Catalog.name) MotionIntroOverlay(intro)
    }
}

@Composable
internal fun BrandHeader(
    modifier: Modifier = Modifier.padding(horizontal = Layout.margin),
    onSettings: (() -> Unit)? = null,
    intro: MotionIntro? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = Layout.gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark(if (intro == null) Modifier else Modifier
                .onGloballyPositioned { intro.setTarget(it.boundsInWindow()) }
                .graphicsLayer { alpha = if (intro.complete) 1f else 0f })
            Spacer(Modifier.weight(1f))
            if (onSettings != null) IconButton(onClick = onSettings,
                modifier = if (intro == null) Modifier else Modifier.introReveal(intro, 1100, 1450)) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_open))
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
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
        BoxWithConstraints(Modifier.padding(Layout.grid)) {
            val activeWidth = (maxWidth - Layout.touch * 2).coerceAtLeast(Layout.touch)
            Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { route ->
                    val selected = current == route.name
                    val label = stringResource(requireNotNull(route.label))
                    val background by animateColorAsState(
                        if (selected) colors.primary else Color.Transparent, tween(Motion.select)
                    )
                    val tint = if (selected) colors.onPrimary else colors.onSurfaceVariant
                    Row(
                        Modifier.widthIn(max = if (selected) activeWidth else Layout.touch)
                            .clip(CircleShape).background(background)
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(route) })
                            .semantics { contentDescription = label }
                            .sizeIn(minHeight = Layout.touch, minWidth = Layout.touch)
                            .padding(horizontal = Layout.inlineGap),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (route) {
                            Route.Catalog -> Box(Modifier.size(10.dp).background(tint, CircleShape))
                            Route.Favorites -> Icon(painterResource(R.drawable.ic_heart), null, tint = tint)
                            Route.Crafting -> Icon(painterResource(R.drawable.ic_crafting), null, tint = tint)
                            Route.RecipeDetails, Route.Settings, Route.Faq, Route.Feedback, Route.About -> Unit
                        }
                        if (selected) {
                            Spacer(Modifier.width(Layout.inlineGap))
                            Text(label, Modifier.weight(1f, fill = false), style = Type.caption, color = tint,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
