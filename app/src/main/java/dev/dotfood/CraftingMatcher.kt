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
        recipes: List<Recipe>,
        products: Collection<String>,
        checkCancelled: () -> Unit = {}
    ): List<CraftingMatch> {
        val available = products.filter { it in CraftingProductCatalog.byId }.toSet()
        if (available.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        return recipes.mapNotNull { recipe ->
            checkCancelled()
            if (!seen.add(recipe.id)) return@mapNotNull null
            val required = recipe.ingredients.map { it.name }.filter { normalizeProduct(it).isNotEmpty() }
                .distinctBy(CraftingProductCatalog::requirementKey)
            val fits = required.associateWith { CraftingProductCatalog.fit(it, available) }
            val missing = fits.filterValues { it != IngredientFit.Reliable }.keys.toList()
            val conditional = fits.filterValues { it == IngredientFit.Conditional }.keys.toList()
            val matched = required.size - missing.size
            if (matched == 0 && conditional.isEmpty()) return@mapNotNull null
            // Several varieties can refer to the same selected product.
            val selectedMatches = required.flatMap { CraftingProductCatalog.matchingProducts(it, available) }.toSet().size
            CraftingMatch(recipe, selectedMatches, matched, missing, conditional)
        }.sortedWith { first, second ->
            checkCancelled()
            order.compare(first, second)
        }
    }

    fun merge(saved: List<CraftingMatch>, remote: List<CraftingMatch>, checkCancelled: () -> Unit): List<CraftingMatch> {
        val seen = HashSet<String>()
        return (saved + remote).filter {
            checkCancelled()
            seen.add(it.recipe.id)
        }.let { rank(it, checkCancelled) }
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
