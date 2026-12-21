package de.florian500.familyinfo.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    private fun newRepo(): SettingsRepository = SettingsRepository(FakeDataStore())

    @Test
    fun initially_hidden_empty_and_location_null() = runBlocking {
        val repo = newRepo()
        assertTrue(repo.hiddenTileIds.first().isEmpty())
        assertNull(repo.location.first())
    }

    @Test
    fun tile_visibility_round_trip() = runBlocking {
        val repo = newRepo()
        repo.setTileVisible("weather", false)
        assertTrue("weather" in repo.hiddenTileIds.first())
        repo.setTileVisible("weather", true)
        assertTrue(repo.hiddenTileIds.first().isEmpty())
    }

    @Test
    fun location_round_trip() = runBlocking {
        val repo = newRepo()
        assertNull(repo.location.first())
        repo.setLocation(GeoPoint(52.44, 13.67))
        assertEquals(GeoPoint(52.44, 13.67), repo.location.first())
    }

    @Test
    fun sport_mode_round_trip_and_default() = runBlocking {
        val repo = newRepo()
        assertEquals(SportMode.SEGEL, repo.sportMode.first())
        repo.setSportMode(SportMode.SKI)
        assertEquals(SportMode.SKI, repo.sportMode.first())
        repo.setSportMode(SportMode.SEGEL)
        assertEquals(SportMode.SEGEL, repo.sportMode.first())
    }

    @Test
    fun unknown_stored_sport_mode_falls_back_to_segel() = runBlocking {
        val repo = SettingsRepository(FakeDataStore(prefsOf("sport_mode" to "SEGELWETTER")))
        assertEquals(SportMode.SEGEL, repo.sportMode.first())
    }

    @Test
    fun legacy_segelwetter_hidden_id_maps_to_sportwetter() = runBlocking {
        val repo = SettingsRepository(FakeDataStore(prefsOf("hidden_tiles" to setOf("segelwetter"))))
        assertEquals(setOf("sportwetter"), repo.hiddenTileIds.first())
    }
}

/** In-memory [Preferences] built from plain values, so tests can seed legacy keys. */
private fun prefsOf(vararg entries: Pair<String, Any>): Preferences {
    val prefs = mutablePreferencesOf()
    for ((key, value) in entries) {
        when (value) {
            is String -> prefs[stringPreferencesKey(key)] = value
            is Set<*> -> prefs[stringSetPreferencesKey(key)] = value.filterIsInstance<String>().toSet()
        }
    }
    return prefs
}

/**
 * In-memory fake of [DataStore] backed by a [MutableStateFlow].
 * `edit`/`updateData` mutate the held [Preferences] synchronously, which is
 * enough to verify read/modify/write round-trips without any Android runtime.
 */
private class FakeDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> get() = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val result = transform(state.value)
        state.value = result
        return result
    }
}
