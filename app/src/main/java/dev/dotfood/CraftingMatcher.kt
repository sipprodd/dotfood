package dev.dotfood

import dev.dotfood.data.Recipe
import java.util.Locale

internal data class CraftingMatch(
    val recipe: Recipe,
    val selectedMatches: Int,
    val matched: Int,
    val missing: List<String>,
    val conditional: List<String>
) {
    val total get() = matched + missing.size
}

internal object CraftingMatcher {
    fun match(
        recipes: Collection<Recipe>,
        products: Collection<String>,
        checkCancelled: () -> Unit = {}
    ): List<CraftingMatch> {
        val selected = products.toSet()
        if (selected.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        return recipes.mapNotNull { recipe ->
            checkCancelled()
            if (seen.add(recipe.id)) matchRecipe(recipe, selected) else null
        }
    }

    fun matchRecipe(recipe: Recipe, selected: Set<String>): CraftingMatch? {
        val requirements = HashSet<String>()
        val matchedProducts = HashSet<String>()
        val missing = mutableListOf<String>()
        val conditional = mutableListOf<String>()
        var matched = 0
        for (ingredient in recipe.ingredients) {
            val name = ingredient.name
            val key = CraftingProductCatalog.requirementKey(name)
            if (key.isEmpty() || !requirements.add(key)) continue
            when (CraftingProductCatalog.fit(name, selected) { matchedProducts.add(it) }) {
                IngredientFit.Reliable -> matched++
                IngredientFit.Conditional -> {
                    conditional.add(name)
                    missing.add(name)
                }
                IngredientFit.Unavailable -> missing.add(name)
            }
        }
        if (matchedProducts.isEmpty()) return null
        return CraftingMatch(recipe, matchedProducts.size, matched, missing, conditional)
    }

    fun rank(matches: List<CraftingMatch>, checkCancelled: () -> Unit) =
        matches.sortedWith { first, second ->
            checkCancelled()
            order.compare(first, second)
        }

    private val order = compareByDescending<CraftingMatch> { it.selectedMatches }
        .thenBy { it.missing.size }
        .thenByDescending { it.matched.toDouble() / it.total }
        .thenBy { it.recipe.name.lowercase(Locale.ROOT) }
        .thenBy { it.recipe.id }

    fun visible(matches: List<CraftingMatch>, uniqueProducts: Int, onlyComplete: Boolean): List<CraftingMatch> =
        matches.filter { it.selectedMatches == uniqueProducts && (!onlyComplete || it.missing.isEmpty()) }
}
