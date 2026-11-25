package dev.dotfood

import java.util.Locale

internal enum class ProductCategory(val label: Int) {
    Vegetables(R.string.craft_category_vegetables),
    Meat(R.string.craft_category_meat),
    Dairy(R.string.craft_category_dairy),
    Grains(R.string.craft_category_grains),
    Legumes(R.string.craft_category_legumes),
    Fruit(R.string.craft_category_fruit),
    Other(R.string.craft_category_other)
}

internal data class CraftingProduct(
    val id: String,
    val category: ProductCategory,
    val emoji: String,
    val label: Int,
    val reliable: List<String>,
    val conditional: List<String>,
    val synonyms: List<String>
) {
    fun matchesQuery(query: String, vararg displayNames: String): Boolean {
        val term = normalizeProduct(query)
        return (displayNames.toList() + synonyms + reliable + conditional).any {
            normalizeProduct(it).contains(term)
        }
    }
}

internal enum class IngredientFit { Reliable, Conditional, Unavailable }

private val spaces = Regex("""[\s_]+""")

internal fun normalizeProduct(value: String): String =
    spaces.replace(value, " ").trim().lowercase(Locale.ROOT).replace('ё', 'е').replace('’', '\'')

internal object CraftingProductCatalog {
    val products = listOf(
        product("potato", ProductCategory.Vegetables, "🥔", R.string.craft_item_potato,
            "potatoes|potato", variants = "baby potatoes|new potatoes", synonyms = "картошка"),
        product("tomato", ProductCategory.Vegetables, "🍅", R.string.craft_item_tomato,
            "tomatoes|tomato", variants = "cherry tomatoes|plum tomatoes", synonyms = "томат|томаты|помидор"),
        product("cucumber", ProductCategory.Vegetables, "🥒", R.string.craft_item_cucumber,
            "cucumber|cucumbers", synonyms = "огурец"),
        product("carrot", ProductCategory.Vegetables, "🥕", R.string.craft_item_carrot,
            "carrots|carrot", synonyms = "морковка"),
        product("onion", ProductCategory.Vegetables, "🧅", R.string.craft_item_onion,
            "onion|onions", variants = "red onion|white onion|shallots", synonyms = "репчатый лук|луковица"),
        product("garlic", ProductCategory.Vegetables, "🧄", R.string.craft_item_garlic,
            "garlic|garlic clove|garlic cloves", variants = "garlic paste|minced garlic", synonyms = "зубчик чеснока"),
        product("bell_pepper", ProductCategory.Vegetables, "🫑", R.string.craft_item_bell_pepper,
            "bell pepper|bell peppers|sweet pepper|capsicum", variants = "red pepper|green pepper|yellow pepper", synonyms = "болгарский перец|сладкий перец"),
        product("chili", ProductCategory.Vegetables, "🌶️", R.string.craft_item_chili,
            "chili pepper|chilli pepper|chillies", variants = "red chilli|green chilli|jalapeno", synonyms = "чили"),
        product("cabbage", ProductCategory.Vegetables, "🥬", R.string.craft_item_cabbage,
            "cabbage|white cabbage", variants = "red cabbage|savoy cabbage", synonyms = "белокочанная капуста"),
        product("broccoli", ProductCategory.Vegetables, "🥦", R.string.craft_item_broccoli,
            "broccoli"),
        product("eggplant", ProductCategory.Vegetables, "🍆", R.string.craft_item_eggplant,
            "aubergine|eggplant|aubergines|eggplants", synonyms = "синенькие"),
        product("zucchini", ProductCategory.Vegetables, "🥒", R.string.craft_item_zucchini,
            "courgettes|zucchini|courgette", synonyms = "кабачки|цукини"),
        product("mushrooms", ProductCategory.Vegetables, "🍄", R.string.craft_item_mushrooms,
            "mushrooms|mushroom", variants = "button mushrooms|shiitake mushrooms|porcini", synonyms = "шампиньоны"),
        product("corn", ProductCategory.Vegetables, "🌽", R.string.craft_item_corn,
            "sweetcorn|corn|sweet corn", variants = "baby corn", synonyms = "кукурузные зёрна"),
        product("spinach", ProductCategory.Vegetables, "🥬", R.string.craft_item_spinach,
            "spinach|spinach leaves", variants = "baby spinach"),
        product("lettuce", ProductCategory.Vegetables, "🥬", R.string.craft_item_lettuce,
            "lettuce|lettuce leaves", variants = "romaine lettuce|iceberg lettuce", synonyms = "листовой салат|латук"),
        product("chicken", ProductCategory.Meat, "🍗", R.string.craft_item_chicken,
            "chicken", variants = "chicken breast|chicken thighs|whole chicken|chicken breasts|chicken legs", synonyms = "куриная грудка|курятина"),
        product("beef", ProductCategory.Meat, "🥩", R.string.craft_item_beef,
            "beef", variants = "beef fillet|beef brisket|beef steak", synonyms = "говяжье мясо"),
        product("pork", ProductCategory.Meat, "🥓", R.string.craft_item_pork,
            "pork", variants = "pork chops|pork loin|pork belly", synonyms = "свиное мясо"),
        product("lamb", ProductCategory.Meat, "🍖", R.string.craft_item_lamb,
            "lamb", variants = "lamb shoulder|lamb leg|lamb chops", synonyms = "ягнятина"),
        product("turkey", ProductCategory.Meat, "🦃", R.string.craft_item_turkey,
            "turkey", variants = "turkey breast", synonyms = "индюшатина"),
        product("bacon", ProductCategory.Meat, "🥓", R.string.craft_item_bacon,
            "bacon", variants = "streaky bacon|smoked bacon"),
        product("mince", ProductCategory.Meat, "🥩", R.string.craft_item_mince,
            "minced meat|ground meat", variants = "minced beef|minced pork|beef mince|pork mince|ground beef|ground pork", synonyms = "мясной фарш|говяжий фарш|свиной фарш"),
        product("sausage", ProductCategory.Meat, "🌭", R.string.craft_item_sausage,
            "sausage|sausages", variants = "pork sausages|chorizo|kielbasa", synonyms = "сосиска|сосиски"),
        product("fish", ProductCategory.Meat, "🐟", R.string.craft_item_fish,
            "fish", variants = "fish fillets|cod|haddock|salmon|tuna", synonyms = "рыбное филе"),
        product("salmon", ProductCategory.Meat, "🐟", R.string.craft_item_salmon,
            "salmon", variants = "salmon fillet|smoked salmon", synonyms = "сёмга|семга"),
        product("tuna", ProductCategory.Meat, "🐟", R.string.craft_item_tuna,
            "tuna", variants = "tuna steak|canned tuna|tinned tuna"),
        product("shrimp", ProductCategory.Meat, "🦐", R.string.craft_item_shrimp,
            "shrimp|prawns|shrimps|prawn", variants = "king prawns", synonyms = "креветка"),
        product("squid", ProductCategory.Meat, "🦑", R.string.craft_item_squid,
            "squid|calamari", synonyms = "кальмар"),
        product("crab", ProductCategory.Meat, "🦀", R.string.craft_item_crab,
            "crab|crab meat|crabmeat", synonyms = "крабовое мясо"),
        product("egg", ProductCategory.Dairy, "🥚", R.string.craft_item_egg,
            "eggs|egg|chicken egg|chicken eggs", variants = "egg yolks|egg whites|egg yolk|egg white", synonyms = "яйцо|куриное яйцо|куриные яйца"),
        product("milk", ProductCategory.Dairy, "🥛", R.string.craft_item_milk,
            "milk|cow's milk", variants = "whole milk|skimmed milk|semi-skimmed milk", synonyms = "коровье молоко"),
        product("cheese", ProductCategory.Dairy, "🧀", R.string.craft_item_cheese,
            "cheese", variants = "cheddar cheese|mozzarella|parmesan|cheddar|parmesan cheese|feta|feta cheese", synonyms = "чеддер|моцарелла|пармезан"),
        product("butter", ProductCategory.Dairy, "🧈", R.string.craft_item_butter,
            "butter", variants = "unsalted butter|salted butter", synonyms = "масло сливочное"),
        product("sour_cream", ProductCategory.Dairy, "🥣", R.string.craft_item_sour_cream,
            "sour cream|soured cream"),
        product("cream", ProductCategory.Dairy, "🥛", R.string.craft_item_cream,
            "cream", variants = "double cream|heavy cream|single cream|whipping cream"),
        product("cottage_cheese", ProductCategory.Dairy, "🥣", R.string.craft_item_cottage_cheese,
            "cottage cheese", variants = "curd cheese|quark"),
        product("yogurt", ProductCategory.Dairy, "🥛", R.string.craft_item_yogurt,
            "yogurt|yoghurt|plain yogurt|plain yoghurt", variants = "greek yogurt|greek yoghurt", synonyms = "натуральный йогурт"),
        product("kefir", ProductCategory.Dairy, "🥛", R.string.craft_item_kefir,
            "kefir"),
        product("flour", ProductCategory.Grains, "🌾", R.string.craft_item_flour,
            "flour|wheat flour", variants = "plain flour|self-raising flour|all purpose flour|all-purpose flour|self raising flour", synonyms = "пшеничная мука|самоподнимающаяся мука"),
        product("rice", ProductCategory.Grains, "🍚", R.string.craft_item_rice,
            "rice", variants = "basmati rice|jasmine rice|brown rice|white rice"),
        product("pasta", ProductCategory.Grains, "🍝", R.string.craft_item_pasta,
            "pasta", variants = "spaghetti|penne rigate|penne|macaroni|linguine", synonyms = "спагетти|паста|рожки|перья"),
        product("buckwheat", ProductCategory.Grains, "🥣", R.string.craft_item_buckwheat,
            "buckwheat|buckwheat groats", synonyms = "гречневая крупа"),
        product("oats", ProductCategory.Grains, "🥣", R.string.craft_item_oats,
            "oats|rolled oats|oat flakes", variants = "porridge oats|quick oats", synonyms = "овсяные хлопья|геркулес"),
        product("semolina", ProductCategory.Grains, "🌾", R.string.craft_item_semolina,
            "semolina", synonyms = "манная крупа"),
        product("bulgur", ProductCategory.Grains, "🥣", R.string.craft_item_bulgur,
            "bulgur|bulgur wheat"),
        product("couscous", ProductCategory.Grains, "🌾", R.string.craft_item_couscous,
            "couscous", variants = "pearl couscous", synonyms = "кус-кус"),
        product("bread", ProductCategory.Grains, "🍞", R.string.craft_item_bread,
            "bread", variants = "white bread|wholemeal bread|sourdough bread", synonyms = "батон"),
        product("lavash", ProductCategory.Grains, "🫓", R.string.craft_item_lavash,
            "lavash|lavash bread"),
        product("dough", ProductCategory.Grains, "🥟", R.string.craft_item_dough,
            "dough", variants = "pizza dough|puff pastry|shortcrust pastry", synonyms = "слоёное тесто|песочное тесто"),
        product("noodles", ProductCategory.Grains, "🍜", R.string.craft_item_noodles,
            "noodles", variants = "egg noodles|rice noodles|udon noodles|ramen noodles", synonyms = "удон|рисовая лапша"),
        product("beans", ProductCategory.Legumes, "🫘", R.string.craft_item_beans,
            "beans", variants = "kidney beans|black beans|white beans|cannellini beans", synonyms = "бобы"),
        product("peas", ProductCategory.Legumes, "🫘", R.string.craft_item_peas,
            "peas|green peas", variants = "split peas|frozen peas", synonyms = "горошек"),
        product("lentils", ProductCategory.Legumes, "🫘", R.string.craft_item_lentils,
            "lentils|lentil", variants = "red lentils|green lentils|brown lentils"),
        product("chickpeas", ProductCategory.Legumes, "🫘", R.string.craft_item_chickpeas,
            "chickpeas|garbanzo beans|chick peas", variants = "canned chickpeas", synonyms = "турецкий горох"),
        product("soybeans", ProductCategory.Legumes, "🫘", R.string.craft_item_soybeans,
            "soybeans|soya beans|soy beans", synonyms = "соевые бобы"),
        product("peanuts", ProductCategory.Legumes, "🥜", R.string.craft_item_peanuts,
            "peanuts|peanut", variants = "roasted peanuts", synonyms = "земляной орех"),
        product("nuts", ProductCategory.Legumes, "🌰", R.string.craft_item_nuts,
            "nuts|mixed nuts", variants = "almonds|walnuts|cashews|hazelnuts|pistachios", synonyms = "миндаль|грецкие орехи|кешью"),
        product("apple", ProductCategory.Fruit, "🍎", R.string.craft_item_apple,
            "apples|apple", variants = "cooking apples|granny smith apples", synonyms = "яблоко"),
        product("banana", ProductCategory.Fruit, "🍌", R.string.craft_item_banana,
            "bananas|banana", synonyms = "банан"),
        product("lemon", ProductCategory.Fruit, "🍋", R.string.craft_item_lemon,
            "lemon|lemons", variants = "lemon juice|lemon zest", synonyms = "лимоны"),
        product("orange", ProductCategory.Fruit, "🍊", R.string.craft_item_orange,
            "orange|oranges", variants = "orange juice|orange zest", synonyms = "апельсины"),
        product("berries", ProductCategory.Fruit, "🍓", R.string.craft_item_berries,
            "berries|mixed berries", variants = "strawberries|blueberries|raspberries|blackberries", synonyms = "клубника|голубика|малина"),
        product("pineapple", ProductCategory.Fruit, "🍍", R.string.craft_item_pineapple,
            "pineapple", variants = "canned pineapple", synonyms = "ананасы"),
        product("avocado", ProductCategory.Fruit, "🥑", R.string.craft_item_avocado,
            "avocado|avocados"),
        product("salt", ProductCategory.Other, "🧂", R.string.craft_item_salt,
            "salt|table salt", variants = "sea salt|kosher salt", synonyms = "поваренная соль"),
        product("sugar", ProductCategory.Other, "🍬", R.string.craft_item_sugar,
            "sugar|white sugar|granulated sugar", variants = "caster sugar|brown sugar|icing sugar", synonyms = "сахарный песок"),
        product("honey", ProductCategory.Other, "🍯", R.string.craft_item_honey,
            "honey", synonyms = "мед"),
        product("oil", ProductCategory.Other, "🫒", R.string.craft_item_oil,
            "vegetable oil|neutral oil", variants = "olive oil|sunflower oil|rapeseed oil|canola oil", synonyms = "подсолнечное масло|оливковое масло"),
        product("tomato_paste", ProductCategory.Other, "🫙", R.string.craft_item_tomato_paste,
            "tomato paste", variants = "tomato purée|tomato puree", synonyms = "паста из томатов"),
        product("mayonnaise", ProductCategory.Other, "🫙", R.string.craft_item_mayonnaise,
            "mayonnaise|mayo"),
        product("soy_sauce", ProductCategory.Other, "🥫", R.string.craft_item_soy_sauce,
            "soy sauce|soya sauce", variants = "light soy sauce|dark soy sauce|tamari", synonyms = "соус соевый"),
    )
    val byId = products.associateBy(CraftingProduct::id)
    private val reliableIds = products.flatMap { product ->
        product.reliable.map { it to product.id }
    }.toMap()
    private val conditionalIds = products.flatMap { product ->
        product.conditional.map { it to product.id }
    }.groupBy({ it.first }, { it.second })

