package de.florian500.familyinfo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.florian500.familyinfo.data.SettingsRepository
import de.florian500.familyinfo.ui.HomeScreen
import de.florian500.familyinfo.ui.theme.FamilyInfoTheme
import de.florian500.familyinfo.ui.tiles.TileRegistry
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsRepo = SettingsRepository.create(this)

        setContent {
            FamilyInfoTheme {
                val hidden by settingsRepo.hiddenTileIds.collectAsStateWithLifecycle(initialValue = emptySet())
                val location by settingsRepo.location.collectAsStateWithLifecycle(initialValue = null)
                LaunchedEffect(location) {
                    TileRegistry.weatherController.start(lifecycleScope, location)
                }
                HomeScreen(hidden = hidden)
            }
        }
    }
}


