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
import de.florian500.familyinfo.data.findLocation
import de.florian500.familyinfo.data.locateByIp
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.data.SportMode
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun SettingsScreen(
    settingsRepo: SettingsRepository,
    toggleable: List<FamilyTile>,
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
        locationError = (latText.isNotEmpty() && lat == null) || (lonText.isNotEmpty() && lon == null)
        if (lat != null && lon != null) {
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

    val lm = remember { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }

    /** Live fix from one provider, raced against a timeout: a provider that cannot fix never calls back. */
    suspend fun liveFix(provider: String): GeoPoint? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return null // getCurrentLocation throws SecurityException without the permission
        if (provider !in lm.allProviders) return null
        val executor = java.util.concurrent.Executor { runnable ->
            android.os.Handler(android.os.Looper.getMainLooper()).post(runnable)
        }
        return runCatching {
            val fix = CompletableDeferred<GeoPoint?>()
            lm.getCurrentLocation(provider, null, executor) { loc ->
                fix.complete(loc?.let { GeoPoint(it.latitude, it.longitude) })
            }
            // A provider that cannot fix never completes the deferred; the timeout ends the wait.
            withTimeoutOrNull(8_000L) { fix.await() }
        }.getOrNull()
    }

    suspend fun cachedFix(provider: String): GeoPoint? =
        runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            ?.let { GeoPoint(it.latitude, it.longitude) }

    suspend fun locate() {
        val p = findLocation(
            byIp = { locateByIp() },
            providers = listOf(
                LocationManager.FUSED_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
            ),
            liveFix = { provider -> liveFix(provider) },
            cachedFix = { provider -> cachedFix(provider) },
        )
        if (p == null) {
            locateError = true
        } else {
            applyLocation(p)
        }
    }

    val requestLocationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        locateError = false
        if (granted) scope.launch { locate() } else locateError = true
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
            toggleable.forEach { tile ->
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
                        locate()
                        // Nothing found and no permission yet: ask for it, then retry on grant.
                        if (locateError && ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION,
                        ) != PackageManager.PERMISSION_GRANTED) {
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