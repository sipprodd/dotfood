package dev.dotfood

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.AllergenResults
import dev.dotfood.data.MealRepository
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeFilters
import dev.dotfood.data.ExcludedAllergen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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
    val allergenCheckIncomplete: Boolean = false,
    val page: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel : ViewModel() {
    private val repository = MealRepository()
    private val cardLookups = Semaphore(3)

    suspend fun cardDetails(id: String): Recipe? = cardLookups.withPermit {
        try {
            repository.recipe(id)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }
    private val mutableState = MutableStateFlow(CatalogState())
    private data class Request(
        val criteria: SearchCriteria = SearchCriteria(),
        val allergens: Set<ExcludedAllergen> = emptySet(),
        val searchAttempt: Int = 0
    ) {
        val searchKey get() = criteria to searchAttempt
    }

    private data class CheckedCatalog(
        val request: Request,
        val candidates: List<Recipe>,
        val result: AllergenResults
    )

    private val requests = MutableStateFlow(Request())
    private val searchResult = requests.map { it.searchKey }.distinctUntilChanged().transformLatest { key ->
        val criteria = key.first
        if (!criteria.active) {
            emit(key to CatalogState(loading = false))
            return@transformLatest
        }
        emit(key to CatalogState(criteria = criteria))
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
        emit(key to result)
    }

    private var checkedCatalog: CheckedCatalog? = null
    val state = combine(mutableState, requests, searchResult) { catalog, request, search ->
        val criteria = request.criteria
        val raw = when {
            !criteria.active -> catalog
            search.first == request.searchKey -> search.second
            else -> CatalogState(criteria = criteria)
        }
        request to raw.copy(allergens = request.allergens)
    }.distinctUntilChanged().transformLatest { (request, raw) ->
        if (requests.value != request) return@transformLatest
        if (checkedCatalog?.request != request) checkedCatalog = null
        val previous = checkedCatalog
        if (request.allergens.isEmpty() || raw.recipes.isEmpty()) {
            emit(raw)
        } else if (previous != null && previous.candidates === raw.recipes) {
            emit(raw.copy(recipes = previous.result.recipes, allergenCheckIncomplete = previous.result.incomplete))
        } else {
            val (kept, candidates) = if (previous == null) {
                emptyList<Recipe>() to raw.recipes
            } else withContext(Dispatchers.Default) {
                val oldById = previous.candidates.associateBy(Recipe::id)
                val retainedIds = HashSet<String>()
                val pending = raw.recipes.filter { recipe ->
                    ensureActive()
                    val checked = oldById[recipe.id] == recipe && recipe.id !in previous.result.unknownIds
                    if (checked) retainedIds.add(recipe.id)
                    !checked
                }
                previous.result.recipes.filter { it.id in retainedIds } to pending
            }
            if (requests.value != request) return@transformLatest
            if (candidates.isNotEmpty()) {
                emit(raw.copy(recipes = kept, loading = true,
                    allergenCheckIncomplete = previous?.result?.incomplete == true))
            }
            val newResult = if (candidates.isEmpty()) AllergenResults(emptyList(), false)
                else repository.checkAllergens(candidates, request.allergens)
            val result = withContext(Dispatchers.Default) {
                val accepted = (kept + newResult.recipes).mapTo(HashSet(), Recipe::id)
                val unknown = newResult.unknownIds
                AllergenResults(raw.recipes.filter {
                    ensureActive()
                    it.id in accepted
                }, unknown.isNotEmpty(), unknown)
            }
            if (requests.value == request) {
                checkedCatalog = CheckedCatalog(request, raw.recipes, result)
                emit(raw.copy(recipes = result.recipes, allergenCheckIncomplete = result.incomplete))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogState())
    private var categories = emptyList<String>()
    private var nextIndex = 0
    private val loaded = sortedMapOf<Int, List<Recipe>>()
    private val failed = sortedSetOf<Int>()
    private var busy = false

    init { load() }

    fun updateSearch(criteria: SearchCriteria, allergens: Set<ExcludedAllergen>) {
        val previous = requests.value
        requests.value = previous.copy(criteria = criteria, allergens = allergens,
            searchAttempt = if (previous.criteria == criteria) previous.searchAttempt else previous.searchAttempt + 1)
    }

    fun loadMore() {
        if (!requests.value.criteria.active && mutableState.value.hasMore && !state.value.loading && failed.isEmpty()) load()
    }

    fun retry() {
        if (!state.value.error) return
        val request = requests.value
        if (request.criteria.active) requests.value = request.copy(searchAttempt = request.searchAttempt + 1)
        else load()
    }

    private fun load() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(loading = true, error = false)
            try {
                if (categories.isEmpty()) categories = repository.categories()
                val previous = mutableState.value
                var recipes = previous.recipes
                var page = previous.page
                do {
                    val indices = if (failed.isNotEmpty()) {
                        failed.toList().also { failed.clear() }
                    } else {
                        val end = minOf(nextIndex + 3, categories.size)
                        (nextIndex until end).toList().also { nextIndex = end }
                    }
                    val outcomes = coroutineScope {
                        indices.map { index ->
                            async {
                                val recipes = try {
                                    repository.meals(categories[index])
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                                index to recipes
                            }
                        }.awaitAll()
                    }
                    for ((index, recipes) in outcomes) {
                        if (recipes == null) failed.add(index) else loaded[index] = recipes
                    }
                    val pages = loaded.values.toList()
                    recipes = withContext(Dispatchers.Default) {
                        val seen = HashSet<String>()
                        buildList {
                            for (page in pages) for (recipe in page) {
                                ensureActive()
                                if (seen.add(recipe.id)) add(recipe)
                            }
                        }.let { if (previous.recipes == it) previous.recipes else it }
                    }
                    page++
                } while (recipes.isEmpty() && failed.isEmpty() && nextIndex < categories.size)
                mutableState.value = previous.copy(
                    recipes = recipes, page = page, loading = false, error = failed.isNotEmpty(), hasMore = nextIndex < categories.size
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
