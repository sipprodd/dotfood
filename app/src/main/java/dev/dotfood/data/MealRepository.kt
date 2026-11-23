package dev.dotfood.data

import android.util.LruCache
import dev.dotfood.BuildConfig
import java.io.IOException
import kotlinx.coroutines.CancellationException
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

internal data class CraftingCandidates(
    val recipes: List<Recipe>,
    val incomplete: Boolean,
    val limited: Boolean = false
)

class MealRepository {
    private companion object {
        // Both name search and lookup return full recipes.
        val details = LruCache<String, Recipe>(64)
        val craftingFilters = LruCache<String, List<String>>(120)
        val craftingDetails = LruCache<String, Recipe>(160)
    }

    private val api by lazy {
        val json = Json { ignoreUnknownKeys = true }
        Retrofit.Builder()
            .baseUrl("https://www.themealdb.com/api/json/v1/${BuildConfig.MEALDB_KEY}/")
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create(MealApi::class.java)
    }

    suspend fun categories(): List<String> = withContext(Dispatchers.IO) {
        val primary = try {
            api.categories()?.categories.names()
        } catch (_: IOException) {
            emptyList()
        } catch (_: retrofit2.HttpException) {
            emptyList()
        }
        primary.ifEmpty { api.categoryNames()?.meals.names() }
    }

    suspend fun meals(category: String): List<Recipe> = withContext(Dispatchers.IO) {
        api.filter(category)?.meals.orEmpty().mapNotNull { it?.toRecipe(category) }
            .distinctBy { it.id }.sortedWith(compareBy({ it.name }, { it.id }))
    }

    internal suspend fun craftingCandidates(productTerms: List<List<String>>): CraftingCandidates = withContext(Dispatchers.IO) {
        val byTerm = mutableMapOf<String, List<String>>()
        var incomplete = false
        val terms = productTerms.flatten().distinct()
        for (batch in terms.chunked(4)) {
            val outcomes = coroutineScope {
                batch.map { term -> async { term to craftingIds(term) } }.awaitAll()
            }
            for ((term, outcome) in outcomes) {
                if (outcome.isFailure) incomplete = true
                else byTerm[term] = outcome.getOrThrow()
            }
            if (outcomes.all { it.second.isFailure }) {
                // Retain already cached filters, including terms from batches that were not requested.
                terms.forEach { term ->
                    craftingFilters.get(term.replace(' ', '_'))?.let { byTerm[term] = it }
                }
                break
            }
        }
        val groups = productTerms.map { aliases -> aliases.flatMap { byTerm[it].orEmpty() }.distinct() }
        // Traverse each ingredient list in turn so a common ingredient cannot fill the budget.
        val occurrences = groups.flatten().groupingBy { it }.eachCount()
        val candidates = (0 until (groups.maxOfOrNull { it.size } ?: 0)).flatMap { index ->
            groups.mapNotNull { it.getOrNull(index) }
        }.distinct().sortedByDescending { occurrences[it] }
        val cached = (details.snapshot() + craftingDetails.snapshot()).values
        val checked = ArrayList<Recipe>()
        for (batch in candidates.asSequence().filter { craftingDetails.get(it) == null && details.get(it) == null }
            .take(40).toList().chunked(4)) {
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
            checked.addAll(results.mapNotNull { it.getOrNull() })
            if (results.all { it.isFailure }) break
        }
        CraftingCandidates((checked + cached).distinctBy(Recipe::id), incomplete,
            limited = candidates.any { craftingDetails.get(it) == null && details.get(it) == null })
    }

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
        (details.get(recipeId) ?: craftingDetails.get(recipeId))?.let { return@withContext it }
        api.lookup(sourceId)?.meals.orEmpty().filterNotNull().firstNotNullOfOrNull { dto ->
            dto.toRecipe(fromDetails = true)?.takeIf { it.id == recipeId }
        }?.also { details.put(recipeId, it) }
    }

    suspend fun search(name: String): List<Recipe> = withContext(Dispatchers.IO) {
        if (name.isBlank()) emptyList()
        else api.search(name.trim())?.meals.orEmpty().mapNotNull { it?.toRecipe(fromDetails = true) }
            .distinctBy { it.id }.onEach { details.put(it.id, it) }
    }

    internal suspend fun checkAllergens(
        candidates: List<Recipe>,
        exclusions: Set<ExcludedAllergen>
    ): AllergenResults = checkAllergenCandidates(
        candidates, exclusions, details.snapshot() + craftingDetails.snapshot(), ::recipe
    )

    internal suspend fun find(query: String, filters: RecipeFilters): List<Recipe> = withContext(Dispatchers.IO) {
        var matches = if (query.isEmpty()) null else search(query).associateBy(Recipe::id)
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.categories.isNotEmpty()) {
            val names = api.categoryNames()?.meals.names()
            val group = names.filter { it in filters.categories }.flatMap { meals(it) }
            matches = intersect(matches, group)
        }
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.cuisines.isNotEmpty()) {
            val names = api.areaNames()?.meals.orEmpty().mapNotNull { it?.strArea.clean() }.distinct()
            val group = names.filter { it in filters.cuisines }.flatMap { area ->
                api.filter(area = area)?.meals.orEmpty().mapNotNull { it?.toRecipe(area = area) }
            }
            matches = intersect(matches, group)
        }
        if (matches?.isEmpty() == true) return@withContext emptyList()

        if (filters.ingredients.isNotEmpty()) {
            val names = api.ingredientNames()?.meals.orEmpty().mapNotNull { it?.strIngredient.clean() }.toSet()
            if (!names.containsAll(filters.ingredients)) return@withContext emptyList()
            for (ingredient in filters.ingredients.sorted()) {
                val group = api.filter(ingredient = ingredient.replace(' ', '_'))
                    ?.meals.orEmpty().mapNotNull { it?.toRecipe() }
                matches = intersect(matches, group)
                if (matches.isEmpty()) break
            }
        }
        matches?.values.orEmpty().sortedWith(compareBy(Recipe::name, Recipe::id))
    }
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
