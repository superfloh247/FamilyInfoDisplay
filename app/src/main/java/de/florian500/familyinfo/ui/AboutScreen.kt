package de.florian500.familyinfo.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary

/** Third-party resources (spec §7.7) — full license texts live in THIRD_PARTY_LICENSES.md (repo root). */
private data class ThirdPartyLicense(val name: String, val license: String, val note: String)

private val thirdPartyLicenses = listOf(
    ThirdPartyLicense(
        name = "Inter",
        license = "SIL Open Font License 1.1 — https://openfontlicense.org/",
        note = "Font (Rasmus Andersson), bundled in res/font/inter.ttf",
    ),
    ThirdPartyLicense(
        name = "Open-Meteo",
        license = "CC-BY 4.0 (data) — https://open-meteo.com/en/disclaimer",
        note = "Weather API; free for non-commercial use",
    ),
    ThirdPartyLicense(
        name = "ipwho.is",
        license = "Free API terms — https://ipwho.is/",
        note = "IP geolocation; coarse location from the device's public IP when no device fix exists",
    ),
    ThirdPartyLicense(
        name = "Material Icons (AndroidX)",
        license = "Apache License 2.0 — https://www.apache.org/licenses/LICENSE-2.0",
        note = "Settings gear icon (`material-icons-core`)",
    ),
    ThirdPartyLicense(
        name = "ioBroker.homeconnect",
        license = "MIT — https://github.com/iobroker-community-adapters/ioBroker.homeconnect",
        note = "Washing machine and dishwasher icons (admin/icons/*.svg), bundled as vector drawables",
    ),
    ThirdPartyLicense(
        name = "Segelwetter page (florian500)",
        license = "Beerware — https://ko-fi.com/florian500",
        note = "Embedded by URL only; the page itself also uses OSM contributors (ODbL), Leaflet (BSD-2-Clause), EOT20 tide model (DGFI/TUM)",
    ),
    ThirdPartyLicense(
        name = "Skiwetter page (florian500)",
        license = "Beerware — https://ko-fi.com/florian500",
        note = "Embedded by URL only; the page itself also uses OSM contributors (ODbL), Leaflet (BSD-2-Clause), Inter (OFL), Open-Meteo, GeoSphere Austria",
    ),
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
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
                text = "Info",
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("FamilyInfo $versionName", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            Text("Anzeigetafel für die Familie: Wetter, Termine und Sportwetter auf einen Blick.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Text("Lizenz", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            Text("Beerware (MIT-ähnlich): Wenn dir diese App gefällt, spendiere mir einen Kaffee: https://ko-fi.com/florian500", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Text("Drittanbieter", color = TextSecondary, style = MaterialTheme.typography.titleMedium)
            thirdPartyLicenses.forEach { tp ->
                Text(tp.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(tp.license, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                Text(tp.note, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "Vollständige Lizenztexte: THIRD_PARTY_LICENSES.md (Repository)",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}