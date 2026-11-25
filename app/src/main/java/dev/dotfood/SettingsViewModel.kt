package dev.dotfood

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

// Keep the existing store and key so upgrades retain the user's appearance.
private val Context.appearancePreferences by preferencesDataStore(
    name = "recipe_translation",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "recipe_translation")) }
)
private val themeKey = stringPreferencesKey("theme")

private val favoritesSortKey = stringPreferencesKey("favorites_sort")

internal class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.appearancePreferences
    private var themeChanged = false
    private val pendingThemes = Channel<AppTheme>(Channel.CONFLATED)
    private val mutableTheme = MutableStateFlow(AppTheme.System)
    val theme = mutableTheme.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val stored = preferences.data.first()[themeKey]
                if (!themeChanged) {
                    mutableTheme.value = AppTheme.entries.firstOrNull { it.name == stored } ?: AppTheme.System
                }
            } catch (_: IOException) {
                // Keep the current appearance if settings cannot be read.
            }
            for (theme in pendingThemes) {
                try {
                    preferences.edit { it[themeKey] = theme.name }
                } catch (_: IOException) {
                    // Keep the current appearance for this session.
                }
            }
        }
    }

    val favoritesSort = preferences.data.map { values ->
        FavoritesSort.entries.firstOrNull { it.name == values[favoritesSortKey] } ?: FavoritesSort.Recent
    }.catch { error ->
        if (error !is IOException) throw error
        emit(FavoritesSort.Recent)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FavoritesSort.Recent)

    fun setFavoritesSort(sort: FavoritesSort) {
        viewModelScope.launch {
            try {
                preferences.edit { it[favoritesSortKey] = sort.name }
            } catch (_: IOException) {
                // The screen continues to display the last persisted order.
            }
        }
    }

    fun setTheme(theme: AppTheme) {
        themeChanged = true
        mutableTheme.value = theme
        pendingThemes.trySend(theme)
    }
}
