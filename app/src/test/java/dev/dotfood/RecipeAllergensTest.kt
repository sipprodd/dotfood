package dev.dotfood

import dev.dotfood.data.AllergenStatus
import dev.dotfood.data.ExcludedAllergen
import dev.dotfood.data.MealDto
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeIngredient
import dev.dotfood.data.checkAllergenCandidates
import dev.dotfood.data.matchesAllergenExclusions
import dev.dotfood.data.toRecipe
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeAllergensTest {
    @Test
    fun summaryEmptyDetailsAndIncompleteDetailsAreUnknown() {
        val dto = MealDto(idMeal = "12", strMeal = "Soup")
        val recipes = listOf(
            dto.copy(strIngredient1 = "Water").toRecipe(),
            dto.toRecipe(fromDetails = true),
            dto.copy(strIngredient1 = "Water", strIngredient3 = "Rice").toRecipe(fromDetails = true),
            dto.copy(strIngredient1 = "Water", strMeasure2 = "1 tsp").toRecipe(fromDetails = true)
        )
        for (item in recipes) {
            val recipe = requireNotNull(item)
            assertEquals(AllergenStatus.Unknown, ExcludedAllergen.Milk.statusIn(recipe))
            assertFalse(recipe.matchesAllergenExclusions(setOf(ExcludedAllergen.Milk)))
        }
        val details = requireNotNull(dto.copy(strIngredient1 = "Water").toRecipe(fromDetails = true))
        assertEquals(AllergenStatus.NotDetected, ExcludedAllergen.Milk.statusIn(details))
    }

    @Test
    fun detectedIngredientTakesPrecedenceOverIncompleteData() {
        val partial = recipe("1", false, "milk")
        assertEquals(AllergenStatus.Detected, ExcludedAllergen.Milk.statusIn(partial))
        assertEquals(AllergenStatus.Unknown, ExcludedAllergen.Eggs.statusIn(partial))
    }

    @Test
    fun recognizesAliasesAndIngredientVariantsAtWordBoundaries() {
        val variants = mapOf(
            ExcludedAllergen.Milk to "Unsalted butter",
            ExcludedAllergen.Eggs to "Free-range egg yolks",
            ExcludedAllergen.Fish to "Thai fish sauce",
            ExcludedAllergen.Crustaceans to "King prawns",
            ExcludedAllergen.Molluscs to "Calamari rings",
            ExcludedAllergen.Peanuts to "GROUNDNUT oil",
            ExcludedAllergen.TreeNuts to "Ground almond flour",
            ExcludedAllergen.Soy to "Dark soya sauce",
            ExcludedAllergen.Wheat to "All-purpose flour",
            ExcludedAllergen.Sesame to "Tahini paste"
        )
        for ((allergen, ingredient) in variants) {
            assertEquals(ingredient, AllergenStatus.Detected, allergen.statusIn(recipe("1", true, ingredient)))
        }
        assertEquals(AllergenStatus.NotDetected, ExcludedAllergen.Eggs.statusIn(recipe("1", true, "Eggplant")))
        assertEquals(AllergenStatus.NotDetected, ExcludedAllergen.Milk.statusIn(recipe("1", true, "Peanut butter")))
        assertEquals(AllergenStatus.Detected, ExcludedAllergen.Milk.statusIn(recipe("1", true, "Coconut milk and butter")))
    }

    @Test
    fun allSelectedExclusionsMustPass() {
        val exclusions = setOf(ExcludedAllergen.Soy, ExcludedAllergen.Sesame)
        assertTrue(recipe("1", true, "Rice").matchesAllergenExclusions(exclusions))
        assertFalse(recipe("2", true, "Rice", "Tamari").matchesAllergenExclusions(exclusions))
        assertFalse(recipe("3", true, "Rice", "Tahini").matchesAllergenExclusions(exclusions))
        assertFalse(recipe("4", false, "Rice").matchesAllergenExclusions(exclusions))
        assertTrue(recipe("4", false).matchesAllergenExclusions(emptySet()))
    }

    @Test
    fun usesCheckedCacheAndKeepsFailedAndOverBudgetLookupsHidden() = runBlocking {
        val candidates = (1..30).map { recipe(it.toString(), false) }
        val requested = mutableListOf<String>()
        val result = checkAllergenCandidates(
            candidates, setOf(ExcludedAllergen.Milk), mapOf("1" to recipe("1", true, "Rice"))
        ) { id ->
            requested.add(id)
            when (id) {
                "2" -> throw IOException()
                "3" -> recipe(id, true, "Whey powder")
                "4" -> recipe(id, false)
                else -> recipe(id, true, "Rice")
            }
        }
        assertEquals((2..25).map(Int::toString), requested)
        assertEquals(listOf("1") + (5..25).map(Int::toString), result.recipes.map(Recipe::id))
        assertTrue(result.incomplete)
    }

    private fun recipe(id: String, checked: Boolean, vararg ingredients: String) = Recipe(
        id, "Recipe", null, null, null,
        ingredients = ingredients.map { RecipeIngredient(it, null) },
        ingredientsChecked = checked
    )
}
