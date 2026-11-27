package de.florian500.familyinfo.data

data class CalendarEvent(val title: String, val startMillis: Long)

enum class EventDay { TODAY, TOMORROW }
