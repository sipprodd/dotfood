package dev.dotfood

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.FavoritesRepository
import dev.dotfood.data.MealRepository
import dev.dotfood.data.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal data class FavoritesState(
    val recipes: Map<String, Recipe>? = null,
    val pending: Map<String, Boolean> = emptyMap(),
    val unreadableIds: Set<String> = emptySet(),
    val loadError: Boolean = false
) {
    fun isSaved(id: String) = recipes?.containsKey(id) == true || id in unreadableIds
    fun canChange(id: String) = recipes != null && !loadError && id !in pending
}

internal class FavoritesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FavoritesRepository(application)
    private val meals = MealRepository()
    private val mutableState = MutableStateFlow(FavoritesState())
    val state = mutableState.asStateFlow()
    private val messages = Channel<String>(Channel.BUFFERED)
    val errors = messages.receiveAsFlow()

    init {
        observeFavorites()
    }

    fun retry() {
        if (mutableState.value.loadError) observeFavorites()
    }

    fun setSaved(id: String, saved: Boolean, details: Recipe? = null) {
        val current = mutableState.value
        if (!current.canChange(id) || current.isSaved(id) == saved) return
        mutableState.value = current.copy(pending = current.pending + (id to saved))
        viewModelScope.launch {
            try {
                if (saved) {
                    val fullRecipe = details ?: meals.recipe(id)
                    if (fullRecipe != null) {
                        repository.save(fullRecipe)
                    } else {
                        changeFailed(id, "Рецепт не найден.")
                    }
                } else {
                    repository.remove(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                changeFailed(id, if (saved) "Не удалось сохранить рецепт." else "Не удалось удалить рецепт.")
            }
        }
    }

    private fun observeFavorites() {
        mutableState.value = mutableState.value.copy(loadError = false)
        viewModelScope.launch {
            try {
                repository.recipes.collect { snapshots ->
                    val pending = mutableState.value.pending.filter { (id, saved) ->
                        (id in snapshots.recipes || id in snapshots.unreadableIds) != saved
                    }
                    mutableState.value = FavoritesState(snapshots.recipes, pending, snapshots.unreadableIds)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loadError = true)
                messages.trySend("Не удалось загрузить избранное.")
            }
        }
    }

    private fun changeFailed(id: String, message: String) {
        val current = mutableState.value
        mutableState.value = current.copy(pending = current.pending - id)
        messages.trySend(message)
    }
}
