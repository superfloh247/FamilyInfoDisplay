package de.florian500.familyinfo

import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.florian500.familyinfo.data.CalendarRepository
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.ui.HomeScreen
import de.florian500.familyinfo.ui.tiles.CalendarTile
import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.theme.FamilyInfoTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val requestCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshPermissionState()
        }

    private lateinit var permissionGranted: MutableStateFlow<Boolean>
    private lateinit var calendarRepo: CalendarRepository

    private fun refreshPermissionState() {
        val granted = ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED
        permissionGranted.value = granted
        // Safe no-op when permission is still denied (observer registration is guarded);
        // loads events + registers the observer the moment the user grants.
        calendarRepo.startObserving()
        calendarRepo.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsRepo = SettingsRepository.create(this)
        calendarRepo = CalendarRepository(this)

        permissionGranted = MutableStateFlow(ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED)
        // Permission changes made in system settings (not via our dialog) also reach us:
        getSharedPreferences(packageName + "_preferences", MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(
                SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshPermissionState() },
            )

        val calendarTile = CalendarTile(
            repo = calendarRepo,
            permissionGranted = permissionGranted,
            onRequestPermission = { requestCalendarPermission.launch("android.permission.READ_CALENDAR") },
        )

        setContent {
            FamilyInfoTheme {
                val hidden by settingsRepo.hiddenTileIds.collectAsStateWithLifecycle(initialValue = emptySet())
                val location by settingsRepo.location.collectAsStateWithLifecycle(initialValue = null)
                LaunchedEffect(location) {
                    TileRegistry.weatherController.start(lifecycleScope, location)
                }
                HomeScreen(hidden = hidden, calendarTile = calendarTile)
            }
        }
    }
}


