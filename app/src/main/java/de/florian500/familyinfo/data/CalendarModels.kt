package de.florian500.familyinfo.data

data class CalendarEvent(
    val title: String,
    val startMillis: Long,
    val allDay: Boolean = false,
    val endMillis: Long = startMillis,
    val location: String? = null,
)

enum class EventDay { TODAY, TOMORROW, DAY_AFTER_TOMORROW }
