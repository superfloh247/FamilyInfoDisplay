package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.PanelBorder
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary

/** Contract for a home-screen tile (spec §7.1). */
interface FamilyTile {
    val id: String
    val title: String
    val defaultVisible: Boolean
    @Composable
    fun render()
}

/** Static registry of the three initial tiles, in spec order (spec §7.1). */
object TileRegistry {
    val weatherController = WeatherController(OpenMeteoClient.production())
    val weatherTile = WeatherTile(weatherController)
    val all: List<FamilyTile> = listOf(
        weatherTile,
        PlaceholderTile("calendar", "Termine"),
        PlaceholderTile("segelwetter", "Segelwetter"),
    )
}

/** Filter [TileRegistry.all] by hidden ids, preserving registry order. */
fun visibleTiles(hidden: Set<String>): List<FamilyTile> = TileRegistry.all.filter { it.id !in hidden }

/** Simple placeholder tile: panel with title + "In Arbeit…" (spec §7.1). */
class PlaceholderTile(
    override val id: String,
    override val title: String,
    override val defaultVisible: Boolean = true,
) : FamilyTile {
    @Composable
    override fun render() {
        Panel(modifier = Modifier.fillMaxSize(), title = title) {
            Text(
                text = "In Arbeit…",
                color = TextSecondary,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

/** Shared dark panel: rounded background + subtle border + title row (spec §7.6). */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .background(PanelBackground, shape = RoundedCornerShape(8.dp))
            .border(width = 1.dp, color = PanelBorder, shape = RoundedCornerShape(8.dp))
            .padding(12.dp),
    ) {
        Text(text = title, color = TextPrimary)
        content()
    }
}
