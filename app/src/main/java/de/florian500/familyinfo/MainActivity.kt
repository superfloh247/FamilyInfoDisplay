package de.florian500.familyinfo

import android.Manifest
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.florian500.familyinfo.data.CalendarRepository
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.ui.AboutScreen
import de.florian500.familyinfo.ui.HomeScreen
import de.florian500.familyinfo.ui.SettingsScreen
import de.florian500.familyinfo.ui.tiles.CalendarTile
import de.florian500.familyinfo.ui.tiles.productionTileHost
import de.florian500.familyinfo.ui.theme.FamilyInfoTheme

enum class Screen { HOME, SETTINGS, ABOUT }

class MainActivity : ComponentActivity() {

    private lateinit var calendarRepo: CalendarRepository

    private val requestCalendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // The repository owns permission state; a grant or a denial just re-queries.
            calendarRepo.refresh()
        }

        override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val settingsRepo = SettingsRepository.create(this)
        calendarRepo = CalendarRepository(this, lifecycleScope)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val calendarTile = CalendarTile(
            repo = calendarRepo,
            onRequestPermission = { requestCalendarPermission.launch(Manifest.permission.READ_CALENDAR) },
        )
        val host = productionTileHost(settingsRepo, calendarTile)
        host.start(lifecycleScope, null)

        setContent {
            FamilyInfoTheme {
                var screen by remember { mutableStateOf(Screen.HOME) }
                val hidden by settingsRepo.hiddenTileIds.collectAsStateWithLifecycle(initialValue = emptySet())
                val location by settingsRepo.location.collectAsStateWithLifecycle(initialValue = null)
                LaunchedEffect(location) {
                    host.weatherController.start(lifecycleScope, location)
                }
                when (screen) {
                    Screen.HOME -> HomeScreen(host = host, hidden = hidden) {
                        screen = Screen.SETTINGS
                    }
                    Screen.SETTINGS -> SettingsScreen(
                        settingsRepo = settingsRepo,
                        toggleable = host.toggleable,
                        onBack = { screen = Screen.HOME },
                        onOpenAbout = { screen = Screen.ABOUT },
                    )
                    Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.SETTINGS })
                }
            }
        }
    }
}


