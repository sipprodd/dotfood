package dev.dotfood

import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeIngredient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftingMatcherTest {
    @Test fun aliasesMatchExactlyAndDuplicatesCountOnce() {
        val dish = recipe("omelette", "EGG", "Eggs", "Red Onion", " Garlic__Cloves ")
        val result = CraftingMatcher.match(listOf(dish, dish), listOf("egg", "egg", "onion", "garlic")).single()
        assertEquals(2, result.matched)
        assertEquals(3, result.total)
        assertEquals(listOf("Red Onion"), result.missing)
        assertEquals(listOf("Red Onion"), result.conditional)
    }

    @Test fun completeModeRequiresEveryIngredientIncludingStaples() {
        val dishes = listOf(recipe("rice", "rice", "water", "salt"), recipe("seasoned", "rice", "salt"))
        val products = listOf("rice", "salt", "oil")
        assertEquals(listOf("seasoned"), CraftingMatcher.visible(CraftingMatcher.match(dishes, products), 3, true)
            .map { it.recipe.id })
        assertTrue(CraftingMatcher.match(listOf(recipe("empty")), products).isEmpty())
    }

    @Test fun rankBySelectedCoverageBeforeMissingCount() {
        val dishes = listOf(
            recipe("less", "egg", "salt"), recipe("more", "egg", "onion", "salt"),
            recipe("complete", "egg"), recipe("two missing", "egg", "onion", "salt", "milk")
        )
        assertEquals(listOf("more", "two missing", "complete", "less"),
            CraftingMatcher.match(dishes, listOf("onion", "egg")).map { it.recipe.id })
    }

    @Test fun partialResultsApplyTheAdvertisedRules() {
        val dishes = (1..12).map { recipe(it.toString(), "egg", "milk") } + recipe("remote", "egg", "salt", "milk")
        val matches = CraftingMatcher.match(dishes, listOf("egg"))
        assertEquals(8, CraftingMatcher.visible(matches, 1, false).size)
        val twoProducts = CraftingMatcher.match(dishes, listOf("egg", "garlic"))
        assertEquals(13, CraftingMatcher.visible(twoProducts, 2, false).size)
        assertTrue(CraftingMatcher.visible(matches, 1, true).isEmpty())
        assertTrue(CraftingMatcher.match(dishes, emptyList()).isEmpty())
    }

    @Test fun multipleVarietiesCountOnceAndMissingSuppliesDoNotHideMatches() {
        val dishes = listOf(recipe("both", " Spaghetti ", "BACON", "Egg", "Salt", "Pepper", "Water"),
            recipe("one", "Penne", "Spaghetti"))
        val results = CraftingMatcher.visible(CraftingMatcher.match(dishes, listOf("pasta", "bacon")), 2, false)
        assertEquals(listOf("both", "one"), results.map { it.recipe.id })
        assertEquals(listOf(2, 1), results.map { it.selectedMatches })
        assertTrue(results.all { it.missing.isNotEmpty() })
        assertTrue(CraftingMatcher.visible(results, 2, true).isEmpty())
    }

    @Test fun catalogContainsExactlyTheRequestedUniqueProducts() {
        val products = CraftingProductCatalog.products
        assertEquals(72, products.size)
        assertEquals(72, products.map { it.id }.toSet().size)
        assertEquals(72, products.map { it.label }.toSet().size)
        assertEquals(listOf(16, 14, 9, 12, 7, 7, 7),
            ProductCategory.entries.map { category -> products.count { it.category == category } })
        val reliableNames = products.flatMap { it.reliable }
        assertEquals(reliableNames.size, reliableNames.toSet().size)
        assertTrue(products.all { it.emoji.isNotBlank() && it.reliable.isNotEmpty() })
    }

    @Test fun bothLanguagesAndHouseholdSynonymsAreSearchable() {
        val catalog = CraftingProductCatalog.byId
        assertTrue(catalog.getValue("tomato").matchesQuery(" ТОМАТ ", "Помидоры", "Tomatoes"))
        assertTrue(catalog.getValue("flour").matchesQuery("пшеничная мука", "Мука", "Flour"))
        assertTrue(catalog.getValue("egg").matchesQuery("куриное яйцо", "Яйца", "Eggs"))
        assertTrue(catalog.getValue("pasta").matchesQuery("спагетти", "Макароны", "Pasta"))
        assertTrue(catalog.getValue("pasta").matchesQuery("SPAGHETTI", "Макароны", "Pasta"))
        assertTrue(!catalog.getValue("chicken").matchesQuery("turkey", "Курица", "Chicken"))
    }

    @Test fun conditionalVarietiesStayMissingAndNeverCountInCompleteMode() {
        val selected = setOf("cheese", "flour", "mince", "fish")
        val ingredients = listOf("Cheddar", "Mozzarella", "Parmesan", "Self-Raising Flour", "Beef Mince", "Salmon")
        assertTrue(ingredients.all { CraftingProductCatalog.fit(it, selected) == IngredientFit.Conditional })
        val matches = CraftingMatcher.match(listOf(recipe("varieties", *ingredients.toTypedArray())), selected)
        assertEquals(0, matches.single().matched)
        assertEquals(ingredients, matches.single().missing)
        assertEquals(ingredients, matches.single().conditional)
        assertTrue(CraftingMatcher.visible(matches, selected.size, true).isEmpty())
        assertEquals(matches, CraftingMatcher.visible(matches, selected.size, false))
    }

    @Test fun incompatibleAndUnknownIngredientsStayUnavailable() {
        val selected = setOf("flour", "milk", "soy_sauce", "chicken", "beef", "tomato", "potato")
        val ingredients = listOf("Almond Flour", "Coconut Milk", "Fish Sauce", "Turkey", "Pork",
            "Tomato Paste", "Sweet Potatoes", "Unknown blend")
        assertTrue(ingredients.all { CraftingProductCatalog.fit(it, selected) == IngredientFit.Unavailable })
        assertEquals(IngredientFit.Reliable, CraftingProductCatalog.fit("Tomatoes", selected))
        assertEquals(IngredientFit.Reliable, CraftingProductCatalog.fit("Salmon", setOf("fish", "salmon")))
    }

    @Test fun candidateQueriesUseIngredientNamesAndOnlyKnownProducts() {
        val groups = CraftingProductCatalog.candidateTerms(setOf("mince", "tomato", "unknown"))
        assertEquals(2, groups.size)
        assertTrue(groups.flatten().containsAll(listOf("tomatoes", "tomato", "minced beef")))
        assertTrue("unknown" !in groups.flatten())
    }

    private fun recipe(id: String, vararg ingredients: String) = Recipe(
        id, id, null, null, null, ingredients.map { RecipeIngredient(it, null) }
    )
}
