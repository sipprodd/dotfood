package dev.dotfood.data

import android.util.LruCache
import dev.dotfood.BuildConfig
import java.io.IOException
import kotlinx.coroutines.Dispatchers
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
    val sourceUrl: String? = null
)

@Serializable
data class RecipeIngredient(val name: String, val measure: String?)

internal data class RecipeFilters(
    val categories: Set<String> = emptySet(),
    val cuisines: Set<String> = emptySet(),
    val ingredients: Set<String> = emptySet()
)

class MealRepository {
    private companion object {
        // Both name search and lookup return full recipes.
        val details = LruCache<String, Recipe>(64)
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

    suspend fun recipe(id: String): Recipe? = withContext(Dispatchers.IO) {
        val sourceId = id.removePrefix(MEAL_ID_PREFIX)
        if (sourceId.isEmpty() || sourceId.any { it !in '0'..'9' }) return@withContext null
        val recipeId = MEAL_ID_PREFIX + sourceId
        details.get(recipeId)?.let { return@withContext it }
        api.lookup(sourceId)?.meals.orEmpty().filterNotNull().firstNotNullOfOrNull { dto ->
            dto.toRecipe()?.takeIf { it.id == recipeId }
        }?.also { details.put(recipeId, it) }
    }

    suspend fun search(name: String): List<Recipe> = withContext(Dispatchers.IO) {
        if (name.isBlank()) emptyList()
        else api.search(name.trim())?.meals.orEmpty().mapNotNull { it?.toRecipe() }
            .distinctBy { it.id }.onEach { details.put(it.id, it) }
    }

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

private fun MealDto.toRecipe(category: String? = null, area: String? = null): Recipe? {
    val id = idMeal.clean() ?: return null
    val name = strMeal.clean() ?: return null
    return Recipe(
        MEAL_ID_PREFIX + id, name, strMealThumb.clean(), strCategory.clean() ?: category,
        strArea.clean() ?: area,
        ingredients = ingredientNames().zip(ingredientMeasures()).mapNotNull { (ingredient, measure) ->
            ingredient.clean()?.let { RecipeIngredient(it, measure.clean()) }
        },
        instructions = RecipeInstructionParser.parse(strInstructions),
        videoUrl = strYoutube.clean(),
        sourceUrl = strSource.clean()
    )
}
