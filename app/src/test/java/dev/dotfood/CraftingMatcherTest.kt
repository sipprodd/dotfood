package dev.dotfood

import dev.dotfood.data.Recipe
import dev.dotfood.data.rankedCraftingIds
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
        val products = listOf("rice", "salt")
        assertEquals(listOf("seasoned"), CraftingMatcher.visible(CraftingMatcher.match(dishes, products), 2, true)
            .map { it.recipe.id })
        assertTrue(CraftingMatcher.match(listOf(recipe("empty")), products).isEmpty())
    }

    @Test fun rankBySelectedCoverageBeforeMissingCount() {
        val dishes = listOf(
            recipe("less", "egg", "salt"), recipe("more", "egg", "onion", "salt"),
            recipe("complete", "egg"), recipe("two missing", "egg", "onion", "salt", "milk")
        )
        assertEquals(listOf("more", "two missing", "complete", "less"),
            CraftingMatcher.rank(CraftingMatcher.match(dishes, listOf("onion", "egg"))) {}.map { it.recipe.id })
    }

    @Test fun eachAdditionalProductNarrowsTheInitialResults() {
        val dishes = (1..12).map { recipe(it.toString(), "egg") } +
            listOf(recipe("pair", "egg", "milk"), recipe("three", "egg", "milk", "salt"))
        fun ids(vararg selected: String) = CraftingMatcher.visible(
            CraftingMatcher.match(dishes, selected.toList()), selected.size, false
        ).map { it.recipe.id }.toSet()
        assertEquals(14, ids("egg").size)
        assertEquals(setOf("pair", "three"), ids("egg", "milk"))
        assertEquals(setOf("three"), ids("egg", "milk", "salt"))
        assertTrue(ids("egg", "garlic").isEmpty())
        assertTrue(ids().isEmpty())
    }

    @Test fun multipleVarietiesCountOnceAndMissingSuppliesDoNotHideMatches() {
        val dishes = listOf(recipe("both", " Spaghetti ", "BACON", "Egg", "Salt", "Pepper", "Water"),
            recipe("one", "Penne", "Spaghetti"))
        val results = CraftingMatcher.visible(CraftingMatcher.match(dishes, listOf("pasta", "bacon")), 2, false)
        assertEquals(listOf("both"), results.map { it.recipe.id })
        assertEquals(2, results.single().selectedMatches)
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
        assertTrue(CraftingProductCatalog.candidateTerms("mince").contains("minced beef"))
        assertTrue(CraftingProductCatalog.candidateTerms("tomato").containsAll(listOf("tomatoes", "tomato")))
        assertTrue(CraftingProductCatalog.candidateTerms("unknown").isEmpty())
    }

    @Test fun lookupBudgetPrioritizesSharedIdsRegardlessOfSelectionOrder() {
        val pasta = listOf("pasta", "spaghetti")
        val bacon = listOf("bacon")
        val egg = listOf("egg")
        val common = (1..45).map { "meal-$it" }
        val responses = mapOf("pasta" to common, "spaghetti" to common + "shared",
            "bacon" to listOf("shared", "pair"), "egg" to listOf("shared", "pair"))
        val groups = listOf(pasta, bacon, egg)
        val ids = rankedCraftingIds(groups, responses)
        assertEquals(listOf("shared", "pair"), ids.take(2))
        assertEquals(ids.take(40), rankedCraftingIds(groups.reversed(), responses).take(40))
        assertEquals(ids.distinct(), ids)
    }

    private fun recipe(id: String, vararg ingredients: String) = Recipe(
        id, id, null, null, null, ingredients.map { RecipeIngredient(it, null) }
    )
}
