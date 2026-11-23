package dev.dotfood.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.MessageDigest

internal const val TRANSLATION_LANGUAGE = "ru"

@Serializable
internal data class RecipeTranslation(
    val title: String,
    val ingredients: List<String>,
    val instructions: List<String>
)

internal interface RecipeTranslationEngine {
    suspend fun modelAvailable(): Boolean
    suspend fun downloadModel()
    suspend fun <T> withTranslator(block: suspend (suspend (String) -> String) -> T): T
}

internal interface RecipeTranslationCache {
    suspend fun read(id: String, language: String, version: String): String?
    suspend fun write(id: String, language: String, version: String, payload: String)
}

internal class TranslationModelMissing : Exception()
internal class TranslationNetworkUnavailable : Exception()

internal class RecipeTranslationRepository(
    private val engine: RecipeTranslationEngine,
    private val cache: RecipeTranslationCache,
    private val catalogName: (String) -> String? = { null }
) {
    private val lock = Mutex()

    suspend fun modelAvailable() = withContext(Dispatchers.IO) { engine.modelAvailable() }

    suspend fun downloadModel(hasInternet: () -> Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!engine.modelAvailable()) {
                if (!hasInternet()) throw TranslationNetworkUnavailable()
                engine.downloadModel()
            }
        }
    }

    suspend fun translate(recipe: Recipe): RecipeTranslation = withContext(Dispatchers.IO) {
        lock.withLock {
            val input = RecipeTranslation(recipe.name, recipe.ingredients.map { it.name },
                recipe.instructions.map { it.text })
            val source = Json.encodeToString(input)
            val version = "$TRANSLATION_FORMAT:${MessageDigest.getInstance("SHA-256")
                .digest(source.encodeToByteArray()).joinToString("") { "%02x".format(it) }}"
            val cached = cache.read(recipe.id, TRANSLATION_LANGUAGE, version)?.let(::decode)
            if (cached != null && cached.ingredients.size == input.ingredients.size &&
                cached.instructions.size == input.instructions.size) return@withLock cached

            if (!engine.modelAvailable()) throw TranslationModelMissing()
            val translated = engine.withTranslator { translate ->
                val names = mutableMapOf<String, String>()
                RecipeTranslation(
                    title = translate(input.title),
                    ingredients = input.ingredients.map { name ->
                        names[name] ?: (catalogName(name) ?: translate(name)).also { names[name] = it }
                    },
                    instructions = input.instructions.map { translate(it) }
                )
            }
            cache.write(recipe.id, TRANSLATION_LANGUAGE, version, Json.encodeToString(translated))
            translated
        }
    }

    suspend fun translateTitle(title: String): String = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext title
        lock.withLock {
            // The title key is content based: equal titles share work and survive restarts.
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(title.encodeToByteArray()).joinToString("") { "%02x".format(it) }
            val id = "title:$hash"
            val version = "$TITLE_FORMAT:$hash"
            cache.read(id, TITLE_LANGUAGE, version)?.let { payload ->
                try { return@withLock Json.decodeFromString<String>(payload) }
                catch (_: SerializationException) { /* Rebuild only this cache entry. */ }
            }
            if (!engine.modelAvailable()) throw TranslationModelMissing()
            val translated = engine.withTranslator { translate -> translate(title) }
            cache.write(id, TITLE_LANGUAGE, version, Json.encodeToString(translated))
            translated
        }
    }

    private fun decode(payload: String): RecipeTranslation? = try {
        Json.decodeFromString<RecipeTranslation>(payload)
    } catch (_: SerializationException) {
        null
    }

    private companion object {
        // Increment when the translation pipeline changes.
        const val TRANSLATION_FORMAT = 1
        const val TITLE_FORMAT = 1
        const val TITLE_LANGUAGE = "ru-title"
    }
}
