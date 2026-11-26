package de.florian500.familyinfo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val HIDDEN_TILES = stringSetPreferencesKey("hidden_tiles")
        val LOCATION = stringPreferencesKey("location")
    }

    val hiddenTileIds: Flow<Set<String>> =
        dataStore.data.map { prefs -> prefs[Keys.HIDDEN_TILES] ?: emptySet() }

    val location: Flow<GeoPoint?> =
        dataStore.data.map { prefs ->
            prefs[Keys.LOCATION]?.let { raw ->
                val parts = raw.split(",")
                if (parts.size == 2) {
                    parts[0].toDoubleOrNull()?.let { lat -> parts[1].toDoubleOrNull()?.let { lon -> GeoPoint(lat, lon) } }
                } else null
            }
        }

    suspend fun setTileVisible(id: String, visible: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_TILES] ?: emptySet()
            prefs[Keys.HIDDEN_TILES] = if (visible) current - id else current + id
        }
    }

    suspend fun setLocation(point: GeoPoint) {
        dataStore.edit { prefs ->
            prefs[Keys.LOCATION] = "${point.lat},${point.lon}"
        }
    }

    companion object {
        fun create(context: Context): SettingsRepository =
            SettingsRepository(context.applicationContext.settingsDataStore)
    }
}
