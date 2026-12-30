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

## ipwho.is (IP geolocation API)
- Provider: ipwhois.io — https://ipwho.is/ (docs: https://ipwhois.io/docs)
- Terms: free keyless API for non-commercial use; no license grant, terms of service apply
- Where: `IpGeoLocator.kt` — one HTTPS request per location lookup, sends the device's public IP only

## Material Icons (AndroidX)
- License: Apache License 2.0 — https://www.apache.org/licenses/LICENSE-2.0
- Where: `material-icons-core` dependency, settings gear icon on the home screen

## ioBroker.homeconnect (appliance icons)
- Copyright: iobroker-community-adapters contributors
- License: MIT — https://github.com/iobroker-community-adapters/ioBroker.homeconnect
- Where: `admin/icons/washer.svg` and `admin/icons/dishwasher.svg`, converted to vector drawables
  in `app/src/main/res/drawable/ic_washer.xml` / `ic_dishwasher.xml`

## Sportwetter pages (florian500)

The Sportwetter tile embeds one of two pages by URL, selected in settings.

### Segelwetter
- License: Beerware (kaffee: https://ko-fi.com/florian500)
- Where: embedded by URL only (`SportwetterTile.kt` WebView loads https://superfloh247.github.io/Segelwetter/)
- The page itself additionally states:
  - OpenStreetMap contributors — ODbL
  - Leaflet — BSD-2-Clause
  - Open-Meteo terms
  - EOT20 tide model — DGFI/TUM
- These apply to the page, not to this app (we only embed by URL).

### Skiwetter
- License: Beerware (kaffee: https://ko-fi.com/florian500) — stated on the page itself
- Where: embedded by URL only (`SportwetterTile.kt` WebView loads https://superfloh247.github.io/Skiwetter/)
- The page itself additionally states:
  - OpenStreetMap contributors — ODbL
  - Leaflet — BSD-2-Clause
  - Inter — SIL Open Font License 1.1
  - Open-Meteo terms
  - GeoSphere Austria (SNOWGRID-CL)
- These apply to the page, not to this app (we only embed by URL).