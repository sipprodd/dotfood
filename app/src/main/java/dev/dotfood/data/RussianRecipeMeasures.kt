package dev.dotfood.data

// Localize unit labels without converting quantities or guessing uncommon measures.
internal fun russianRecipeMeasure(measure: String): String = units.replace(measure) {
    when (it.value.lowercase().trimEnd('.')) {
        "teaspoon", "teaspoons", "tsp" -> "ч. л."
        "tablespoon", "tablespoons", "tbsp", "tbs" -> "ст. л."
        "cup", "cups" -> "чаш."
        "milliliter", "milliliters", "millilitre", "millilitres", "ml" -> "мл"
        "liter", "liters", "litre", "litres", "l" -> "л"
        "gram", "grams", "g", "gr" -> "г"
        "kilogram", "kilograms", "kg" -> "кг"
        "ounce", "ounces", "oz" -> "унц."
        "pound", "pounds", "lb", "lbs" -> "фунт."
        "fluid ounce", "fluid ounces", "fl oz" -> "жидк. унц."
        "to taste" -> "по вкусу"
        "pinch", "a pinch" -> "щепотка"
        else -> it.value
    }
}

private val units = Regex(
    """(?<!\p{L})(?:fluid ounces?|fl oz|teaspoons?|tablespoons?|tsp|tbsp|tbs|cups?|""" +
        """millilit(?:er|re)s?|lit(?:er|re)s?|kilograms?|grams?|ml|kg|gr|g|l|ounces?|oz|""" +
        """pounds?|lbs?|to taste|a pinch|pinch)\.?(?!\p{L})""",
    RegexOption.IGNORE_CASE
)
