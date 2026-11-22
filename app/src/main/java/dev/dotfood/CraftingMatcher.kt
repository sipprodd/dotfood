package dev.dotfood

import dev.dotfood.data.Recipe
import java.util.Locale

internal data class CraftingMatch(
    val recipe: Recipe,
    val matched: Int,
    val missing: List<String>,
    val conditional: List<String>
) {
    val total get() = matched + missing.size
}

internal object CraftingMatcher {
    fun match(recipes: List<Recipe>, products: Collection<String>): List<CraftingMatch> {
        val available = products.filter { it in CraftingProductCatalog.byId }.toSet()
        if (available.isEmpty()) return emptyList()
        return recipes.distinctBy(Recipe::id).mapNotNull { recipe ->
            val required = recipe.ingredients.map { it.name }.filter { normalizeProduct(it).isNotEmpty() }
                .distinctBy(CraftingProductCatalog::requirementKey)
            val fits = required.associateWith { CraftingProductCatalog.fit(it, available) }
            val missing = fits.filterValues { it != IngredientFit.Reliable }.keys.toList()
            val conditional = fits.filterValues { it == IngredientFit.Conditional }.keys.toList()
            val matched = required.size - missing.size
            if (matched == 0 && conditional.isEmpty()) null else CraftingMatch(recipe, matched, missing, conditional)
        }.sortedWith(
            compareBy<CraftingMatch> { it.missing.size }
                .thenByDescending { it.matched.toDouble() / it.total }
                .thenBy { it.recipe.name.lowercase(Locale.ROOT) }
                .thenBy { it.recipe.id }
        )
    }

    fun visible(matches: List<CraftingMatch>, uniqueProducts: Int, onlyComplete: Boolean): List<CraftingMatch> =
        when {
            onlyComplete -> matches.filter { it.missing.isEmpty() }
            uniqueProducts == 1 -> matches.take(8)
            else -> matches.filter { it.matched + it.conditional.size >= it.missing.size }
        }
}
