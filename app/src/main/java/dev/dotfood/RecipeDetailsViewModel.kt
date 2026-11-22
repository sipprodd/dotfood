package dev.dotfood

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.FavoritesRepository
import dev.dotfood.data.MealRepository
import dev.dotfood.data.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface RecipeDetailsState {
    data object Loading : RecipeDetailsState
    data object Missing : RecipeDetailsState
    data object Error : RecipeDetailsState
    data class Loaded(val recipe: Recipe) : RecipeDetailsState
}

internal class RecipeDetailsViewModel(
    application: Application,
    private val savedState: SavedStateHandle
) : AndroidViewModel(application) {
    private val repository = MealRepository()
    private val favorites = FavoritesRepository(application)
    private val id = requireNotNull(savedState.get<String>("id"))
    private val mutableState = MutableStateFlow<RecipeDetailsState>(RecipeDetailsState.Loading)
    val state = mutableState.asStateFlow()
    val checkedIngredients = savedState.getStateFlow("checkedIngredients", intArrayOf())

    init {
        load()
    }

    fun retry() {
        if (mutableState.value == RecipeDetailsState.Error) load()
    }

    fun setIngredientChecked(index: Int, checked: Boolean) {
        val current = checkedIngredients.value
        savedState["checkedIngredients"] = if (checked) {
            if (index in current) current else current + index
        } else {
            current.filterNot { it == index }.toIntArray()
        }
    }

    private fun load() {
        mutableState.value = RecipeDetailsState.Loading
        viewModelScope.launch {
            mutableState.value = try {
                val recipe = favorites.find(id) ?: repository.recipe(id)
                if (recipe == null) RecipeDetailsState.Missing else RecipeDetailsState.Loaded(recipe)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RecipeDetailsState.Error
            }
        }
    }
}
