package dev.dotfood.data

import android.util.LruCache
import dev.dotfood.BuildConfig
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Serializable
data class Recipe(
    val id: String,
    val name: String,
    val photo: String?,
    val category: String?,
    val area: String?,
    val ingredients: List<RecipeIngredient> = emptyList(),
    val instructions: List<CookingInstruction> = emptyList(),
    val videoUrl: String? = null,
    val sourceUrl: String? = null,
    val ingredientsChecked: Boolean = false
)

@Serializable
data class RecipeIngredient(val name: String, val measure: String?)

internal data class RecipeFilters(
    val categories: Set<String> = emptySet(),
    val cuisines: Set<String> = emptySet(),
    val ingredients: Set<String> = emptySet()
)

internal sealed interface CraftingUpdate {
    data class Batch(val recipes: List<Recipe>) : CraftingUpdate
    data class Finished(val incomplete: Boolean, val limited: Boolean) : CraftingUpdate
}

class MealRepository {
    private companion object {
        // Both name search and lookup return full recipes.
        val details = LruCache<String, Recipe>(64)
        val craftingFilters = LruCache<String, List<String>>(120)
        val craftingDetails = LruCache<String, Recipe>(160)
        val dictionaries = TimedCache<List<String>>(4)
        val filterCache = TimedCache<List<Recipe>>(24)

        val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val lookupLock = Any()
        val activeLookups = mutableMapOf<String, ActiveLookup>()

        val api by lazy {
            val json = Json { ignoreUnknownKeys = true }
            Retrofit.Builder()
                .baseUrl("https://www.themealdb.com/api/json/v1/${BuildConfig.MEALDB_KEY}/")
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build().create(MealApi::class.java)
        }
    }

    private class ActiveLookup(val result: Deferred<Recipe?>, var consumers: Int = 0)

    private class TimedCache<T>(capacity: Int) {
        private data class Entry<T>(val storedAt: Long, val value: T)
        private val entries = LruCache<String, Entry<T>>(capacity)

        suspend fun getOrLoad(key: String, load: suspend () -> T): T {
            entries.get(key)?.let {
                if (System.nanoTime() - it.storedAt < 300_000_000_000L) return it.value
            }
            val value = load()
            kotlin.coroutines.coroutineContext.ensureActive()
            entries.put(key, Entry(System.nanoTime(), value))
            return value
        }
    }

    private suspend fun categoryNames() = dictionaries.getOrLoad("category-names") {
        api.categoryNames()?.meals.names()
    }

    suspend fun categories(): List<String> = withContext(Dispatchers.IO) {
        val primary = try {
            dictionaries.getOrLoad("categories") { api.categories()?.categories.names() }
        } catch (_: IOException) {
            emptyList()
        } catch (_: retrofit2.HttpException) {
            emptyList()
        }
        primary.ifEmpty { categoryNames() }
    }

    suspend fun meals(category: String): List<Recipe> = withContext(Dispatchers.IO) {
        filterCache.getOrLoad("category:$category") {
            api.filter(category)?.meals.orEmpty().mapNotNull { it?.toRecipe(category) }
                .distinctBy { it.id }.sortedWith(compareBy({ it.name }, { it.id }))
        }
    }

