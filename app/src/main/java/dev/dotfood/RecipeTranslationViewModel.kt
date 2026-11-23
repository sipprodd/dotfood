package dev.dotfood

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.dotfood.data.Recipe
import dev.dotfood.data.RecipeTranslation
import dev.dotfood.data.TranslationNetworkUnavailable
import dev.dotfood.data.hasTranslationInternet
import dev.dotfood.data.recipeTranslationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

private val Context.translationPreferences by preferencesDataStore(
    name = "recipe_translation",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "recipe_translation")) }
)
private val offersShownKey = intPreferencesKey("offers_shown")
private val lastOfferAtKey = longPreferencesKey("last_offer_at")
private val recipesOpenedKey = intPreferencesKey("recipes_opened")
private val enabledKey = booleanPreferencesKey("enabled")
private val themeKey = stringPreferencesKey("theme")

internal enum class TranslationModelState { Checking, Missing, Downloading, Ready, Unavailable }
internal enum class TranslationDownloadState { Idle, Working, Succeeded, Failed }

internal data class TranslationPreference(
    val offersShown: Int = 0,
    val lastOfferAt: Long = 0,
    val recipesOpened: Int = 0,
    val enabled: Boolean = false,
    val theme: AppTheme = AppTheme.System
) {
    fun shouldOffer(now: Long, russian: Boolean, model: TranslationModelState): Boolean =
        russian && !enabled && model == TranslationModelState.Missing &&
            (offersShown == 0 || (offersShown == 1 && recipesOpened >= 5 &&
                now - lastOfferAt >= 7 * 24 * 60 * 60 * 1000L))

    fun offerShown(now: Long) = copy(offersShown = offersShown + 1, lastOfferAt = now, recipesOpened = 0)

    fun offerDeclined(now: Long) = copy(lastOfferAt = now, recipesOpened = 0)

    fun openedRecipe() =
        if (!enabled && offersShown == 1 && recipesOpened < 5) copy(recipesOpened = recipesOpened + 1)
        else this
}

internal enum class RecipeLanguageChoice {
    Default, Original, Russian;

    fun wantsTranslation(enabled: Boolean): Boolean = when (this) {
        Default -> enabled
        Original -> false
        Russian -> true
    }
}

internal class RecipeTranslationViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = recipeTranslationRepository(application)
    private val preferences = application.translationPreferences
    private val pendingPreferences = Channel<TranslationPreference>(Channel.CONFLATED)
    private var preference = TranslationPreference()
    private var preferenceRead = false
    private val mutableEnabled = MutableStateFlow(false)
    val enabled = mutableEnabled.asStateFlow()
    private val mutableTheme = MutableStateFlow(AppTheme.System)
    val theme = mutableTheme.asStateFlow()
    private val mutableModel = MutableStateFlow(TranslationModelState.Checking)
    val model = mutableModel.asStateFlow()
    private val mutableDownload = MutableStateFlow(TranslationDownloadState.Idle)
    val downloadState = mutableDownload.asStateFlow()
    private val mutableOffer = MutableStateFlow(false)
    val offer = mutableOffer.asStateFlow()
    private val messages = Channel<Int>(Channel.BUFFERED)
    val errors = messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            try {
                val stored = preferences.data.first()
                preference = TranslationPreference(
                    stored[offersShownKey] ?: 0, stored[lastOfferAtKey] ?: 0,
                    stored[recipesOpenedKey] ?: 0, stored[enabledKey] ?: false,
                    AppTheme.entries.firstOrNull { it.name == stored[themeKey] } ?: AppTheme.System
                )
                mutableEnabled.value = preference.enabled
                mutableTheme.value = preference.theme
                preferenceRead = true
            } catch (_: IOException) {
                // A failed read must not repeat an offer the user may already have dismissed.
            }
            mutableModel.value = checkModel()
        }
        viewModelScope.launch {
            for (updated in pendingPreferences) {
                try {
                    preferences.edit { stored ->
                        stored[offersShownKey] = updated.offersShown
                        stored[lastOfferAtKey] = updated.lastOfferAt
                        stored[recipesOpenedKey] = updated.recipesOpened
                        stored[enabledKey] = updated.enabled
                        stored[themeKey] = updated.theme.name
                    }
                } catch (_: IOException) {
                    // Keep the in-memory choice for this session if storage is unavailable.
                }
            }
        }
    }

    fun updateOffer(allowed: Boolean) {
        if (!allowed) {
            dismissOffer()
            return
        }
        val now = System.currentTimeMillis()
        if (preferenceRead && preference.shouldOffer(now, true, mutableModel.value)) {
            // Count exposure immediately so leaving the app does not repeat the same offer.
            save(preference.offerShown(now))
            mutableOffer.value = true
        }
    }

    fun dismissOffer() {
        if (mutableOffer.value) {
            save(preference.offerDeclined(System.currentTimeMillis()))
            mutableOffer.value = false
        }
    }

    fun openedRecipe() = save(preference.openedRecipe())

    fun enable() {
        mutableOffer.value = false
        save(preference.copy(enabled = true))
    }

    fun setRecipeLanguage(russian: Boolean) {
        if (russian && mutableModel.value != TranslationModelState.Ready) return
        if (russian) enable() else save(preference.copy(enabled = false))
    }

    fun setTheme(theme: AppTheme) = save(preference.copy(theme = theme))

    fun download() = download(enableAfterDownload = true)

    fun download(enableAfterDownload: Boolean) {
        if (mutableModel.value in setOf(TranslationModelState.Checking, TranslationModelState.Downloading)) return
        mutableDownload.value = TranslationDownloadState.Working
        mutableModel.value = TranslationModelState.Downloading
        val application = getApplication<Application>()
        viewModelScope.launch {
            try {
                val finished = withTimeoutOrNull(5 * 60 * 1000L) {
                    repository.downloadModel { application.hasTranslationInternet() }
                    true
                } ?: false
                mutableModel.value = checkModel()
                if (finished && mutableModel.value == TranslationModelState.Ready) {
                    if (enableAfterDownload) enable()
                    mutableDownload.value = TranslationDownloadState.Succeeded
                } else {
                    mutableDownload.value = TranslationDownloadState.Failed
                    messages.trySend(R.string.translation_download_error)
                }
            } catch (_: TranslationNetworkUnavailable) {
                mutableModel.value = TranslationModelState.Missing
                mutableDownload.value = TranslationDownloadState.Failed
                messages.trySend(R.string.translation_offline)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableModel.value = checkModel()
                mutableDownload.value = TranslationDownloadState.Failed
                messages.trySend(R.string.translation_download_error)
            }
        }
    }

    suspend fun translate(recipe: Recipe): RecipeTranslation = repository.translate(recipe)

    suspend fun translateTitle(title: String): String = repository.translateTitle(title)

    private suspend fun checkModel(): TranslationModelState = try {
        if (repository.modelAvailable()) TranslationModelState.Ready else TranslationModelState.Missing
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        TranslationModelState.Unavailable
    }

    private fun save(updated: TranslationPreference) {
        if (preference == updated) return
        preference = updated
        mutableEnabled.value = updated.enabled
        mutableTheme.value = updated.theme
        pendingPreferences.trySend(updated)
    }
}
