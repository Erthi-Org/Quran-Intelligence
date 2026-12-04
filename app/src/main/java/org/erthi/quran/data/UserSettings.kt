package org.erthi.quran.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.erthi.quran.core.SearchMode

enum class Appearance { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val readerScale: Float = 1f,
    val appearance: Appearance = Appearance.SYSTEM,
    val searchMode: SearchMode = SearchMode.NORMALIZED,
    val preferredRecording: String? = null,
    val ltr: Boolean = false,
)

private val Context.settings by preferencesDataStore(
    name = "user_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(context: Context) {
    private val storage = context.settings
    private val scale = floatPreferencesKey("reader_scale")
    private val theme = stringPreferencesKey("appearance")
    private val mode = stringPreferencesKey("search_mode")
    private val recording = stringPreferencesKey("preferred_recitation")
    private val ltr = booleanPreferencesKey("ltr_layout")
    val values = storage.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }.map { values ->
        UserSettings(
            values[scale]?.takeIf(Float::isFinite)?.coerceIn(0.85f, 1.75f) ?: 1f,
            Appearance.entries.firstOrNull { it.name == values[theme] } ?: Appearance.SYSTEM,
            SearchMode.entries.firstOrNull { it.name == values[mode] } ?: SearchMode.NORMALIZED,
            values[recording],
            values[ltr] ?: false,
        )
    }

    suspend fun setScale(value: Float) { storage.edit { it[scale] = value.coerceIn(0.85f, 1.75f) } }
    suspend fun setAppearance(value: Appearance) { storage.edit { it[theme] = value.name } }
    suspend fun setMode(value: SearchMode) { storage.edit { it[mode] = value.name } }
    suspend fun setRecording(id: String) { storage.edit { it[recording] = id } }
    suspend fun setLtr(enabled: Boolean) { storage.edit { it[ltr] = enabled } }
    suspend fun clear() { storage.edit { it.clear() } }
}
