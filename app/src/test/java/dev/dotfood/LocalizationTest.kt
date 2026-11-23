package dev.dotfood

import dev.dotfood.data.ExcludedAllergen
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocalizationTest {
    @Test
    fun translatedResourcesKeepTheSameKeysArgumentsAndFilterOptions() {
        val english = resources("values")
        for (locale in listOf("values-ru", "values-b+sah")) {
            val translated = resources(locale)
            assertEquals(locale, english.keys, translated.keys)
            for ((name, source) in english) {
                val translation = translated.getValue(name)
                assertEquals(name, source.tagName, translation.tagName)
                assertTrue(name, translation.textContent.isNotBlank())
                val expectedArguments = arguments(source.textContent)
                if (source.tagName == "plurals") {
                    val forms = translation.getElementsByTagName("item")
                    for (index in 0 until forms.length) {
                        assertEquals(name, expectedArguments, arguments(forms.item(index).textContent))
                    }
                } else {
                    assertEquals(name, expectedArguments, arguments(translation.textContent))
                }
                if (source.tagName == "string-array") {
                    assertEquals(name, source.getElementsByTagName("item").length,
                        translation.getElementsByTagName("item").length)
                }
            }
        }
        val optionCounts = FilterSection.entries.map { it.options.size }
        val arrayKeys = listOf("dish_options", "cuisine_options", "ingredient_options", "allergen_options")
        assertEquals(optionCounts, arrayKeys.map { english.getValue(it).getElementsByTagName("item").length })
    }

    @Test
    fun savedFiltersKeepStableKeysAcrossLanguageChanges() {
        val selection = mapOf(
            FilterSection.DishType to FilterSection.DishType.restoreOptions(listOf("Курица", "Chicken")),
            FilterSection.Cuisine to FilterSection.Cuisine.restoreOptions(listOf("Японская")),
            FilterSection.Ingredient to FilterSection.Ingredient.restoreOptions(listOf("Рис")),
            FilterSection.ExcludedAllergen to FilterSection.ExcludedAllergen.restoreOptions(listOf("Без кунжута"))
        )
        assertEquals(setOf("Chicken"), selection.recipeFilters().categories)
        assertEquals(setOf("Japanese"), selection.recipeFilters().cuisines)
        assertEquals(setOf("Rice"), selection.recipeFilters().ingredients)
        assertEquals(setOf(ExcludedAllergen.Sesame), selection.excludedAllergens())
    }

    @Test
    fun productSearchRecognizesTheDisplayedNameAndExistingAliases() {
        val tomato = CraftingProductCatalog.byId.getValue("tomato")
        assertTrue(tomato.matchesQuery("displayed name", "Displayed name", "Помидоры", "Tomatoes"))
        assertTrue(tomato.matchesQuery("томат", "Displayed name"))
    }

    private fun arguments(text: String): Set<String> =
        Regex("""%\d+\$[ds]""").findAll(text).map { it.value }.toSet()

    private fun resources(locale: String): Map<String, Element> {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val result = mutableMapOf<String, Element>()
        for (file in File("src/main/res", locale).listFiles().orEmpty().filter { it.extension == "xml" }) {
            val elements = builder.parse(file).documentElement.childNodes
            for (index in 0 until elements.length) {
                val element = elements.item(index) as? Element ?: continue
                if (element.tagName in listOf("string", "string-array", "plurals") &&
                    element.getAttribute("translatable") != "false"
                ) {
                    result[element.getAttribute("name")] = element
                }
            }
        }
        return result
    }
}
