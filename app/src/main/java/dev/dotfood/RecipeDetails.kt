package dev.dotfood

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.dotfood.data.CookingInstruction
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeTranslation
import dev.dotfood.data.russianRecipeMeasure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.net.URI
import java.net.URISyntaxException

@Composable
internal fun RecipeDetails(
    back: () -> Unit,
    favorites: FavoritesState,
    translationModel: RecipeTranslationViewModel,
    onFavoriteChange: (Recipe, Boolean) -> Unit,
    model: RecipeDetailsViewModel = viewModel()
) {
    val state by model.state.collectAsStateWithLifecycle()
    val checked by model.checkedIngredients.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val linkError = stringResource(R.string.link_error)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Layout.gap),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = back) {
                    Text(stringResource(R.string.back), style = Type.body, color = colors.onBackground)
                }
                val recipe = (state as? RecipeDetailsState.Loaded)?.recipe
                if (recipe != null) {
                    FavoriteButton(favorites.isSaved(recipe.id), favorites.canChange(recipe.id),
                        { onFavoriteChange(recipe, it) })
                }
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(Layout.margin),
                verticalArrangement = Arrangement.spacedBy(Layout.gap)
            ) {
                when (val current = state) {
                    RecipeDetailsState.Loading -> {
                        val label = stringResource(R.string.loading_recipe)
                        LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = label })
                    }
                    RecipeDetailsState.Missing -> Text(stringResource(R.string.recipe_missing), style = Type.body,
                        color = colors.onSurfaceVariant)
                    RecipeDetailsState.Error -> RetryMessage(
                        stringResource(R.string.recipe_load_error), model::retry
                    )
                    is RecipeDetailsState.Loaded -> TranslatableRecipeContent(
                        current.recipe, checked, model::setIngredientChecked, translationModel
                    ) { url ->
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, url))
                        } catch (_: ActivityNotFoundException) {
                            scope.launch { snackbar.showSnackbar(linkError) }
                        } catch (_: SecurityException) {
                            scope.launch { snackbar.showSnackbar(linkError) }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TranslatableRecipeContent(
    recipe: Recipe,
    checked: IntArray,
    onCheck: (Int, Boolean) -> Unit,
    model: RecipeTranslationViewModel,
    openLink: (Uri) -> Unit
) {
    val language = LocalConfiguration.current.locales[0]?.language.orEmpty()
    val modelState by model.model.collectAsStateWithLifecycle()
    val preferred by model.enabled.collectAsStateWithLifecycle()
    var choice by rememberSaveable(recipe.id) { mutableStateOf("") }
    val selection = when (choice) {
        "$language:original" -> RecipeLanguageChoice.Original
        "$language:russian" -> RecipeLanguageChoice.Russian
        else -> RecipeLanguageChoice.Default
    }
    var opened by rememberSaveable(recipe.id) { mutableStateOf(false) }
    LaunchedEffect(recipe.id) {
        if (!opened) {
            model.openedRecipe()
            opened = true
        }
    }
    var confirm by rememberSaveable(recipe.id) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var translated by remember(recipe) { mutableStateOf<RecipeTranslation?>(null) }
    var failed by remember(recipe, language) { mutableStateOf(false) }
    val wantsRussian = selection.wantsTranslation(language, preferred)
    val showTranslation = wantsRussian && translated != null
    val preparing = wantsRussian && modelState == TranslationModelState.Ready && translated == null && !failed

    LaunchedEffect(recipe, wantsRussian, modelState, retry) {
        if (wantsRussian && modelState == TranslationModelState.Ready && translated == null) {
            failed = false
            try {
                translated = model.translate(recipe)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
    }

    RecipeContent(recipe, translated.takeIf { showTranslation }, checked, onCheck, openLink) {
        RecipeTranslationButton(modelState, preparing, showTranslation) {
            when {
                showTranslation -> choice = "$language:original"
                modelState == TranslationModelState.Ready -> {
                    choice = "$language:russian"
                    retry++
                }
                else -> confirm = true
            }
        }
        if (wantsRussian && failed) {
            Text(stringResource(R.string.translation_error), style = Type.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirm) {
        TranslationDownloadDialog(
            onConfirm = {
                confirm = false
                choice = "$language:russian"
                model.download(enableAfterDownload = false)
            },
            onDismiss = { confirm = false }
        )
    }
}

@Composable
private fun RecipeContent(
    recipe: Recipe,
    translation: RecipeTranslation?,
    checked: IntArray,
    onCheck: (Int, Boolean) -> Unit,
    openLink: (Uri) -> Unit,
    translationControls: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    recipe.photo?.let { photo ->
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.25f).clip(Layout.card)
                .background(colors.surfaceContainerHigh)
        ) { RecipePhoto(photo) }
    }
    Text(translation?.title ?: recipe.name, Modifier.semantics { heading() }, style = Type.display, color = colors.onBackground)
    val metadata = listOfNotNull(recipe.category?.let { categoryLabel(it) }, recipe.area?.let { cuisineLabel(it) })
    if (metadata.isNotEmpty()) {
        Text(metadata.joinToString(" · "), style = Type.body, color = colors.onSurfaceVariant)
    }

    Spacer(Modifier.height(Layout.grid))
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(stringResource(R.string.ingredients), Modifier.weight(1f).semantics { heading() },
            style = Type.section, color = colors.onBackground)
        translationControls()
    }
    if (translation != null) TranslationAttribution()
    if (recipe.ingredients.isEmpty()) {
        Text(stringResource(R.string.ingredients_missing), style = Type.body, color = colors.onSurfaceVariant)
    } else {
        Surface(shape = Layout.card, color = colors.surface) {
            Column(Modifier.fillMaxWidth()) {
                recipe.ingredients.forEachIndexed { index, ingredient ->
                    val prepared = index in checked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Layout.touch)
                            .toggleable(prepared, role = Role.Checkbox) { onCheck(index, it) }
                            .padding(horizontal = Layout.gap, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(Layout.gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = prepared, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                translation?.ingredients?.get(index) ?: ingredient.name, style = Type.body,
                                color = if (prepared) colors.onSurfaceVariant else colors.onSurface,
                                textDecoration = if (prepared) TextDecoration.LineThrough else null
                            )
                            ingredient.measure?.let {
                                Text(if (translation == null) it else russianRecipeMeasure(it),
                                    style = Type.caption, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    if (index < recipe.ingredients.lastIndex) {
                        HorizontalDivider(Modifier.padding(horizontal = Layout.gap), color = colors.outlineVariant)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(Layout.grid))
    Text(stringResource(R.string.instructions), Modifier.semantics { heading() },
        style = Type.section, color = colors.onBackground)
    if (recipe.instructions.isEmpty()) {
        Text(stringResource(R.string.instructions_missing), style = Type.body, color = colors.onSurfaceVariant)
    }
    recipe.instructions.forEachIndexed { index, instruction ->
        val text = translation?.instructions?.get(index) ?: instruction.text
        when (instruction) {
            is CookingInstruction.Step -> Row(
                horizontalArrangement = Arrangement.spacedBy(Layout.gap),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.instruction_number, instruction.number),
                    Modifier.widthIn(min = 24.dp).alignByBaseline(), style = Type.card, color = colors.primary)
                Text(text, Modifier.weight(1f).alignByBaseline(),
                    style = Type.body, color = colors.onBackground)
            }
            is CookingInstruction.Tip -> CookingNote(text)
            is CookingInstruction.Serving -> CookingNote(text, serving = true)
            is CookingInstruction.Paragraph -> Text(text, style = Type.body, color = colors.onBackground)
        }
    }

    if (translation != null) {
        Text(stringResource(R.string.translation_warranty),
            style = Type.caption, color = colors.onSurfaceVariant)
    }

    webUri(recipe.videoUrl)?.let { uri ->
        Button(onClick = { openLink(uri) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.watch_video))
        }
    }
    webUri(recipe.sourceUrl)?.let { uri ->
        OutlinedButton(onClick = { openLink(uri) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.recipe_source), color = colors.onSurface)
        }
    }
}

@Composable
private fun CookingNote(text: String, serving: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = Layout.card,
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface
    ) {
        Column(
            Modifier.padding(Layout.gap),
            verticalArrangement = Arrangement.spacedBy(Layout.grid)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!serving) {
                    Icon(painterResource(R.drawable.ic_tip), null, Modifier.size(18.dp), tint = colors.primary)
                }
                Text(stringResource(if (serving) R.string.serving else R.string.tip),
                    style = Type.card, color = colors.primary)
            }
            Text(text, style = Type.body)
        }
    }
}

private fun webUri(value: String?): Uri? {
    if (value == null) return null
    val parsed = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return null
    }
    if (parsed.scheme?.lowercase() !in setOf("http", "https") ||
        parsed.host.isNullOrBlank() || parsed.userInfo != null
    ) return null
    return Uri.parse(parsed.toASCIIString()).normalizeScheme()
}


@Composable
private fun cuisineLabel(area: String): String {
    val section = FilterSection.Cuisine
    return section.options.indexOf(area).takeIf { it >= 0 }
        ?.let { stringArrayResource(section.labels)[it] } ?: area
}
