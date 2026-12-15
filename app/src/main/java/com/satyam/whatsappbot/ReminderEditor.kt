package com.satyam.whatsappbot

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.satyam.whatsappbot.data.PlaceEntity
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.domain.Recurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun FutureDatePicker(date: LocalDate, today: LocalDate, pick: (LocalDate) -> Unit, dismiss: () -> Unit) {
    // DatePicker works in UTC midnight millis; past days are not selectable.
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
            override fun isSelectableYear(year: Int) = year >= today.year
        }
    )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { pick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: dismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }
    ) { DatePicker(state = pickerState) }
}

/**
 * New reminder (from the New reminder button, [existing] null) or editing one: title, a time or a place, how often,
 * the days for weekly, a date (the day of the month or year for monthly and yearly), time, and notification or alarm.
 * Fills the screen; Back leaves without saving.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ReminderEditor(
    existing: ReminderEntity?,
    places: List<PlaceEntity>,
    openPlaces: () -> Unit,
    save: (ReminderEntity?, String, LocalDateTime, Recurrence?, Boolean, PlaceChoice?) -> Unit,
    cancel: () -> Unit
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val existingRepeat = existing?.repeat
    // A new reminder starts at the next full hour.
    val start = existing?.let { Instant.ofEpochMilli(it.reminderAtEpochMillis).atZone(zone).toLocalDateTime() }
        ?: LocalDateTime.now(zone).plusHours(1).withMinute(0)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    // A reminder that already went off at its place is edited as a time again.
    var atPlace by remember {
        mutableStateOf(existing != null && existing.placeId != 0L && existing.status in setOf(ReminderEntity.STATUS_WAITING_FOR_PLACE, ReminderEntity.STATUS_PENDING_CONFIRMATION))
    }
    var placeId by remember { mutableStateOf(existing?.placeId ?: 0L) }
    var leaving by remember { mutableStateOf(existing?.leaving ?: false) }
    // null means once.
    var frequency by remember { mutableStateOf(existingRepeat?.frequency) }
    var date by remember { mutableStateOf(maxOf(start.toLocalDate(), today)) }
    var weekdays by remember { mutableStateOf(existingRepeat?.weekdays?.takeIf { it.isNotEmpty() } ?: setOf(start.dayOfWeek)) }
    var alarm by remember { mutableStateOf(existing?.alarm ?: ReminderSettings.alarmByDefault(context)) }
    var pickingDate by remember { mutableStateOf(false) }
    val initialTime = existingRepeat?.time ?: start.toLocalTime()
    var time by remember { mutableStateOf(LocalTime.of(initialTime.hour, initialTime.minute)) }
    var pickingTime by remember { mutableStateOf(false) }
    val repeat = when (frequency) {
        null -> null
        Recurrence.Frequency.DAILY -> Recurrence(Recurrence.Frequency.DAILY, time)
        Recurrence.Frequency.WEEKLY -> Recurrence(Recurrence.Frequency.WEEKLY, time, weekdays = weekdays)
        // An unchanged date keeps the original day, so "the 31st" isn't turned into the 30th by a short month.
        Recurrence.Frequency.MONTHLY -> Recurrence(
            Recurrence.Frequency.MONTHLY, time,
            dayOfMonth = if (existingRepeat?.frequency == Recurrence.Frequency.MONTHLY && date == start.toLocalDate()) existingRepeat.dayOfMonth else date.dayOfMonth
        )
        Recurrence.Frequency.YEARLY -> Recurrence(Recurrence.Frequency.YEARLY, time, dayOfMonth = date.dayOfMonth, month = date.monthValue)
    }
    val now = LocalDateTime.now(zone)
    // Weekly with no day picked has no next occurrence; Save stays disabled then.
    val first = if (repeat == null || (frequency == Recurrence.Frequency.WEEKLY && weekdays.isEmpty())) LocalDateTime.of(date, time) else repeat.next(now)
    val problem = when {
        atPlace && leaving && placeId == ReminderEntity.HERE -> if (PlaceWatcher.hasBackgroundLocation(context)) null else "Allow location all the time under Places first."
        atPlace -> if (places.any { it.id == placeId }) null else "Pick a place."
        frequency == Recurrence.Frequency.WEEKLY && weekdays.isEmpty() -> "Pick at least one day."
        repeat == null && !first.isAfter(now) -> "That time has already passed. Pick a later time or date."
        else -> null
    }

    BackHandler(onBack = cancel)
    Column(
        // Swallows taps, so nothing behind the editor can be pressed.
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding().imePadding()
    ) {
        ScreenTitle(if (existing == null) "New reminder" else "Edit reminder", cancel)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Labelled("Remind me to") {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, maxLines = 3, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                    textStyle = MaterialTheme.typography.titleMedium, placeholder = { Text("Return the library book", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline) },
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, unfocusedBorderColor = Color.White)
                )
            }
            Labelled("When") { Choices(listOf(false to "At a time", true to "At a place"), atPlace, { atPlace = it }, onBackground = true) }
            if (atPlace) {
                Choices(listOf(false to "When I reach", true to "When I leave"), leaving, { leaving = it; if (!it && placeId == ReminderEntity.HERE) placeId = 0L }, onBackground = true)
                Labelled(if (leaving) "Leave" else "Reach") {
                    Chips {
                        // "Here" is wherever the phone is when the reminder is saved.
                        if (leaving) Choice("Here", placeId == ReminderEntity.HERE, { placeId = ReminderEntity.HERE }, onBackground = true)
                        places.forEach { place -> Choice(place.name, placeId == place.id, { placeId = place.id }, onBackground = true) }
                    }
                    SoftButton(if (places.isEmpty()) "Add your first place" else "Add or edit places", openPlaces, color = Color.White)
                }
            } else {
                Labelled("Repeat") {
                    Chips {
                        listOf(null to "Never", Recurrence.Frequency.DAILY to "Daily", Recurrence.Frequency.WEEKLY to "Weekly", Recurrence.Frequency.MONTHLY to "Monthly", Recurrence.Frequency.YEARLY to "Yearly")
                            .forEach { (value, label) -> Choice(label, frequency == value, { frequency = value }, onBackground = true) }
                    }
                }
                if (frequency == Recurrence.Frequency.WEEKLY) Labelled("On") {
                    Chips {
                        DayOfWeek.entries.forEach { day ->
                            Choice(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()), day in weekdays, { weekdays = if (day in weekdays) weekdays - day else weekdays + day }, onBackground = true)
                        }
                    }
                }
                if (frequency == null) Labelled("Day") {
                    val other = date != today && date != today.plusDays(1)
                    Chips {
                        Choice("Today", date == today, { date = today }, onBackground = true)
                        Choice("Tomorrow", date == today.plusDays(1), { date = today.plusDays(1) }, onBackground = true)
                        Choice(if (other) DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE, d MMM" else "d MMM yyyy", Locale.getDefault()).format(date) else "Pick a date", other, { pickingDate = true }, onBackground = true)
                    }
                }
                if (frequency == Recurrence.Frequency.MONTHLY || frequency == Recurrence.Frequency.YEARLY) {
                    val monthly = frequency == Recurrence.Frequency.MONTHLY
                    Labelled(if (monthly) "Day of the month" else "Date each year") {
                        ValueCard(if (monthly) "Day ${repeat?.dayOfMonth}" else DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()).format(date)) { pickingDate = true }
                    }
                }
                Labelled("Time") { ValueCard(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(time)) { pickingTime = true } }
            }
            Labelled("Remind me with") { Choices(listOf(false to "Notification", true to "Alarm"), alarm, { alarm = it }, onBackground = true) }
            if (!atPlace && repeat != null && problem == null) {
                Text(
                    "${repeat.describe()}. First: ${DateTimeFormatter.ofPattern("EEE, d MMM, h:mm a", Locale.getDefault()).format(first)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            PinkButton(
                "Save reminder", { save(existing, title.trim(), first, repeat, alarm, if (atPlace) PlaceChoice(placeId, leaving) else null) },
                Modifier.fillMaxWidth(), enabled = title.isNotBlank() && problem == null, big = true
            )
        }
    }
    if (pickingDate) FutureDatePicker(date, today, { date = it; pickingDate = false }, { pickingDate = false })
    if (pickingTime) TimeDialog("Time", "", time, { time = it; pickingTime = false }, { pickingTime = false })
}

/** A reminder that waits for arriving at a saved place, or leaving one or [ReminderEntity.HERE]. */
data class PlaceChoice(val placeId: Long, val leaving: Boolean)

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    content()
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun ValueCard(value: String, change: () -> Unit) = PinkyCard(onClick = change) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Asks for a time of day; also used for the usual reminder time in Settings. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun TimeDialog(title: String, text: String, initial: LocalTime, save: (LocalTime) -> Unit, cancel: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium)
                TimeInput(state = state)
            }
        },
        confirmButton = { TextButton(onClick = { save(LocalTime.of(state.hour, state.minute)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } }
    )
}
