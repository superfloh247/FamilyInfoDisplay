package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.R
import de.florian500.familyinfo.data.BambuClient
import de.florian500.familyinfo.data.DeviceStatus
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.HomeConnectClient
import de.florian500.familyinfo.data.HomeMaticClient
import de.florian500.familyinfo.data.Meldung
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.data.WeatherController
import de.florian500.familyinfo.data.meldungen
import kotlinx.coroutines.CoroutineScope

private const val PRINTER_ID = "bambulab.0.01S00C341100322"
private const val WASHER_ID = "homeconnect.0.BOSCH-WAV28G43-68A40E96C704"
private const val DISHWASHER_ID = "homeconnect.0.014050538281000300"

/** Devices are read every minute, Meldungen (HomeMatic + HomeConnect) every 10 minutes. */
private const val DEVICE_DELAY_MS = 60_000L
private const val MELDUNGEN_DELAY_MS = 600_000L

/**
 * Everything the home screen shows, owned by MainActivity instead of a global registry.
 * [devices] is the display order (spec §7.1): printer, washer, dishwasher; each tile owns its poller.
 */
class TileHost(
    val weatherController: WeatherController,
    val weather: FamilyTile,
    val calendar: FamilyTile,
    val sportwetter: FamilyTile,
    val meldungen: MeldungenTile,
    val devices: List<ProgressTile>,
) {
    /** Toggleable tiles in display order (spec §7.1): weather, calendar, sportwetter. */
    val toggleable: List<FamilyTile> = listOf(weather, calendar, sportwetter)

    fun start(scope: CoroutineScope, location: GeoPoint?) {
        weatherController.start(scope, location)
        meldungen.poller.start(scope)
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
        meldungen = MeldungenTile(
            // A source that cannot be read keeps the last combined list, so the other source's messages stay visible.
            poller = Poller<List<Meldung>>(
                emptyList(),
                { MELDUNGEN_DELAY_MS },
                { meldungen(homeMatic.errors(), homeConnect.messages()) },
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
