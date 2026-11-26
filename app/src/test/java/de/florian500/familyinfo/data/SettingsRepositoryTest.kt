package de.florian500.familyinfo.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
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
