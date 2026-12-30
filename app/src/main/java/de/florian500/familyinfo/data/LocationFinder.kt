package de.florian500.familyinfo.data

/**
 * Weather location for the settings screen: IP geolocation first (fast, and this tablet has no live
 * device fix), then a live fix per provider, then a cached last-known fix per provider.
 * Every step is injected so the order is testable without Android.
 */
suspend fun findLocation(
    byIp: suspend () -> GeoPoint?,
    providers: List<String>,
    liveFix: suspend (provider: String) -> GeoPoint?,
    cachedFix: suspend (provider: String) -> GeoPoint?,
): GeoPoint? =
    byIp()
        ?: providers.firstNotNullOfOrNull { liveFix(it) }
        ?: providers.firstNotNullOfOrNull { cachedFix(it) }
