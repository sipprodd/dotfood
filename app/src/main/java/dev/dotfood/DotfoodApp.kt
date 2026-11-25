package dev.dotfood

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*

private enum class Route(val label: Int?) {
    Catalog(R.string.home), RecipeDetails(null), Favorites(R.string.favorites), Crafting(R.string.crafting)
}

private val tabs = listOf(Route.Crafting, Route.Catalog, Route.Favorites)

@Composable
internal fun DotfoodApp(settings: SettingsViewModel) {
    var catalogReset by rememberSaveable { mutableIntStateOf(0) }
    var panel by rememberSaveable { mutableStateOf<SettingsPanel?>(null) }
    val openSettings: (SettingsPanel) -> Unit = { panel = it }
    val favoritesModel: FavoritesViewModel = viewModel()
    val locales = LocalConfiguration.current.locales
    val snackbar = remember(locales) { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(favoritesModel, resources, locales) {
        favoritesModel.errors.collect { snackbar.showSnackbar(resources.getString(it)) }
    }
    val controller = rememberNavController()
    val catalogPage = tabs.indexOf(Route.Catalog)
    val pager = rememberPagerState(initialPage = catalogPage) { tabs.size }
    val scope = rememberCoroutineScope()
    var tabMotion by remember { mutableStateOf<Job?>(null) }
    fun moveTo(page: Int) {
        tabMotion?.cancel()
        tabMotion = scope.launch { pager.animateScrollToPage(page, animationSpec = tween(Motion.screen)) }
    }
    val openRecipe: (String) -> Unit = { id ->
        controller.navigate("${Route.RecipeDetails.name}/${Uri.encode(id)}") { launchSingleTop = true }
    }
    val changeFavorite: (String, Boolean) -> Unit = { id, saved -> favoritesModel.setSaved(id, saved) }
    val entry by controller.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: Route.Catalog.name
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Box(Modifier.weight(1f)) {
            NavHost(
                controller, startDestination = Route.Catalog.name, modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(Motion.screen)) },
                exitTransition = { fadeOut(tween(Motion.screen)) }
            ) {
                composable(Route.Catalog.name) {
                    BackHandler(enabled = pager.currentPage != catalogPage && panel == null) {
                        moveTo(catalogPage)
                    }
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.fillMaxSize(),
                        key = { tabs[it].name },
                        userScrollEnabled = panel == null && !keyboardVisible
                    ) { page ->
                        when (tabs[page]) {
                            Route.Catalog -> {
                                val favorites by favoritesModel.state.collectAsStateWithLifecycle()
                                Catalog(catalogReset, openRecipe, openSettings, favorites, changeFavorite)
                            }
                            Route.Crafting -> CraftingScreen(favoritesModel.state, openRecipe, changeFavorite, openSettings)
                            Route.Favorites -> {
                                val favorites by favoritesModel.state.collectAsStateWithLifecycle()
                                val sort by settings.favoritesSort.collectAsStateWithLifecycle()
                                FavoritesScreen(favorites, sort, settings::setFavoritesSort, openRecipe, changeFavorite,
                                    favoritesModel::retry, openSettings)
                            }
                            Route.RecipeDetails -> Unit
                        }
                    }
                }
                composable(
                    "${Route.RecipeDetails.name}/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) {
                    val favorites by favoritesModel.state.collectAsStateWithLifecycle()
                    RecipeDetails(
                        back = { controller.popBackStack() },
                        favorites = favorites,
                        onFavoriteChange = { recipe, saved -> favoritesModel.setSaved(recipe.id, saved, recipe) }
                    )
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            if (current == Route.Catalog.name) {
                panel?.let { SettingsSheet(it, settings) { panel = null } }
            }
        }
        if (current == Route.Catalog.name && !keyboardVisible) {
            FloatingTabs(pager, Modifier.align(Alignment.CenterHorizontally)) { page ->
                if (!pager.isScrollInProgress && pager.currentPage == page) {
                    if (page == catalogPage) catalogReset++
                } else {
                    moveTo(page)
                }
            }
        }
    }
}

@Composable
internal fun DotfoodHeader(
    title: Int,
    modifier: Modifier = Modifier.padding(horizontal = Layout.margin),
    followingItemSpacing: Dp = 0.dp,
    onSettings: ((SettingsPanel) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val sectionGap = 16.dp
    Column(modifier.padding(bottom = (sectionGap - followingItemSpacing).coerceAtLeast(0.dp))) {
        Row(
            Modifier.fillMaxWidth().height(Layout.touch),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark()
            Spacer(Modifier.weight(1f))
            if (onSettings != null) Box {
                val menu = remember { MutableTransitionState(false) }
                var pendingPanel by remember { mutableStateOf<SettingsPanel?>(null) }
                LaunchedEffect(menu.isIdle, menu.currentState, pendingPanel) {
                    val panel = pendingPanel
                    if (panel != null && menu.isIdle && !menu.currentState) {
                        pendingPanel = null
                        onSettings(panel)
                    }
                }
                IconButton(onClick = { menu.targetState = true }, enabled = pendingPanel == null,
                    modifier = Modifier.size(Layout.touch)) {
                    Icon(painterResource(R.drawable.ic_panel_options), stringResource(R.string.settings_open),
                        tint = colors.onBackground)
                }
                SettingsMenu(menu) {
                    SettingsPanel.entries.forEachIndexed { index, panel ->
                        if (index > 0) SettingsDivider()
                        SettingsRow(
                            title = stringResource(panel.label),
                            modifier = Modifier.clickable(enabled = pendingPanel == null, role = Role.Button) {
                                pendingPanel = panel
                                menu.targetState = false
                            },
                            icon = panel.icon
                        )
                    }
                }
            }
        }
        Text(
            stringResource(title),
            Modifier.padding(top = sectionGap).semantics { heading() },
            style = Type.display, color = colors.onBackground
        )
    }
}

@Composable
private fun FloatingTabs(pager: PagerState, modifier: Modifier, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.padding(horizontal = Layout.gap, vertical = Layout.gap),
        shape = Layout.navigation, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant), shadowElevation = 3.dp
    ) {
        BoxWithConstraints(Modifier.padding(Layout.grid)) {
            val activeWidth = (maxWidth - Layout.touch * 2).coerceAtLeast(Layout.touch)
            Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, route ->
                    val selected = pager.currentPage == index
                    val position = pager.currentPage + pager.currentPageOffsetFraction
                    val fraction = (1f - abs(position - index)).coerceIn(0f, 1f)
                    val label = stringResource(requireNotNull(route.label))
                    val tint = lerp(colors.onSurfaceVariant, colors.onPrimary, fraction)
                    Row(
                        Modifier.widthIn(min = Layout.touch, max = activeWidth)
                            .clip(CircleShape).background(colors.primary.copy(alpha = fraction))
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(index) })
                            .semantics { contentDescription = label }
                            .sizeIn(minHeight = Layout.touch, minWidth = Layout.touch)
                            .padding(horizontal = Layout.inlineGap),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (route) {
                            Route.Catalog -> Box(Modifier.size(10.dp).background(tint, CircleShape))
                            Route.Favorites -> Icon(painterResource(R.drawable.ic_heart), null, tint = tint)
                            Route.Crafting -> Icon(painterResource(R.drawable.ic_crafting), null, tint = tint)
                            Route.RecipeDetails -> Unit
                        }
                        Text(label, Modifier.clipToBounds().layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(minWidth = 0))
                            layout((placeable.width * fraction).roundToInt(), placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }.padding(start = Layout.inlineGap), style = Type.caption, color = tint.copy(alpha = fraction),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
