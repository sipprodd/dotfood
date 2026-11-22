package dev.dotfood.data

import java.util.Locale

internal enum class ExcludedAllergen(val label: String, vararg val ingredientNames: String) {
    Milk("Без молока и молочных продуктов", "milk", "whole milk", "butter", "cheese", "cream", "yogurt", "yoghurt"),
    Eggs("Без яиц", "egg", "eggs", "egg yolk", "egg yolks", "egg white", "egg whites"),
    Fish("Без рыбы", "fish", "salmon", "tuna", "cod", "anchovies", "fish sauce"),
    Crustaceans("Без ракообразных", "shrimp", "prawns", "crab", "lobster"),
    Molluscs("Без моллюсков", "mussels", "clams", "oysters", "squid", "scallops"),
    Peanuts("Без арахиса", "peanuts", "peanut butter"),
    TreeNuts("Без древесных орехов", "almonds", "walnuts", "cashews", "hazelnuts", "pecans", "pistachios"),
    Soy("Без сои", "soy", "soybeans", "soy sauce", "tofu"),
    Wheat("Без пшеницы", "wheat", "wheat flour", "whole wheat flour"),
    Sesame("Без кунжута", "sesame", "sesame seeds", "sesame oil");

    fun occursIn(recipe: Recipe): Boolean = recipe.ingredients.any { ingredient ->
        ingredient.name.lowercase(Locale.ROOT) in ingredientNames
    }
}
