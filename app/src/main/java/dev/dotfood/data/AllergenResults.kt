package dev.dotfood.data

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

internal data class AllergenResults(
    val recipes: List<Recipe>,
    val unknownIds: Set<String> = emptySet()
) {
    val incomplete get() = unknownIds.isNotEmpty()
}

private const val LOOKUP_BUDGET = 24
private const val LOOKUP_BATCH_SIZE = 4

internal suspend fun checkAllergenCandidates(
    candidates: List<Recipe>,
    exclusions: Set<ExcludedAllergen>,
    cached: Map<String, Recipe>,
    lookup: suspend (String) -> Recipe?
): AllergenResults {
    val context = coroutineContext
    val possibleMatches = candidates.filter { candidate ->
        context.ensureActive()
        exclusions.none { it.statusIn(candidate) == AllergenStatus.Detected }
    }
    val resolved = possibleMatches.associateByTo(linkedMapOf(), Recipe::id) { candidate ->
        if (candidate.ingredientsChecked) candidate else cached[candidate.id] ?: candidate
    }
    val unresolved = resolved.values.asSequence()
        .filter { recipe ->
            context.ensureActive()
            val statuses = exclusions.map { it.statusIn(recipe) }
            AllergenStatus.Unknown in statuses && AllergenStatus.Detected !in statuses
        }
        .take(LOOKUP_BUDGET)
        .toList()

    for (batch in unresolved.chunked(LOOKUP_BATCH_SIZE)) {
        val outcomes = coroutineScope {
            batch.map { candidate -> async { lookupForAllergens(candidate.id, lookup) } }.awaitAll()
        }
        outcomes.forEachIndexed { index, outcome ->
            val id = batch[index].id
            outcome.getOrNull()?.takeIf { it.id == id }?.let { resolved[id] = it }
        }
        if (outcomes.all { it.isFailure } ||
            outcomes.any { (it.exceptionOrNull() as? HttpException)?.code() == 429 }) break
    }

    val matches = mutableListOf<Recipe>()
    val unknown = mutableSetOf<String>()
    for (candidate in possibleMatches) {
        context.ensureActive()
        val recipe = resolved.getValue(candidate.id)
        val statuses = exclusions.map { it.statusIn(recipe) }
        if (AllergenStatus.Detected in statuses) continue
        if (AllergenStatus.Unknown in statuses) unknown.add(candidate.id)
        else matches.add(candidate)
    }
    return AllergenResults(matches, unknown)
}

private suspend fun lookupForAllergens(id: String, lookup: suspend (String) -> Recipe?): Result<Recipe?> =
    try {
        Result.success(lookup(id))
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: HttpException) {
        Result.failure(e)
    } catch (e: SerializationException) {
        Result.failure(e)
    }
