package de.florian500.familyinfo.data

/** Which sports-weather page the Sportwetter tile embeds (chosen in settings). */
enum class SportMode(val url: String, val label: String) {
    SEGEL("https://superfloh247.github.io/Segelwetter/", "Segelwetter"),
    SKI("https://superfloh247.github.io/Skiwetter/", "Skiwetter"),
}

/** Stored value → mode; anything unknown (or missing) falls back to SEGEL. */
fun sportModeFrom(name: String?): SportMode =
    SportMode.entries.firstOrNull { it.name == name } ?: SportMode.SEGEL
