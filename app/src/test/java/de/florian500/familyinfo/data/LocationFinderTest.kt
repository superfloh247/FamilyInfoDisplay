package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationFinderTest {
    @Test fun ip_wins_over_device_providers() = runTest {
        assertEquals(
            GeoPoint(1.0, 2.0),
            findLocation({ GeoPoint(1.0, 2.0) }, listOf("fused"), { null }, { GeoPoint(9.0, 9.0) }),
        )
    }

    @Test fun provider_without_a_fix_falls_through_to_the_next() = runTest {
        val providers = listOf("fused", "network", "gps")
        val p = findLocation({ null }, providers, { if (it == "network") GeoPoint(3.0, 4.0) else null }, { null })
        assertEquals(GeoPoint(3.0, 4.0), p)
    }

    @Test fun no_live_fix_falls_back_to_a_cached_one() = runTest {
        val p = findLocation({ null }, listOf("fused", "gps"), { null }, { if (it == "gps") GeoPoint(5.0, 6.0) else null })
        assertEquals(GeoPoint(5.0, 6.0), p)
    }

    @Test fun nothing_found_returns_null() = runTest {
        assertEquals(null, findLocation({ null }, listOf("fused"), { null }, { null }))
    }
}
