package dev.dotfood

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.CraftingUpdate
import dev.dotfood.data.MealRepository
import dev.dotfood.data.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

internal enum class CraftingStatus { EmptySelection, Loading, Success, Partial, Error }

internal data class CraftingResults(
    val selection: Set<String> = emptySet(),
    val matches: List<CraftingMatch> = emptyList(),
    val status: CraftingStatus = CraftingStatus.EmptySelection,
    val networkError: Boolean = false,
    val limited: Boolean = false,
    val completeMatches: List<CraftingMatch> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class CraftingViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val repository = MealRepository()
    private val slotsKey = "craftProductSlotsV11"
    val slots = savedState.getStateFlow(slotsKey, restoredSlots(savedState, slotsKey))
    val onlyComplete = savedState.getStateFlow("craftComplete", false)
    private val refresh = MutableStateFlow(0)
    // A new product can occupy an earlier vacant slot. Keep selection order across recreation.
    private val orderKey = "craftSelectionOrder"
    private fun orderedProducts(): List<String> {
        val selected = craftingSelection(slots.value)
        val order = savedState.get<ArrayList<String>>(orderKey).orEmpty()
        return (order.filter { it in selected } + selected).distinct()
    }
    private val selection = slots.map { orderedProducts() }.distinctUntilChanged()
    private data class MatchedRecipe(val recipe: Recipe, val match: CraftingMatch?)
    private data class RemoteResults(
        val matches: List<CraftingMatch> = emptyList(),
        val finished: CraftingUpdate.Finished? = null
    )

    private var displayResults: StateFlow<CraftingResults>? = null

    fun results(favorites: StateFlow<FavoritesState>): StateFlow<CraftingResults> {
        displayResults?.let { return it }
        val anchor = selection.map { it.firstOrNull() }.distinctUntilChanged()
        return combine(anchor, refresh) { first, attempt -> first to attempt }
            .transformLatest { (first, attempt) ->
                if (first == null) {
                    emit(CraftingResults())
                    return@transformLatest
                }
                val base = setOf(first)
                val local = favorites.map { it.recipes }
                    .distinctUntilChanged { previous, next -> previous === next }
                    .mapLatest { recipes -> matchOnDefault(recipes?.values.orEmpty(), base) }
                val remote = remoteResults(first)
                var lastSelection = emptySet<String>()
                val refined = HashMap<String, MatchedRecipe>()
                combine(selection, local, remote) { ordered, saved, network -> Triple(ordered, saved, network) }
                    .collectLatest { (ordered, saved, network) ->
                        if (ordered.firstOrNull() != first || ordered != orderedProducts()) return@collectLatest
                        val selected = ordered.toSet()
                        val result = withContext(Dispatchers.Default) {
                            val candidates = (saved + network.matches).distinctBy { it.recipe.id }
                            if (selected != lastSelection) {
                                refined.clear()
                                lastSelection = selected
                            }
                            val evaluated = if (selected == base) candidates else {
                                refined.keys.retainAll(candidates.mapTo(HashSet()) { it.recipe.id })
                                updateMatches(refined, candidates.map { it.recipe }, selected) { ensureActive() }
                                refined.values.mapNotNull { it.match }
                            }
                            val matches = CraftingMatcher.rank(
                                CraftingMatcher.visible(evaluated, selected.size, onlyComplete = false)
                            ) { ensureActive() }
                            val finished = network.finished
                            val status = when {
                                finished == null -> CraftingStatus.Loading
                                finished.incomplete && matches.isEmpty() -> CraftingStatus.Error
                                finished.incomplete || finished.limited -> CraftingStatus.Partial
                                else -> CraftingStatus.Success
                            }
                            CraftingResults(selected, matches, status,
                                networkError = finished?.incomplete == true,
                                limited = finished?.limited == true,
                                completeMatches = matches.filter { it.missing.isEmpty() })
                        }
                        if (ordered == orderedProducts() && refresh.value == attempt) emit(result)
                    }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, CraftingResults())
            .also { displayResults = it }
    }

    private fun remoteResults(first: String) = flow {
        val selected = setOf(first)
        val processed = HashMap<String, MatchedRecipe>()
        var matches = emptyList<CraftingMatch>()
        emit(RemoteResults())
        delay(250)
        repository.craftingCandidates(CraftingProductCatalog.candidateTerms(first))
            .catch { error ->
                if (error is CancellationException || error !is Exception) throw error
                emit(CraftingUpdate.Finished(incomplete = true, limited = false))
            }
            .collect { update ->
                when (update) {
                    is CraftingUpdate.Batch -> {
                        matches = withContext(Dispatchers.Default) {
                            updateMatches(processed, update.recipes, selected) { ensureActive() }
                            processed.values.mapNotNull { it.match }
                        }
                        emit(RemoteResults(matches))
                    }
                    is CraftingUpdate.Finished -> emit(RemoteResults(matches, update))
                }
            }
    }

    private fun updateMatches(
        cache: MutableMap<String, MatchedRecipe>,
        recipes: Collection<Recipe>,
        selected: Set<String>,
        checkCancelled: () -> Unit
    ) {
        for (recipe in recipes) {
            checkCancelled()
            if (cache[recipe.id]?.recipe != recipe) {
                cache[recipe.id] = MatchedRecipe(recipe, CraftingMatcher.matchRecipe(recipe, selected))
            }
        }
    }

    private suspend fun matchOnDefault(recipes: Collection<Recipe>, selected: Set<String>) =
        withContext(Dispatchers.Default) {
            CraftingMatcher.match(recipes, selected) { ensureActive() }
        }

    fun add(product: String): Int? {
        if (product !in CraftingProductCatalog.byId) return null
        val index = slots.value.indexOfFirst(String::isEmpty)
        if (index < 0) return null
        val updated = ArrayList(slots.value)
        savedState[orderKey] = ArrayList((orderedProducts() + product).distinct())
        updated[index] = product
        savedState[slotsKey] = updated
        return index
    }

    fun remove(index: Int) {
        val updated = ArrayList(slots.value)
        updated[index] = ""
        savedState[slotsKey] = updated
    }

    fun reset() {
        savedState[slotsKey] = emptySlots()
    }

    fun setOnlyComplete(value: Boolean) {
        savedState["craftComplete"] = value
    }

    fun retryResults() {
        if (displayResults?.value?.networkError == true) refresh.value++
    }

}

private fun emptySlots() = ArrayList(List(9) { "" })

private fun restoredSlots(savedState: SavedStateHandle, key: String): ArrayList<String> {
    val current = savedState.get<ArrayList<String>>(key)
    val legacy = savedState.get<ArrayList<String>>("craftSlots").orEmpty()
    val restored = if (current != null) {
        ArrayList(List(9) { index -> current.getOrNull(index)?.takeIf { it in CraftingProductCatalog.byId }.orEmpty() })
    } else {
        ArrayList(List(9) { index ->
            legacy.getOrNull(index)?.let(CraftingProductCatalog::reliableProduct)?.id.orEmpty()
        })
    }
    savedState[key] = restored
    return restored
}

internal fun craftingSelection(slots: List<String>): Set<String> =
    slots.filter { it in CraftingProductCatalog.byId }.toSet()
