package dev.dotfood.data

import java.util.Locale

internal enum class AllergenStatus { Detected, NotDetected, Unknown }

internal enum class ExcludedAllergen(vararg ingredientNames: String) {
    Milk("milk", "butter", "buttermilk", "cheese", "cream", "yogurt", "yoghurt", "ghee",
        "whey", "casein", "caseinate", "curds", "kefir", "paneer", "mozzarella", "parmesan",
        "feta", "ricotta", "mascarpone", "cheddar", "crème fraîche"),
    Eggs("egg", "eggs", "albumen", "ovalbumin", "mayonnaise", "meringue"),
    Fish("fish", "salmon", "tuna", "cod", "anchovy", "anchovies", "sardine", "sardines",
        "mackerel", "trout", "haddock", "halibut", "pollock", "tilapia", "herring", "dashi",
        "worcestershire sauce"),
    Crustaceans("shrimp", "shrimps", "prawn", "prawns", "crab", "crabmeat", "lobster", "lobsters",
        "crayfish", "crawfish", "langoustine", "langoustines", "krill"),
    Molluscs("mussel", "mussels", "clam", "clams", "oyster", "oysters", "squid", "calamari",
        "scallop", "scallops", "octopus", "cuttlefish", "cockles", "abalone", "escargot"),
    Peanuts("peanut", "peanuts", "groundnut", "groundnuts", "arachis"),
    TreeNuts("almond", "almonds", "walnut", "walnuts", "cashew", "cashews", "hazelnut", "hazelnuts",
        "pecan", "pecans", "pistachio", "pistachios", "macadamia", "brazil nut", "brazil nuts",
        "pine nut", "pine nuts", "pignoli", "marzipan", "mixed nuts"),
    Soy("soy", "soya", "soybean", "soybeans", "edamame", "tofu", "tempeh", "miso", "tamari"),
    Wheat("wheat", "durum", "semolina", "spelt", "farro", "einkorn", "emmer", "bulgur",
        "couscous", "seitan", "plain flour", "all purpose flour", "self raising flour",
        "self rising flour", "bread flour", "strong flour", "breadcrumbs", "bread crumbs", "panko"),
    Sesame("sesame", "tahini", "tahina", "benne", "gingelly");

    private val aliases = ingredientNames.map { " ${it.normalized()} " }

    fun statusIn(recipe: Recipe): AllergenStatus = when {
        recipe.ingredients.any { ingredient ->
            val name = " ${ingredient.name.normalized()} "
            val candidate = if (this == Milk) nonDairyNames.replace(name, " ") else name
            (this == Wheat && candidate == " flour ") || aliases.any { it in candidate }
        } -> AllergenStatus.Detected
        recipe.ingredientsChecked && recipe.ingredients.any { it.name.isNotBlank() } ->
            AllergenStatus.NotDetected
        else -> AllergenStatus.Unknown
    }
}

internal fun Recipe.matchesAllergenExclusions(exclusions: Set<ExcludedAllergen>): Boolean =
    exclusions.all { it.statusIn(this) == AllergenStatus.NotDetected }

private val ingredientSeparators = Regex("[^\\p{L}\\p{N}]+")
private val nonDairyNames = Regex(
    """(?<= )(?:peanut butter|(?:cocoa|almond|cashew) butter|cream of tartar|""" +
        """(?:coconut|oat|rice|soy|soya|almond|cashew) (?:milk|cream))(?= )"""
)

private fun String.normalized() = lowercase(Locale.ROOT).replace(ingredientSeparators, " ").trim()
