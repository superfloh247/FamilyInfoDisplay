package de.florian500.familyinfo.data

/** Live status of any device tile (washer, dishwasher, 3D printer). */
data class DeviceStatus(
    val running: Boolean,
    val progress: Int,
    val remainingSeconds: Int,
    /** Unicode phase icon, only for Home Connect programs; null for devices without phases. */
    val phaseIcon: String? = null,
)
