package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.florian500.familyinfo.data.CalendarEvent
import de.florian500.familyinfo.data.CalendarRepository
import de.florian500.familyinfo.data.EventDay
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class CalendarTile(
    private val repo: CalendarRepository,
    private val permissionGranted: StateFlow<Boolean>,
    private val onRequestPermission: () -> Unit,
) : FamilyTile {
    override val id: String = "calendar"
    override val title: String = "Termine"
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val hasPermission by permissionGranted.collectAsState()
        val events by repo.events().collectAsState()
        Panel(modifier = Modifier.fillMaxSize(), title = title) {
            if (!hasPermission) {
                NoPermission(onRequestPermission)
            } else {
                EventList(
                    events[EventDay.TODAY].orEmpty(),
                    events[EventDay.TOMORROW].orEmpty(),
                    events[EventDay.DAY_AFTER_TOMORROW].orEmpty(),
                )
            }
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun NoPermission(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Kalenderzugriff erlauben", color = TextSecondary, textAlign = TextAlign.Center)
        Button(onClick = onRequestPermission, modifier = Modifier.padding(top = 12.dp)) {
            Text("Erlauben", color = AppBackground)
        }
    }
}

@Composable
private fun EventList(today: List<CalendarEvent>, tomorrow: List<CalendarEvent>, dayAfter: List<CalendarEvent>) {
    if (today.isEmpty() && tomorrow.isEmpty() && dayAfter.isEmpty()) {
        Text("Keine Termine", color = TextSecondary, modifier = Modifier.fillMaxSize(), textAlign = TextAlign.Center)
    } else {
        val baseDate = LocalDate.now()
        // Termine von heute +2pt gegenüber den anderen Tagen (titleMedium ist 16.sp).
        val todayStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item { DayHeader("Heute", baseDate, today.size) }
            if (today.isEmpty()) item { EmptyDay() } else items(today) { EventRow(it, todayStyle) }
            item { DayHeader("Morgen", baseDate.plusDays(1), tomorrow.size) }
            if (tomorrow.isEmpty()) item { EmptyDay() } else items(tomorrow) { EventRow(it) }
            item { DayHeader("Übermorgen", baseDate.plusDays(2), dayAfter.size) }
            if (dayAfter.isEmpty()) item { EmptyDay() } else items(dayAfter) { EventRow(it) }
        }
    }
}

@Composable
private fun DayHeader(day: String, date: LocalDate, count: Int) {
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMANY)
    Text(
        text = "$day - $weekday ($count)",
        color = TextSecondary,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun EmptyDay() {
    Text("–", color = TextSecondary, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun EventRow(event: CalendarEvent, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = if (event.allDay) "ganztägig" else timeOf(event.startMillis),
            color = Accent,
            style = style,
            modifier = Modifier.widthIn(min = 96.dp),
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(text = event.title, color = TextPrimary, style = style)
            event.location?.let {
                Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun timeOf(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFormatter)