package de.florian500.familyinfo.data

data class CalendarEvent(val title: String, val startMillis: Long, val allDay: Boolean = false)

enum class EventDay { TODAY, TOMORROW, DAY_AFTER_TOMORROW }
