package de.florian500.familyinfo.ui

import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.tiles.visibleTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileRegistryTest {

    @Test
    fun registry_contains_context_free_tiles_in_order() {
        assertEquals(listOf("weather", "sportwetter"), TileRegistry.all.map { it.id })
        assertTrue(TileRegistry.all.all { it.defaultVisible })
    }

    @Test
    fun visibleTiles_filters_hidden_preserving_order() {
        assertEquals(listOf("weather"), visibleTiles(setOf("sportwetter")).map { it.id })
    }

    @Test
    fun visibleTiles_no_hidden_returns_all() {
        assertEquals(listOf("weather", "sportwetter"), visibleTiles(emptySet()).map { it.id })
    }
}
