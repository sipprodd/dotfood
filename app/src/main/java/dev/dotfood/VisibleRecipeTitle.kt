package dev.dotfood

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotfood.data.Recipe
import kotlinx.coroutines.CancellationException

internal val LocalRecipeTranslationModel = staticCompositionLocalOf<RecipeTranslationViewModel> {
    error("Recipe translation model is unavailable")
}

@Composable
internal fun visibleRecipeTitle(
    recipe: Recipe
): String {
    val model = LocalRecipeTranslationModel.current
    val preferred by model.enabled.collectAsStateWithLifecycle()
    val modelState by model.model.collectAsStateWithLifecycle()
    val russianInterface = LocalConfiguration.current.locales[0]?.language == "ru"
    val useRussian = russianInterface && preferred && modelState == TranslationModelState.Ready
    var translated by remember(recipe.name) { mutableStateOf<String?>(null) }

    LaunchedEffect(recipe.name, useRussian) {
        if (useRussian && translated == null) {
            try {
                translated = model.translateTitle(recipe.name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The original title stays visible if a translation fails.
            }
        }
    }
    return if (useRussian) translated ?: recipe.name else recipe.name
}
