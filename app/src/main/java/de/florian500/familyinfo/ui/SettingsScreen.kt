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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** All toggleable tiles, fixed order: weather, calendar, segelwetter (calendar injected). */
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
    var latText by remember(location) { mutableStateOf(location?.lat?.toString() ?: "") }
    var lonText by remember(location) { mutableStateOf(location?.lon?.toString() ?: "") }
    var locationError by remember { mutableStateOf(false) }
    var locateError by remember { mutableStateOf(false) }

    fun commitLocation() {
        val lat = latText.toDoubleOrNull()
        val lon = lonText.toDoubleOrNull()
        if (lat != null && lon != null) {
            locationError = false
            scope.launch { settingsRepo.setLocation(GeoPoint(lat, lon)) }
        } else {
            locationError = true
        }
    }

    fun locate() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val executor = java.util.concurrent.Executor { runnable ->
            android.os.Handler(android.os.Looper.getMainLooper()).post(runnable)
        }
        lm.getCurrentLocation(
            LocationManager.FUSED_PROVIDER,
            null,
            executor,
        ) { location ->
            if (location != null) {
                val p = GeoPoint(location.latitude, location.longitude)
                latText = p.lat.toString()
                lonText = p.lon.toString()
                locationError = false
                scope.launch { settingsRepo.setLocation(p) }
            } else {
                locateError = true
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
                    commitLocation()
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                    ) {
                        locate()
                    } else {
                        requestLocationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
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