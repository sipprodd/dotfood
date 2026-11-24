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
    private val selection = slots.map(::craftingSelection).distinctUntilChanged()
    private data class MatchedRecipe(val recipe: Recipe, val match: CraftingMatch?)
    private data class RemoteResults(
        val matches: List<CraftingMatch> = emptyList(),
        val finished: CraftingUpdate.Finished? = null
    )

    private var displayResults: StateFlow<CraftingResults>? = null

    fun results(favorites: StateFlow<FavoritesState>): StateFlow<CraftingResults> {
        displayResults?.let { return it }
        return combine(selection, refresh) { selected, attempt -> selected to attempt }
            .transformLatest { (selected, attempt) ->
                if (selected.isEmpty()) {
                    if (craftingSelection(slots.value).isEmpty()) emit(CraftingResults())
                    return@transformLatest
                }

                fun isCurrent() = craftingSelection(slots.value) == selected && refresh.value == attempt
                if (!isCurrent()) return@transformLatest
                val previous = displayResults?.value?.takeIf { it.selection == selected }
                emit(previous?.copy(status = CraftingStatus.Loading, networkError = false, limited = false)
                    ?: CraftingResults(selected, status = CraftingStatus.Loading))

                val initialRecipes = favorites.value.recipes
                val initialMatches = matchOnDefault(initialRecipes?.values.orEmpty(), selected)

                suspend fun display(local: List<CraftingMatch>, remote: RemoteResults) {
                    val result = withContext(Dispatchers.Default) {
                        val ranked = CraftingMatcher.merge(local, remote.matches) { ensureActive() }
                        val matches = CraftingMatcher.visible(ranked, selected.size, onlyComplete = false)
                        val complete = CraftingMatcher.visible(ranked, selected.size, onlyComplete = true)
                        val status = when {
                            remote.finished == null -> CraftingStatus.Loading
                            remote.finished.incomplete && matches.isEmpty() && complete.isEmpty() -> CraftingStatus.Error
                            remote.finished.incomplete || remote.finished.limited -> CraftingStatus.Partial
                            else -> CraftingStatus.Success
                        }
                        CraftingResults(selected, matches, status,
                            networkError = remote.finished?.incomplete == true,
                            limited = remote.finished?.limited == true,
                            completeMatches = complete)
                    }
                    if (isCurrent()) emit(result)
                }

                if (previous == null) display(initialMatches, RemoteResults())
                if (!isCurrent()) return@transformLatest

                val local = favorites.map { it.recipes }
                    .distinctUntilChanged { previousRecipes, nextRecipes -> previousRecipes === nextRecipes }
                    .mapLatest { recipes ->
                        if (recipes === initialRecipes) initialMatches
                        else matchOnDefault(recipes?.values.orEmpty(), selected)
                    }
                combine(local, remoteResults(selected)) { saved, remote -> saved to remote }
                    .collect { (saved, remote) -> display(saved, remote) }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, CraftingResults())
            .also { displayResults = it }
    }

    private fun remoteResults(selected: Set<String>) = flow {
        val processed = HashMap<String, MatchedRecipe>()
        var matches = emptyList<CraftingMatch>()
        delay(250)
        repository.craftingCandidates(CraftingProductCatalog.candidateTerms(selected))
            .catch { error ->
                if (error is CancellationException || error !is Exception) throw error
                emit(CraftingUpdate.Finished(incomplete = true, limited = false))
            }
            .collect { update ->
                when (update) {
                    is CraftingUpdate.Batch -> {
                        matches = withContext(Dispatchers.Default) {
                            val changed = update.recipes.filter {
                                ensureActive()
                                processed[it.id]?.recipe != it
                            }
                            if (changed.isEmpty()) return@withContext matches
                            val newMatches = CraftingMatcher.match(changed, selected) { ensureActive() }
                                .associateBy { it.recipe.id }
                            changed.forEach { processed[it.id] = MatchedRecipe(it, newMatches[it.id]) }
                            processed.values.mapNotNull { it.match }
                        }
                        emit(RemoteResults(matches))
                    }
                    is CraftingUpdate.Finished -> emit(RemoteResults(matches, update))
                }
            }
    }

    private suspend fun matchOnDefault(recipes: Collection<Recipe>, selected: Set<String>) =
        withContext(Dispatchers.Default) {
            CraftingMatcher.match(recipes.toList(), selected) { ensureActive() }
        }

    fun add(product: String): Int? {
        if (product !in CraftingProductCatalog.byId) return null
        val index = slots.value.indexOfFirst(String::isEmpty)
        if (index < 0) return null
        val updated = ArrayList(slots.value)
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
