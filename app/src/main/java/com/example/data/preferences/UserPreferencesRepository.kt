package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PaperFilter
import com.example.model.ScrollDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore: DataStore<Preferences> by preferencesDataStore(name = "folio_prefs")

data class ReaderPreferences(
    val darkModeOverride: Boolean? = null,
    val paperFilter: PaperFilter = PaperFilter.ORIGINAL,
    val scrollDirection: ScrollDirection = ScrollDirection.VERTICAL,
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_MODE = stringPreferencesKey("dark_mode") // "system", "light", "dark"
        val PAPER_FILTER = stringPreferencesKey("paper_filter")
        val SCROLL_DIRECTION = stringPreferencesKey("scroll_direction")
    }

    val preferencesFlow: Flow<ReaderPreferences> = context.folioDataStore.data.map { prefs ->
        val darkPref = when (prefs[Keys.DARK_MODE]) {
            "light" -> false
            "dark" -> true
            else -> null
        }
        val filter = runCatching {
            PaperFilter.valueOf(prefs[Keys.PAPER_FILTER] ?: PaperFilter.ORIGINAL.name)
        }.getOrDefault(PaperFilter.ORIGINAL)
        val scroll = runCatching {
            ScrollDirection.valueOf(prefs[Keys.SCROLL_DIRECTION] ?: ScrollDirection.VERTICAL.name)
        }.getOrDefault(ScrollDirection.VERTICAL)

        ReaderPreferences(
            darkModeOverride = darkPref,
            paperFilter = filter,
            scrollDirection = scroll,
        )
    }

    suspend fun setDarkMode(darkMode: Boolean?) {
        context.folioDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = when (darkMode) {
                true -> "dark"
                false -> "light"
                null -> "system"
            }
        }
    }

    suspend fun setPaperFilter(filter: PaperFilter) {
        context.folioDataStore.edit { prefs ->
            prefs[Keys.PAPER_FILTER] = filter.name
        }
    }

    suspend fun setScrollDirection(direction: ScrollDirection) {
        context.folioDataStore.edit { prefs ->
            prefs[Keys.SCROLL_DIRECTION] = direction.name
        }
    }
}
