package de.florian500.familyinfo.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import java.time.ZonedDateTime

sealed interface WeatherState {
    data object NoLocation : WeatherState
    data object Loading : WeatherState
    /** [toggleVisible] follows the time rule (true while TODAY would be shown), not the displayed mode. */
    data class Data(val snapshot: WeatherSnapshot, val mode: WeatherMode, val toggleVisible: Boolean) : WeatherState
    data class Failed(val message: String) : WeatherState
}

/** Wall-clock refresh slots, every 15 min (matches the Segelwetter web tile). */
private val REFRESH_MINUTES = intArrayOf(5, 20, 35, 50)

/** Owns the weather fetch loop (immediate fetch, then every slot). A failure keeps the stale snapshot (Review Focus #2). */
class WeatherController(
    private val client: OpenMeteoClient,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    private var location: GeoPoint? = null
    private var scope: CoroutineScope? = null
    /** Manual choice from the toggle; cleared by the next refresh, which re-applies the time rule. */
    private var override: WeatherMode? = null

    private val poller = Poller<WeatherState>(
        initial = WeatherState.NoLocation,
        delayMs = { millisUntilSlot(now(), REFRESH_MINUTES) },
        fetch = { fetchNow() },
        onError = { e, current ->
            // No snapshot yet -> surface the failure; otherwise keep the stale one.
            if (current is WeatherState.Data) current else WeatherState.Failed(e.message ?: "Fehler")
        },
    )

    val state: StateFlow<WeatherState> = poller.value

    /** A refresh applies the time rule over any manual toggle choice; a toggle refetch keeps the choice. */
    private suspend fun fetchNow(): WeatherState {
        val loc = location ?: return WeatherState.NoLocation
        val (mode, toggleVisible) = displayFor(now().hour, override)
        override = null
        return WeatherState.Data(
            snapshot = client.forecast(loc.lat, loc.lon, mode),
            mode = mode,
            toggleVisible = toggleVisible,
        )
    }

    /** Flip today ↔ tomorrow. The chart window depends on the mode, so refetch immediately. */
    fun toggleMode() {
        val (mode, toggleVisible) = displayFor(now().hour, override)
        val next = if (mode == WeatherMode.TODAY) WeatherMode.TOMORROW else WeatherMode.TODAY
        override = next
        (state.value as? WeatherState.Data)?.let { poller.set(it.copy(mode = next, toggleVisible = toggleVisible)) }
        scope?.let { poller.refresh(it) }
    }

    fun start(scope: CoroutineScope, location: GeoPoint?) {
        this.scope = scope
        this.location = location
        if (location == null) {
            poller.set(WeatherState.NoLocation)
            return
        }
        poller.set(WeatherState.Loading)
        poller.start(scope)
    }
}
