# Third-Party Licenses — FamilyInfo

Single source of truth for third-party resources used by this app (spec §7.7).
The about screen shows this list in short form.

## Inter (font)
- Copyright: Rasmus Andersson
- License: SIL Open Font License 1.1 — https://openfontlicense.org/
- Where: bundled in `app/src/main/res/font/` (inter_regular.ttf, inter_medium.ttf, inter_bold.ttf)

## Open-Meteo (weather API)
- License: Creative Commons Attribution 4.0 for data products — https://open-meteo.com/en/disclaimer
- Terms: free for non-commercial use; attribution required
- Where: `OpenMeteoClient.kt` — network requests only, no bundled data

## Material Icons (AndroidX)
- License: Apache License 2.0 — https://www.apache.org/licenses/LICENSE-2.0
- Where: `material-icons-core` dependency, settings gear icon on the home screen

## Segelwetter page (florian500)
- License: Beerware (kaffee: https://ko-fi.com/florian500)
- Where: embedded by URL only (`SegelwetterTile.kt` WebView loads https://superfloh247.github.io/Segelwetter/)
- The page itself additionally states:
  - OpenStreetMap contributors — ODbL
  - Leaflet — BSD-2-Clause
  - Open-Meteo terms
  - EOT20 tide model — DGFI/TUM
- These apply to the page, not to this app (we only embed by URL).