    fun matchingProducts(ingredient: String, selected: Set<String>): List<String> {
        val key = normalizeProduct(ingredient)
        val exact = reliableIds[key]?.takeIf { it in selected }
        return if (exact != null) listOf(exact) else conditionalIds[key].orEmpty().filter { it in selected }
    }

    fun fit(ingredient: String, selected: Set<String>): IngredientFit {
        val key = normalizeProduct(ingredient)
        return when {
            reliableIds[key]?.let { it in selected } == true -> IngredientFit.Reliable
            conditionalIds[key].orEmpty().any { it in selected } -> IngredientFit.Conditional
            else -> IngredientFit.Unavailable
        }
    }

    fun reliableProduct(ingredient: String): CraftingProduct? =
        reliableIds[normalizeProduct(ingredient)]?.let { byId[it] }

    fun requirementKey(ingredient: String): String =
        reliableIds[normalizeProduct(ingredient)]?.let { "product:$it" } ?: normalizeProduct(ingredient)

    fun candidateTerms(selection: Set<String>): List<List<String>> = selection.sorted().mapNotNull { id ->
        byId[id]?.let { it.reliable.take(2) + it.conditional.take(2) }
    }

    private fun product(
        id: String, category: ProductCategory, emoji: String, label: Int, exact: String,
        variants: String = "", synonyms: String = ""
    ) = CraftingProduct(id, category, emoji, label, terms(exact), terms(variants), terms(synonyms))

    private fun terms(value: String) = value.split('|').filter(String::isNotEmpty).map(::normalizeProduct)
}
