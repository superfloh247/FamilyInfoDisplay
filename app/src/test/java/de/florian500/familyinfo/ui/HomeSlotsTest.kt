package de.florian500.familyinfo.ui

import androidx.compose.runtime.Composable
import de.florian500.familyinfo.data.DeviceStatus
import de.florian500.familyinfo.data.Meldung
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.data.WeatherController
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.MeldungenTile
import de.florian500.familyinfo.ui.tiles.ProgressTile
import de.florian500.familyinfo.ui.tiles.TileHost
import org.junit.Assert.assertEquals
import org.junit.Test

private class StubTile(override val id: String) : FamilyTile {
    override val title = id
    @Composable override fun render() {}
}

private fun stubHost(): TileHost = TileHost(
    weatherController = WeatherController(OpenMeteoClient { "{}" }),
    weather = StubTile("weather"),
    calendar = StubTile("calendar"),
    sportwetter = StubTile("sportwetter"),
    meldungen = MeldungenTile(Poller(emptyList<Meldung>(), { 0L }, { emptyList() }, { _, cur -> cur })),
    devices = listOf(
        ProgressTile("printer", "3D-Drucker", 0, Poller<DeviceStatus?>(null, { 0L }, { null }, { _, cur -> cur })),
        ProgressTile("washer", "Waschmaschine", 0, Poller<DeviceStatus?>(null, { 0L }, { null }, { _, cur -> cur })),
        ProgressTile("dishwasher", "Geschirrspüler", 0, Poller<DeviceStatus?>(null, { 0L }, { null }, { _, cur -> cur })),
    ),
)

class HomeSlotsTest {
    @Test fun meldungen_slot_is_animated_and_only_visible_with_messages() {
        val slots = leftSlots(stubHost(), emptySet(), meldungenActive = false)
        assertEquals("meldungen", slots.first().tile.id)
        assertEquals(false, slots.first().visible)
        assertEquals(true, slots.first().animated)
    }

    @Test fun hidden_weather_leaves_meldungen_and_calendar_in_the_left_column() {
        val ids = leftSlots(stubHost(), setOf("weather"), meldungenActive = true).filter { it.visible }.map { it.tile.id }
        assertEquals(listOf("meldungen", "calendar"), ids)
    }

    @Test fun right_column_is_empty_when_sportwetter_hidden_and_nothing_runs() {
        val slots = rightSlots(stubHost(), setOf("sportwetter"), listOf(false, false, false)).filter { it.visible }
        assertEquals(emptyList<String>(), slots.map { it.tile.id })
    }

    @Test fun running_devices_come_before_the_sportwetter_and_are_animated() {
        val slots = rightSlots(stubHost(), emptySet(), listOf(true, true, false))
        assertEquals(listOf("printer", "washer", "sportwetter"), slots.filter { it.visible }.map { it.tile.id })
        // Idle devices stay in the list so their fade-out can play.
        assertEquals(listOf(true, true, true, false), slots.map { it.animated })
    }
}
