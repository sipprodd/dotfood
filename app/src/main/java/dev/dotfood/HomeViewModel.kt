package dev.dotfood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.MealRepository
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeFilters
import dev.dotfood.data.ExcludedAllergen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

internal data class SearchCriteria(val query: String = "", val filters: RecipeFilters = RecipeFilters()) {
    val active: Boolean get() = query.isNotEmpty() || filters != RecipeFilters()
}

internal data class CatalogState(
    val recipes: List<Recipe> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    val hasMore: Boolean = false,
    val criteria: SearchCriteria = SearchCriteria(),
    val allergens: Set<ExcludedAllergen> = emptySet(),
    val allergenCheckIncomplete: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel : ViewModel() {
    private val repository = MealRepository()
    private val mutableState = MutableStateFlow(CatalogState())
    private val searchRequest = MutableStateFlow(SearchCriteria() to 0)
    private val excludedAllergens = MutableStateFlow(emptySet<ExcludedAllergen>())
    private val searchResult = searchRequest.transformLatest { request ->
        val criteria = request.first
        if (!criteria.active) {
            emit(request to CatalogState(loading = false))
            return@transformLatest
        }
        emit(request to CatalogState(criteria = criteria))
        if (criteria.query.isNotEmpty()) delay(350)
        val result = try {
            CatalogState(
                recipes = repository.find(criteria.query, criteria.filters),
                loading = false, criteria = criteria
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CatalogState(loading = false, error = true, criteria = criteria)
        }
        emit(request to result)
    }
    val state = combine(mutableState, searchRequest, searchResult, excludedAllergens) { catalog, request, result, allergens ->
        val criteria = request.first
        val current = when {
            !criteria.active -> catalog
            result.first == request -> result.second
            else -> CatalogState(criteria = criteria)
        }
        current.copy(allergens = allergens)
    }.distinctUntilChanged().transformLatest { current ->
        if (current.allergens.isEmpty()) {
            emit(current)
        } else if (current.loading) {
            emit(current.copy(recipes = emptyList()))
        } else if (current.recipes.isEmpty()) {
            emit(current)
        } else {
            emit(current.copy(recipes = emptyList(), loading = true))
            val result = repository.checkAllergens(current.recipes, current.allergens)
            emit(current.copy(recipes = result.recipes, allergenCheckIncomplete = result.incomplete))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogState())
    private var categories = emptyList<String>()
    private var nextIndex = 0
    private val loaded = sortedMapOf<Int, List<Recipe>>()
    private val failed = sortedSetOf<Int>()
    private var busy = false

    init { load() }

    fun updateSearch(criteria: SearchCriteria, allergens: Set<ExcludedAllergen>) {
        val (previous, version) = searchRequest.value
        if (previous != criteria) searchRequest.value = criteria to (version + 1)
        excludedAllergens.value = allergens
    }

    fun loadMore() {
        if (!searchRequest.value.first.active && mutableState.value.hasMore && failed.isEmpty()) load()
    }

    fun retry() {
        if (!state.value.error) return
        val (criteria, attempt) = searchRequest.value
        if (criteria.active) searchRequest.value = criteria to (attempt + 1)
        else load()
    }

    private fun load() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = false)
            try {
                if (categories.isEmpty()) categories = repository.categories()
                do {
                    val indices = if (failed.isNotEmpty()) {
                        failed.toList().also { failed.clear() }
                    } else {
                        val end = minOf(nextIndex + 3, categories.size)
                        (nextIndex until end).toList().also { nextIndex = end }
                    }
                    coroutineScope {
                        for (index in indices) launch {
                            try {
                                loaded[index] = repository.meals(categories[index])
                                // Sorted category indices keep the final order independent of latency.
                                val recipes = loaded.values.flatten().distinctBy { it.id }
                                mutableState.value = mutableState.value.copy(recipes = recipes)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                failed.add(index)
                            }
                        }
                    }
                } while (mutableState.value.recipes.isEmpty() && failed.isEmpty() && nextIndex < categories.size)
                mutableState.value = mutableState.value.copy(
                    loading = false, error = failed.isNotEmpty(), hasMore = nextIndex < categories.size
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = true)
            } finally {
                busy = false
            }
        }
    }
}