    internal fun craftingCandidates(groups: List<List<String>>): Flow<CraftingUpdate> = flow<CraftingUpdate> {
        val cached = details.snapshot() + craftingDetails.snapshot()
        if (cached.isNotEmpty()) emit(CraftingUpdate.Batch(cached.values.toList()))

        val byTerm = mutableMapOf<String, List<String>>()
        var incomplete = false
        val terms = groups.flatten().distinct()
        for (batch in terms.chunked(4)) {
            val results = coroutineScope { batch.map { term -> async { craftingIds(term) } }.awaitAll() }
            for ((term, result) in batch.zip(results)) {
                result.onSuccess { byTerm[term] = it }.onFailure { incomplete = true }
            }
            if (results.all { it.isFailure } || results.any { (it.exceptionOrNull() as? retrofit2.HttpException)?.code() == 429 }) {
                for (term in terms) {
                    craftingFilters.get(term.replace(' ', '_'))?.let { byTerm[term] = it }
                }
                break
            }
        }
        val pending = rankedCraftingIds(groups, byTerm).filterNot(cached::containsKey)
        var resolved = 0
        for (batch in pending.take(40).chunked(4)) {
            val results = coroutineScope {
                batch.map { id ->
                    async {
                        try {
                            Result.success(recipe(id)?.also { craftingDetails.put(id, it) })
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }.awaitAll()
            }
            if (results.any { it.isFailure }) incomplete = true
            val batchRecipes = results.mapNotNull { it.getOrNull() }
            resolved += batchRecipes.size
            if (batchRecipes.isNotEmpty()) emit(CraftingUpdate.Batch(batchRecipes))
            if (results.all { it.isFailure }) break
        }
        emit(CraftingUpdate.Finished(incomplete, limited = resolved < pending.size))
    }.flowOn(Dispatchers.IO)

    private suspend fun craftingIds(term: String): Result<List<String>> {
        val input = term.replace(' ', '_')
        return try {
            val ids = craftingFilters.get(input) ?: api.filter(ingredient = input)?.meals.orEmpty()
                .mapNotNull { it?.idMeal.clean() }.distinct().map { MEAL_ID_PREFIX + it }
                .also { craftingFilters.put(input, it) }
            Result.success(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recipe(id: String): Recipe? = withContext(Dispatchers.IO) {
        val sourceId = id.removePrefix(MEAL_ID_PREFIX)
        if (sourceId.isEmpty() || sourceId.any { it !in '0'..'9' }) return@withContext null
        val recipeId = MEAL_ID_PREFIX + sourceId
        val request = synchronized(lookupLock) {
            (details.get(recipeId) ?: craftingDetails.get(recipeId))?.let { return@withContext it }
            val pending = activeLookups[recipeId] ?: startLookup(recipeId, sourceId)
            pending.consumers++
            pending
        }
        try {
            request.result.await()
        } finally {
            synchronized(lookupLock) {
                request.consumers--
                if (request.consumers == 0 && activeLookups[recipeId] === request) {
                    activeLookups.remove(recipeId)
                    request.result.cancel()
                }
            }
        }
    }

    // Call with lookupLock held. A waiter starts the lazy task after joining the registry.
    private fun startLookup(recipeId: String, sourceId: String): ActiveLookup {
        lateinit var request: ActiveLookup
        val task = lookupScope.async(start = CoroutineStart.LAZY) {
            val result = api.lookup(sourceId)?.meals.orEmpty().filterNotNull().firstNotNullOfOrNull { dto ->
                dto.toRecipe(fromDetails = true)?.takeIf { it.id == recipeId }
            }
            synchronized(lookupLock) {
                ensureActive()
                if (result != null && activeLookups[recipeId] === request) details.put(recipeId, result)
            }
            result
        }
        request = ActiveLookup(task)
        activeLookups[recipeId] = request
        task.invokeOnCompletion {
            synchronized(lookupLock) {
                if (activeLookups[recipeId] === request) activeLookups.remove(recipeId)
            }
        }
        return request
    }

    suspend fun search(name: String): List<Recipe> = withContext(Dispatchers.IO) {
        if (name.isBlank()) emptyList()
        else api.search(name.trim())?.meals.orEmpty().mapNotNull { it?.toRecipe(fromDetails = true) }
            .distinctBy { it.id }.onEach { details.put(it.id, it) }
    }

    internal suspend fun checkAllergens(
        candidates: List<Recipe>,
        exclusions: Set<ExcludedAllergen>
    ): AllergenResults = withContext(Dispatchers.Default) {
        checkAllergenCandidates(candidates, exclusions, details.snapshot() + craftingDetails.snapshot(), ::recipe)
    }

    internal suspend fun find(query: String, filters: RecipeFilters): List<Recipe> = withContext(Dispatchers.IO) {
        var matches = if (query.isEmpty()) null else {
            val found = search(query)
            withContext(Dispatchers.Default) { found.associateBy(Recipe::id) }
        }
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.categories.isNotEmpty()) {
            val names = categoryNames()
            val group = names.filter { it in filters.categories }.flatMap { meals(it) }
            matches = withContext(Dispatchers.Default) { intersect(matches, group) }
        }
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.cuisines.isNotEmpty()) {
            val names = dictionaries.getOrLoad("areas") {
                api.areaNames()?.meals.orEmpty().mapNotNull { it?.strArea.clean() }.distinct()
            }
            val group = names.filter { it in filters.cuisines }.flatMap { area ->
                filterCache.getOrLoad("area:$area") {
                    api.filter(area = area)?.meals.orEmpty().mapNotNull { it?.toRecipe(area = area) }
                }
            }
            matches = withContext(Dispatchers.Default) { intersect(matches, group) }
        }
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.ingredients.isNotEmpty()) {
            val names = dictionaries.getOrLoad("ingredients") {
                api.ingredientNames()?.meals.orEmpty().mapNotNull { it?.strIngredient.clean() }
            }.toHashSet()
            if (!names.containsAll(filters.ingredients)) return@withContext emptyList()
            for (ingredient in filters.ingredients.sorted()) {
                val group = filterCache.getOrLoad("ingredient:$ingredient") {
                    api.filter(ingredient = ingredient.replace(' ', '_'))
                        ?.meals.orEmpty().mapNotNull { it?.toRecipe() }
                }
                matches = withContext(Dispatchers.Default) { intersect(matches, group) }
                if (matches?.isEmpty() == true) break
            }
        }
        withContext(Dispatchers.Default) {
            matches?.values.orEmpty().sortedWith(compareBy(Recipe::name, Recipe::id))
        }
    }
}

// Count each selected product once, even when several aliases return the same meal.
internal fun rankedCraftingIds(groups: List<List<String>>, byTerm: Map<String, List<String>>): List<String> {
    val coverage = mutableMapOf<String, Int>()
    for (aliases in groups) {
        val ids = aliases.flatMap { byTerm[it].orEmpty() }.toSet()
        for (id in ids) coverage[id] = coverage.getOrDefault(id, 0) + 1
    }
    return coverage.keys.sortedWith(compareByDescending<String> { coverage.getValue(it) }.thenBy { it })
}

private fun intersect(previous: Map<String, Recipe>?, group: List<Recipe>): Map<String, Recipe> {
    if (previous == null) return group.distinctBy(Recipe::id).associateBy(Recipe::id)
    val byId = group.distinctBy(Recipe::id).associateBy(Recipe::id)
    return previous.filterKeys { it in byId }.mapValues { (id, recipe) ->
        val match = byId.getValue(id)
        recipe.copy(category = recipe.category ?: match.category, area = recipe.area ?: match.area)
    }
}

private const val MEAL_ID_PREFIX = "themealdb:"

private fun String?.clean() = this?.trim()?.takeIf(String::isNotEmpty)

private fun List<CategoryDto?>?.names() =
    orEmpty().mapNotNull { it?.strCategory.clean() }.distinct().sorted()

internal fun MealDto.toRecipe(
    category: String? = null,
    area: String? = null,
    fromDetails: Boolean = false
): Recipe? {
    val id = idMeal.clean() ?: return null
    val name = strMeal.clean() ?: return null
    val names = ingredientNames().map { it.clean() }
    val measures = ingredientMeasures().map { it.clean() }
    val lastIngredient = names.indexOfLast { it != null }
    return Recipe(
        MEAL_ID_PREFIX + id, name, strMealThumb.clean(), strCategory.clean() ?: category,
        strArea.clean() ?: area,
        ingredients = names.zip(measures).mapNotNull { (ingredient, measure) ->
            ingredient?.let { RecipeIngredient(it, measure) }
        },
        instructions = RecipeInstructionParser.parse(strInstructions),
        videoUrl = strYoutube.clean(),
        sourceUrl = strSource.clean(),
        ingredientsChecked = fromDetails && lastIngredient >= 0 &&
            names.indices.none { names[it] == null && (it <= lastIngredient || measures[it] != null) }
    )
}
