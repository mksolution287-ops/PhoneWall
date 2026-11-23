package com.lumora.wallpapers.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lumora.wallpapers.data.model.ContentCategory
import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.SearchQuery
import com.lumora.wallpapers.data.model.WallpaperTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.userPreferencesStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class ContentFilters(
    val categories: Set<ContentCategory> = ContentCategory.entries.toSet(),
    val minResolution: MinResolution = MinResolution.ANY,
    val portraitOnly: Boolean = true,
)

/** Applies the user's content filters to a query. `portrait` is Wallhaven's all-portrait ratio group. */
fun SearchQuery.withFilters(filters: ContentFilters) = copy(
    categories = filters.categories,
    minResolution = filters.minResolution,
    ratios = if (filters.portraitOnly) "portrait" else null,
)

data class UserSettings(
    val languageChosen: Boolean = false,
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val filters: ContentFilters = ContentFilters(),
    val autoChangeEnabled: Boolean = false,
    val autoChangeTarget: WallpaperTarget = WallpaperTarget.BOTH,
    val shuffleFavorites: Boolean = false,
)

class UserPreferencesRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<UserSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }
        .distinctUntilChanged()

    val filters: Flow<ContentFilters> = settings.map { it.filters }.distinctUntilChanged()

    suspend fun current(): UserSettings = settings.first()

    suspend fun setLanguageChosen() = store.edit { it[Keys.LANGUAGE_CHOSEN] = true }
    suspend fun setOnboardingDone() = store.edit { it[Keys.ONBOARDING_DONE] = true }
    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[Keys.THEME] = mode.name }
    suspend fun setCategories(categories: Set<ContentCategory>) =
        store.edit { it[Keys.CATEGORIES] = categories.map(ContentCategory::name).toSet() }
    suspend fun setMinResolution(value: MinResolution) = store.edit { it[Keys.MIN_RESOLUTION] = value.name }
    suspend fun setPortraitOnly(enabled: Boolean) = store.edit { it[Keys.PORTRAIT_ONLY] = enabled }
    suspend fun setAutoChange(enabled: Boolean) = store.edit { it[Keys.AUTO_CHANGE] = enabled }
    suspend fun setAutoChangeTarget(target: WallpaperTarget) = store.edit { it[Keys.AUTO_TARGET] = target.name }
    suspend fun setShuffleFavorites(enabled: Boolean) = store.edit { it[Keys.SHUFFLE_FAVORITES] = enabled }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        val categories = this[Keys.CATEGORIES]
            ?.mapNotNull { name -> ContentCategory.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: defaults.filters.categories
        return UserSettings(
            languageChosen = this[Keys.LANGUAGE_CHOSEN] ?: false,
            onboardingDone = this[Keys.ONBOARDING_DONE] ?: false,
            themeMode = enumOr(this[Keys.THEME], defaults.themeMode),
            filters = ContentFilters(
                categories = categories,
                minResolution = enumOr(this[Keys.MIN_RESOLUTION], defaults.filters.minResolution),
                portraitOnly = this[Keys.PORTRAIT_ONLY] ?: defaults.filters.portraitOnly,
            ),
            autoChangeEnabled = this[Keys.AUTO_CHANGE] ?: false,
            autoChangeTarget = enumOr(this[Keys.AUTO_TARGET], defaults.autoChangeTarget),
            shuffleFavorites = this[Keys.SHUFFLE_FAVORITES] ?: false,
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private object Keys {
        val LANGUAGE_CHOSEN = booleanPreferencesKey("language_chosen")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val THEME = stringPreferencesKey("theme_mode")
        val CATEGORIES = stringSetPreferencesKey("categories")
        val MIN_RESOLUTION = stringPreferencesKey("min_resolution")
        val PORTRAIT_ONLY = booleanPreferencesKey("portrait_only")
        val AUTO_CHANGE = booleanPreferencesKey("auto_change")
        val AUTO_TARGET = stringPreferencesKey("auto_change_target")
        val SHUFFLE_FAVORITES = booleanPreferencesKey("shuffle_favorites")
    }
}
