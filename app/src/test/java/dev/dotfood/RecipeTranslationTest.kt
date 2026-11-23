package dev.dotfood

import dev.dotfood.data.AllergenStatus
import dev.dotfood.data.CookingInstruction
import dev.dotfood.data.ExcludedAllergen
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeIngredient
import dev.dotfood.data.RecipeTranslationCache
import dev.dotfood.data.RecipeTranslationEngine
import dev.dotfood.data.RecipeTranslationRepository
import dev.dotfood.data.TranslationModelMissing
import dev.dotfood.data.TranslationNetworkUnavailable
import dev.dotfood.data.matchesAllergenExclusions
import dev.dotfood.data.russianRecipeMeasure
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeTranslationTest {
    @Test
    fun offerRequiresRussianLocaleAndMissingModel() {
        val preference = TranslationPreference()
        assertTrue(preference.shouldOffer(now, true, TranslationModelState.Missing))
        assertFalse(preference.shouldOffer(now, false, TranslationModelState.Missing))
        assertFalse(preference.shouldOffer(now, true, TranslationModelState.Ready))
        assertFalse(preference.shouldOffer(now, true, TranslationModelState.Checking))
    }

    @Test
    fun firstRefusalWaitsForBothThresholdsAndSecondRefusalStopsOffers() {
        val declined = TranslationPreference().offerShown(now - week).offerDeclined(now)
        val fourOpened = (1..4).fold(declined) { preference, _ -> preference.openedRecipe() }
        val fiveOpened = fourOpened.openedRecipe()
        assertFalse(fourOpened.shouldOffer(now + week, true, TranslationModelState.Missing))
        assertFalse(fiveOpened.shouldOffer(now + week - 1, true, TranslationModelState.Missing))
        assertTrue(fiveOpened.shouldOffer(now + week, true, TranslationModelState.Missing))

        val secondRefusal = fiveOpened.offerShown(now + week)
        assertFalse(secondRefusal.shouldOffer(now + 10 * week, true, TranslationModelState.Missing))
        assertTrue(RecipeLanguageChoice.Russian.wantsTranslation("ru", secondRefusal.enabled))
    }

    @Test
    fun actionsChooseRecipeContentIndependentlyOfInterfaceLanguage() {
        assertTrue(RecipeLanguageChoice.Default.wantsTranslation("ru", true))
        assertFalse(RecipeLanguageChoice.Default.wantsTranslation("ru", false))
        assertFalse(RecipeLanguageChoice.Default.wantsTranslation("en", true))
        assertFalse(RecipeLanguageChoice.Default.wantsTranslation("sah", true))
        assertFalse(RecipeLanguageChoice.Original.wantsTranslation("ru", true))
        assertTrue(RecipeLanguageChoice.Russian.wantsTranslation("en", false))
    }

    @Test
    fun manualDownloadAfterRefusalsRequiresConnectionThenWorksWithoutIt() = runBlocking {
        val declined = TranslationPreference().offerShown(now).offerShown(now + week)
        val engine = Engine()
        val repository = RecipeTranslationRepository(engine, Cache())

        assertFalse(declined.shouldOffer(now + 2 * week, true, TranslationModelState.Missing))
        assertFalse(repository.modelAvailable())
        assertTrue(runCatching { repository.translate(recipe) }.exceptionOrNull() is TranslationModelMissing)
        assertTrue(runCatching { repository.downloadModel { false } }
            .exceptionOrNull() is TranslationNetworkUnavailable)
        assertEquals(0, engine.downloads)

        repository.downloadModel { true }
        assertTrue(repository.modelAvailable())
        repository.downloadModel { false }
        assertEquals(1, engine.downloads)
        assertEquals("ru:Soup", repository.translate(recipe).title)
    }

    @Test
    fun concurrentRequestsShareCachedResultAndChangedTextInvalidatesIt() = runBlocking {
        val cache = Cache()
        val engine = Engine(installed = true)
        val repository = RecipeTranslationRepository(engine, cache) { if (it == "milk") "Молоко" else null }

        val first = async { repository.translate(recipe) }
        val second = async { repository.translate(recipe) }
        val translated = first.await()
        assertEquals(translated, second.await())
        assertEquals(listOf("Молоко"), translated.ingredients)
        assertEquals(listOf("ru:Stir"), translated.instructions)
        assertEquals(1, engine.sessions)
        assertEquals(setOf("ru"), cache.languages)

        val restarted = RecipeTranslationRepository(Engine(), cache)
        assertEquals(translated, restarted.translate(recipe))
        assertEquals("ru:New soup", repository.translate(recipe.copy(name = "New soup")).title)
        assertEquals(2, engine.sessions)
    }

    @Test
    fun visibleTitlesShareWorkAndUseSeparateCacheWithoutChangingRecipes() = runBlocking {
        val cache = Cache()
        val engine = Engine(installed = true)
        val repository = RecipeTranslationRepository(engine, cache)
        val snapshot = Json.encodeToString(recipe)

        val first = async { repository.translateTitle(recipe.name) }
        val second = async { repository.translateTitle(recipe.name) }
        assertEquals("ru:Soup", first.await())
        assertEquals(first.await(), second.await())
        assertEquals(1, engine.sessions)
        assertEquals(setOf("ru-title"), cache.languages)
        assertEquals("Soup", recipe.name)
        assertEquals(snapshot, Json.encodeToString(recipe))

        val restarted = RecipeTranslationRepository(Engine(), cache)
        assertEquals("ru:Soup", restarted.translateTitle("Soup"))
        assertEquals("ru:New soup", repository.translateTitle("New soup"))
        assertEquals(2, engine.sessions)

        repository.translate(recipe)
        assertEquals(setOf("ru-title", "ru"), cache.languages)
    }

    @Test
    fun visibleTitleNeverDownloadsMissingModel() = runBlocking {
        val engine = Engine()
        val repository = RecipeTranslationRepository(engine, Cache())
        assertTrue(runCatching { repository.translateTitle("Soup") }
            .exceptionOrNull() is TranslationModelMissing)
        assertEquals(0, engine.downloads)
    }

    @Test
    fun translatingCannotChangeFavoriteSnapshotCraftingOrAllergenInputs() = runBlocking {
        val before = Json.encodeToString(recipe)
        val repository = RecipeTranslationRepository(Engine(installed = true), Cache()) { "Молоко" }
        repository.translate(recipe)
        assertEquals(recipe, Json.decodeFromString<Recipe>(before))
        assertEquals(before, Json.encodeToString(recipe))
        assertEquals(IngredientFit.Reliable, CraftingProductCatalog.fit(recipe.ingredients.single().name, setOf("milk")))
        assertEquals(AllergenStatus.Detected, ExcludedAllergen.Milk.statusIn(recipe))
        assertFalse(recipe.matchesAllergenExclusions(setOf(ExcludedAllergen.Milk)))
    }

    @Test
    fun localizesMeasurementsWithoutChangingQuantityOrGuessingUnits() {
        assertEquals("1½ ст. л.", russianRecipeMeasure("1½ tbsp."))
        assertEquals("250мл", russianRecipeMeasure("250ml"))
        assertEquals("2–3 жидк. унц.", russianRecipeMeasure("2–3 fl oz"))
        assertEquals("по вкусу", russianRecipeMeasure("to taste"))
        assertEquals("1 clove", russianRecipeMeasure("1 clove"))
    }

    private class Engine(var installed: Boolean = false) : RecipeTranslationEngine {
        var downloads = 0
        var sessions = 0

        override suspend fun modelAvailable() = installed

        override suspend fun downloadModel() {
            downloads++
            installed = true
        }

        override suspend fun <T> withTranslator(block: suspend (suspend (String) -> String) -> T): T {
            sessions++
            return block { "ru:$it" }
        }
    }

    private class Cache : RecipeTranslationCache {
        val languages = mutableSetOf<String>()
        private val payloads = mutableMapOf<Pair<String, String>, Pair<String, String>>()

        override suspend fun read(id: String, language: String, version: String): String? =
            payloads[id to language]?.takeIf { it.first == version }?.second

        override suspend fun write(id: String, language: String, version: String, payload: String) {
            languages += language
            payloads[id to language] = version to payload
        }
    }

    private val now = 1_800_000_000_000L
    private val week = 7 * 24 * 60 * 60 * 1000L
    private val recipe = Recipe(
        "themealdb:12", "Soup", null, null, null,
        ingredients = listOf(RecipeIngredient("milk", "250 ml")),
        instructions = listOf(CookingInstruction.Step(1, "Stir")),
        ingredientsChecked = true
    )
}
