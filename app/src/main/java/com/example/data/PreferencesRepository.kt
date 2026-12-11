package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.packRightDataStore by preferencesDataStore(name = "packright_prefs")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val EXTRACT_MODE = stringPreferencesKey("default_extract_mode")
        val DEFAULT_FORMAT = stringPreferencesKey("default_format")
        val DEFAULT_LEVEL = stringPreferencesKey("default_level")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val THUMBNAILS = booleanPreferencesKey("thumbnails_enabled")
        val LANGUAGE = stringPreferencesKey("language")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val IS_GRID = booleanPreferencesKey("is_grid_view")
    }

    val preferences: Flow<AppPreferences> = context.packRightDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            defaultExtractMode = prefs[Keys.EXTRACT_MODE]?.let { runCatching { DefaultExtractMode.valueOf(it) }.getOrNull() } ?: DefaultExtractMode.ASK,
            defaultFormat = prefs[Keys.DEFAULT_FORMAT]?.let { runCatching { ArchiveFormat.valueOf(it) }.getOrNull() } ?: ArchiveFormat.ZIP,
            defaultCompressionLevel = prefs[Keys.DEFAULT_LEVEL]?.let { runCatching { CompressionLevel.valueOf(it) }.getOrNull() } ?: CompressionLevel.NORMAL,
            showHidden = prefs[Keys.SHOW_HIDDEN] ?: false,
            foldersFirst = prefs[Keys.FOLDERS_FIRST] ?: true,
            sortField = prefs[Keys.SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
            sortOrder = prefs[Keys.SORT_ORDER]?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() } ?: SortOrder.ASC,
            thumbnailsEnabled = prefs[Keys.THUMBNAILS] ?: true,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.ENGLISH,
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            isGridView = prefs[Keys.IS_GRID] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME] = mode.name }
    suspend fun setDefaultExtractMode(mode: DefaultExtractMode) = edit { it[Keys.EXTRACT_MODE] = mode.name }
    suspend fun setDefaultFormat(format: ArchiveFormat) = edit { it[Keys.DEFAULT_FORMAT] = format.name }
    suspend fun setDefaultLevel(level: CompressionLevel) = edit { it[Keys.DEFAULT_LEVEL] = level.name }
    suspend fun setShowHidden(show: Boolean) = edit { it[Keys.SHOW_HIDDEN] = show }
    suspend fun setFoldersFirst(first: Boolean) = edit { it[Keys.FOLDERS_FIRST] = first }
    suspend fun setSort(field: SortField, order: SortOrder) = edit {
        it[Keys.SORT_FIELD] = field.name
        it[Keys.SORT_ORDER] = order.name
    }
    suspend fun setThumbnailsEnabled(enabled: Boolean) = edit { it[Keys.THUMBNAILS] = enabled }
    suspend fun setLanguage(language: AppLanguage) = edit { it[Keys.LANGUAGE] = language.name }
    suspend fun setOnboardingCompleted(done: Boolean) = edit { it[Keys.ONBOARDING_DONE] = done }
    suspend fun setGridView(grid: Boolean) = edit { it[Keys.IS_GRID] = grid }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.packRightDataStore.edit(block)
    }
}
