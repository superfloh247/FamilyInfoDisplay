package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.R
import de.florian500.familyinfo.data.BambuClient
import de.florian500.familyinfo.data.DeviceStatus
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.HomeConnectClient
import de.florian500.familyinfo.data.HomeMaticClient
import de.florian500.familyinfo.data.HomeMaticError
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.data.WeatherController
import kotlinx.coroutines.CoroutineScope

private const val PRINTER_ID = "bambulab.0.01S00C341100322"
private const val WASHER_ID = "homeconnect.0.BOSCH-WAV28G43-68A40E96C704"
private const val DISHWASHER_ID = "homeconnect.0.014050538281000300"

/** Devices are read every minute, HomeMatic faults every 10 minutes. */
private const val DEVICE_DELAY_MS = 60_000L
private const val FAULT_DELAY_MS = 600_000L

/**
 * Everything the home screen shows, owned by MainActivity instead of a global registry.
 * [devices] is the display order (spec §7.1): printer, washer, dishwasher; each tile owns its poller.
 */
class TileHost(
    val weatherController: WeatherController,
    val weather: FamilyTile,
    val calendar: FamilyTile,
    val sportwetter: FamilyTile,
    val faults: HomeMaticTile,
    val devices: List<ProgressTile>,
) {
    /** Toggleable tiles in display order (spec §7.1): weather, calendar, sportwetter. */
    val toggleable: List<FamilyTile> = listOf(weather, calendar, sportwetter)

    fun start(scope: CoroutineScope, location: GeoPoint?) {
        weatherController.start(scope, location)
        faults.poller.start(scope)
        devices.forEach { it.poller.start(scope) }
    }
}

/** Production wiring: real clients and the fixed device ids of this household. */
fun productionTileHost(settingsRepo: SettingsRepository, calendar: FamilyTile): TileHost {
    val homeConnect = HomeConnectClient.production()
    val bambu = BambuClient.production()
    // One client instance: it caches the HomeMatic device names across polls.
    val homeMatic = HomeMaticClient.production()
    fun device(id: String, title: String, iconRes: Int, fetch: suspend () -> DeviceStatus) = ProgressTile(
        id = id,
        title = title,
        iconRes = iconRes,
        // A device that cannot be read looks off: the tile is hidden rather than showing stale data.
        poller = Poller<DeviceStatus?>(null, { DEVICE_DELAY_MS }, fetch, { _, _ -> null }),
    )
    val weatherController = WeatherController(OpenMeteoClient.production())
    return TileHost(
        weatherController = weatherController,
        weather = WeatherTile(weatherController),
        calendar = calendar,
        sportwetter = SportwetterTile(settingsRepo.sportMode),
        faults = HomeMaticTile(
            // Stale faults are better than an empty tile, so a failed fetch keeps the last errors.
            poller = Poller<List<HomeMaticError>>(
                emptyList(),
                { FAULT_DELAY_MS },
                { homeMatic.errors() },
                { _, current -> current },
            ),
        ),
        devices = listOf(
            device("printer", "3D-Drucker", R.drawable.ic_printer) { bambu.status(PRINTER_ID) },
            device("washer", "Waschmaschine", R.drawable.ic_washer) { homeConnect.status(WASHER_ID) },
            device("dishwasher", "Geschirrspüler", R.drawable.ic_dishwasher) { homeConnect.status(DISHWASHER_ID) },
        ),
    )
}
