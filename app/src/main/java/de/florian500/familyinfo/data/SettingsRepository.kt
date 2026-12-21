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
        val SPORT_MODE = stringPreferencesKey("sport_mode")
    }

    val hiddenTileIds: Flow<Set<String>> =
        dataStore.data.map { prefs ->
            val stored = prefs[Keys.HIDDEN_TILES] ?: emptySet()
            // legacy id from the Segelwetter → Sportwetter rename
            val migrated = stored - "segelwetter"
            if ("segelwetter" in stored) migrated + "sportwetter" else migrated
        }

    val sportMode: Flow<SportMode> =
        dataStore.data.map { prefs -> sportModeFrom(prefs[Keys.SPORT_MODE]) }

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

    suspend fun setSportMode(mode: SportMode) {
        dataStore.edit { prefs -> prefs[Keys.SPORT_MODE] = mode.name }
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
