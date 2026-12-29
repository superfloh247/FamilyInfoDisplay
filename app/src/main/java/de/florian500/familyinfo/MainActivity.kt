package de.florian500.familyinfo

import android.Manifest
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.florian500.familyinfo.data.CalendarRepository
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.data.SportMode
import de.florian500.familyinfo.ui.AboutScreen
import de.florian500.familyinfo.ui.HomeScreen
import de.florian500.familyinfo.ui.SettingsScreen
import de.florian500.familyinfo.ui.tiles.CalendarTile
import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.theme.FamilyInfoTheme
import kotlinx.coroutines.flow.MutableStateFlow

enum class Screen { HOME, SETTINGS, ABOUT }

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
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val settingsRepo = SettingsRepository.create(this)
        calendarRepo = CalendarRepository(this)

        permissionGranted = MutableStateFlow(ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Permission changes made in system settings (not via our dialog) also reach us:
        getSharedPreferences(packageName + "_preferences", MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(
                SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshPermissionState() },
            )

        val calendarTile = CalendarTile(
            repo = calendarRepo,
            permissionGranted = permissionGranted,
            onRequestPermission = { requestCalendarPermission.launch(Manifest.permission.READ_CALENDAR) },
        )
        TileRegistry.appliances.forEach { it.controller.start(lifecycleScope) }
        TileRegistry.printerTile.controller.start(lifecycleScope)
        TileRegistry.homeMaticController.start(lifecycleScope)

        setContent {
            FamilyInfoTheme {
                var screen by remember { mutableStateOf(Screen.HOME) }
                val hidden by settingsRepo.hiddenTileIds.collectAsStateWithLifecycle(initialValue = emptySet())
                val location by settingsRepo.location.collectAsStateWithLifecycle(initialValue = null)
                val sportMode by settingsRepo.sportMode.collectAsStateWithLifecycle(initialValue = SportMode.SEGEL)
                LaunchedEffect(location) {
                    TileRegistry.weatherController.start(lifecycleScope, location)
                }
                LaunchedEffect(sportMode) { TileRegistry.sportMode.value = sportMode }
                when (screen) {
                    Screen.HOME -> HomeScreen(hidden = hidden, calendarTile = calendarTile) {
                        screen = Screen.SETTINGS
                    }
                    Screen.SETTINGS -> SettingsScreen(
                        settingsRepo = settingsRepo,
                        calendarTile = calendarTile,
                        onBack = { screen = Screen.HOME },
                        onOpenAbout = { screen = Screen.ABOUT },
                    )
                    Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.SETTINGS })
                }
            }
        }
    }
}


