package dev.dotfood

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.CraftingCandidates
import dev.dotfood.data.MealRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

internal data class CraftingResults(
    val selection: Set<String> = emptySet(),
    val matches: List<CraftingMatch> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val limited: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class CraftingViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val repository = MealRepository()
    private val slotsKey = "craftProductSlotsV11"
    val slots = savedState.getStateFlow(slotsKey, restoredSlots(savedState, slotsKey))
    val onlyComplete = savedState.getStateFlow("craftComplete", false)
    private val refresh = MutableStateFlow(0)
    private val selection = slots.map(::craftingSelection).distinctUntilChanged()
    val results = combine(selection, refresh) { selected, attempt -> selected to attempt }
        .transformLatest { (selected, _) ->
            if (selected.isEmpty()) {
                emit(CraftingResults())
                return@transformLatest
            }
            emit(CraftingResults(selected, loading = true))
            delay(250)
            val candidates = try {
                repository.craftingCandidates(CraftingProductCatalog.candidateTerms(selected))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CraftingCandidates(emptyList(), incomplete = true)
            }
            emit(CraftingResults(
                selected, CraftingMatcher.match(candidates.recipes, selected),
                error = candidates.incomplete, limited = candidates.limited
            ))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CraftingResults())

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
        if (!results.value.loading) refresh.value++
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
