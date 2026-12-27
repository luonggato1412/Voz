package com.vozreader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(
    val key: String,
    val displayName: String,
) {
    SYSTEM("system", "Theo hệ thống"),
    LIGHT("light", "Sáng (Light)"),
    DARK("dark", "Tối (Dark)"),
    AMOLED("amoled", "AMOLED Black"),
    ;

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class FontScalePreset(
    val scale: Float,
    val label: String,
) {
    SMALL(0.88f, "Nhỏ"),
    NORMAL(1.0f, "Chuẩn"),
    LARGE(1.14f, "Lớn"),
    EXTRA_LARGE(1.28f, "Rất lớn"),
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScale: Float = FontScalePreset.NORMAL.scale,
    val defaultForumId: Long? = null,
    val defaultForumTitle: String? = null,
    val prefetchPages: Int = DEFAULT_PREFETCH_PAGES,
) {
    companion object {
        const val DEFAULT_PREFETCH_PAGES = 2
        const val MAX_PREFETCH_PAGES = 2
    }
}

private val Context.appearancePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voz_appearance_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface AppearancePreferencesRepository {
    val appearanceSettings: StateFlow<AppearanceSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setFontScale(scale: Float)
    suspend fun setDefaultForum(forumId: Long, forumTitle: String)
    suspend fun clearDefaultForum()
    suspend fun setPrefetchPages(count: Int)
}

@Singleton
class DataStoreAppearancePreferencesRepository @Inject constructor(
    @ApplicationContext context: Context,
) : AppearancePreferencesRepository {

    private val dataStore = context.appearancePreferencesDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val appearanceSettings: StateFlow<AppearanceSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val mode = ThemeMode.fromKey(prefs[KEY_THEME_MODE])
            val scale = (prefs[KEY_FONT_SCALE] ?: FontScalePreset.NORMAL.scale)
                .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
            val defaultForumId = prefs[KEY_DEFAULT_FORUM_ID]
            val defaultForumTitle = prefs[KEY_DEFAULT_FORUM_TITLE]
            val prefetchPages = (prefs[KEY_PREFETCH_PAGES] ?: AppearanceSettings.DEFAULT_PREFETCH_PAGES)
                .coerceIn(0, AppearanceSettings.MAX_PREFETCH_PAGES)
            AppearanceSettings(
                themeMode = mode,
                fontScale = scale,
                defaultForumId = defaultForumId,
                defaultForumTitle = defaultForumTitle,
                prefetchPages = prefetchPages,
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = AppearanceSettings(),
        )

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.key
        }
    }

    override suspend fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        dataStore.edit { prefs ->
            prefs[KEY_FONT_SCALE] = clamped
        }
    }

    override suspend fun setDefaultForum(forumId: Long, forumTitle: String) {
        dataStore.edit { prefs ->
            prefs[KEY_DEFAULT_FORUM_ID] = forumId
            prefs[KEY_DEFAULT_FORUM_TITLE] = forumTitle
        }
    }

    override suspend fun clearDefaultForum() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_DEFAULT_FORUM_ID)
            prefs.remove(KEY_DEFAULT_FORUM_TITLE)
        }
    }

    override suspend fun setPrefetchPages(count: Int) {
        val clamped = count.coerceIn(0, AppearanceSettings.MAX_PREFETCH_PAGES)
        dataStore.edit { prefs ->
            prefs[KEY_PREFETCH_PAGES] = clamped
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        val KEY_DEFAULT_FORUM_ID = longPreferencesKey("default_forum_id")
        val KEY_DEFAULT_FORUM_TITLE = stringPreferencesKey("default_forum_title")
        val KEY_PREFETCH_PAGES = intPreferencesKey("prefetch_pages")
        const val MIN_FONT_SCALE = 0.80f
        const val MAX_FONT_SCALE = 1.40f
    }
}
