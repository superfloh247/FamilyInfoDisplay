package de.florian500.familyinfo.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.locateByIp
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.data.SportMode
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** All toggleable tiles, fixed order: weather, calendar, sportwetter (calendar injected). */
fun allToggleableTiles(calendarTile: FamilyTile): List<FamilyTile> {
    val base = TileRegistry.all.toMutableList()
    base.add(1, calendarTile)
    return base
}

@Composable
fun SettingsScreen(
    settingsRepo: SettingsRepository,
    calendarTile: FamilyTile,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hidden by settingsRepo.hiddenTileIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val location by settingsRepo.location.collectAsStateWithLifecycle(initialValue = null)
    val sportMode by settingsRepo.sportMode.collectAsStateWithLifecycle(initialValue = SportMode.SEGEL)
    var latText by remember(location) { mutableStateOf(location?.lat?.toString() ?: "") }
    var lonText by remember(location) { mutableStateOf(location?.lon?.toString() ?: "") }
    var locationError by remember { mutableStateOf(false) }
    var locateError by remember { mutableStateOf(false) }

    // Manual lat/lon entry saves automatically as soon as both fields are valid numbers.
    LaunchedEffect(latText, lonText) {
        val lat = latText.toDoubleOrNull()
        val lon = lonText.toDoubleOrNull()
        if (lat != null && lon != null) {
            locationError = false
            settingsRepo.setLocation(GeoPoint(lat, lon))
        }
    }

    fun applyLocation(p: GeoPoint) {
        scope.launch { settingsRepo.setLocation(p) }
        latText = p.lat.toString()
        lonText = p.lon.toString()
        locationError = false
        locateError = false
    }

    fun locate(fromIndex: Int = 0) {
        // getCurrentLocation/getLastKnownLocation throw SecurityException without the
        // permission; bail out instead of relying on the generic catch below.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            locateError = true
            return
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        )
        if (fromIndex >= providers.size) {
            // no live fix — fall back to a cached last-known fix
            for (provider in providers) {
                try {
                    val last = lm.getLastKnownLocation(provider)
                    if (last != null) {
                        applyLocation(GeoPoint(last.latitude, last.longitude))
                        return
                    }
                } catch (e: SecurityException) {
                    // no location permission yet
                    return
                }
            }
            locateError = true
            return
        }
        val provider = providers[fromIndex]
        if (provider !in lm.allProviders) {
            locate(fromIndex + 1)
            return
        }
        val executor = java.util.concurrent.Executor { runnable ->
            android.os.Handler(android.os.Looper.getMainLooper()).post(runnable)
        }
        // Race the provider against a timeout: without one, a provider that
        // cannot fix (GPS with no satellites, network provider disabled)
        // never invokes the callback and the button appears to do nothing.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var settled = false
        val timeout = Runnable {
            if (settled) return@Runnable
            settled = true
            locate(fromIndex + 1)
        }
        handler.postDelayed(timeout, 8_000L)
        try {
            lm.getCurrentLocation(provider, null, executor) { location ->
                if (settled) return@getCurrentLocation
                settled = true
                handler.removeCallbacks(timeout)
                if (location != null) {
                    applyLocation(GeoPoint(location.latitude, location.longitude))
                } else {
                    locate(fromIndex + 1)
                }
            }
        } catch (e: Exception) {
            // provider unavailable (e.g. FUSED without Play Services) — try the next one
            if (!settled) {
                settled = true
                handler.removeCallbacks(timeout)
                locate(fromIndex + 1)
            }
        }
    }

    val requestLocationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        locateError = false
        if (granted) locate() else locateError = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PanelBackground)
            .systemBarsPadding()
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "←",
                color = Accent,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(10.dp)
                    .clickable(onClick = onBack),
            )
            Text(
                text = "Einstellungen",
                color = TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Kacheln", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            allToggleableTiles(calendarTile).forEach { tile ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tile.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = tile.id !in hidden,
                        onCheckedChange = { visible ->
                            scope.launch { settingsRepo.setTileVisible(tile.id, visible) }
                        },
                    )
                }
            }

            Text(
                "Sportwetter-Inhalt",
                color = TextSecondary,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            SportMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { scope.launch { settingsRepo.setSportMode(mode) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = mode == sportMode,
                        onClick = { scope.launch { settingsRepo.setSportMode(mode) } },
                    )
                    Text(mode.label, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }

            Text(
                "Wetterstandort",
                color = TextSecondary,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text("Breitengrad") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it },
                    label = { Text("Längengrad") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            if (locationError) {
                Text("Ungültige Koordinaten", color = Alert, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = {
                    locateError = false
                    scope.launch {
                        // IP-based geolocation first: fast and works on this tablet where
                        // the network provider is disabled and GPS has no fix.
                        val byIp = locateByIp()
                        if (byIp != null) {
                            applyLocation(byIp)
                            return@launch
                        }
                        // Fallback: device location providers (needs permission).
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            locate()
                        } else {
                            requestLocationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
            ) {
                Text("Standort ermitteln", color = AppBackground)
            }
            if (locateError) {
                Text("Standort nicht ermittelt", color = Alert, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onOpenAbout) { Text("Info") }
        }
    }
}