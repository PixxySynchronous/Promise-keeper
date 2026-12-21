package com.satyam.whatsappbot

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.satyam.whatsappbot.data.PlaceEntity
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.data.placeShort
import com.satyam.whatsappbot.data.placeWhen
import com.satyam.whatsappbot.domain.ManualReminder
import com.satyam.whatsappbot.domain.Recurrence
import com.satyam.whatsappbot.domain.TileGrid
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class HomeTab(val label: String) { REVIEW("To review"), ACTIVE("Active"), FALSE_ALARMS("False alarms") }

/** To review, Active and False alarms, with Places and Settings at the top. */
@Composable
fun HomeScreen(
    reminders: List<ReminderEntity>,
    setupStatus: SetupStatus,
    timeEditing: ReminderEntity?,
    openSetup: () -> Unit,
    openSettings: () -> Unit,
    editTime: (ReminderEntity) -> Unit,
    cancelTimeEdit: () -> Unit,
    delete: (ReminderEntity) -> Unit,
    confirm: (ReminderEntity) -> Unit,
    notPromise: (ReminderEntity) -> Unit,
    noReminderNeeded: (ReminderEntity) -> Unit,
    toggleAlarm: (ReminderEntity, Boolean) -> Unit,
    restoreFalseAlarm: (ReminderEntity) -> Unit,
    deleteAllExamples: () -> Unit,
    deleteReminders: (List<ReminderEntity>) -> Unit,
    exportExamples: (List<ReminderEntity>) -> Unit,
    contributeExamples: (List<ReminderEntity>) -> Unit,
    saveReminder: (ReminderEntity?, String, LocalDateTime, Recurrence?, Boolean, PlaceChoice?) -> Unit,
    switchRepeating: (ReminderEntity, Boolean) -> Unit,
    addMissed: (message: String, contact: String) -> Unit,
    places: List<PlaceEntity>,
    locationReady: Boolean,
    openPlaces: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<ReminderEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var skipping by remember { mutableStateOf<ReminderEntity?>(null) }
    var addingMissed by remember { mutableStateOf(false) }
    // The active reminder whose details are open. Looked up by id, so the sheet shows changes straight away.
    var openId by remember { mutableStateOf<Long?>(null) }
    // Suggestions waiting for an answer are not active reminders yet; keep the two groups apart.
    val toReview = reminders.filter { it.status == ReminderEntity.STATUS_PENDING_CONFIRMATION }
    // Switched-off repeating reminders stay here, so they can be switched back on.
    val active = reminders.filter { it.status in setOf(ReminderEntity.STATUS_SCHEDULED, ReminderEntity.STATUS_SNOOZED, ReminderEntity.STATUS_PAUSED, ReminderEntity.STATUS_WAITING_FOR_PLACE) }
        // Soonest first, then those waiting for a place, then the switched-off ones.
        .sortedWith(compareBy({ it.status == ReminderEntity.STATUS_PAUSED }, { it.status == ReminderEntity.STATUS_WAITING_FOR_PLACE }, { it.reminderAtEpochMillis }))
    val falseAlarms = reminders.filter { it.status == ReminderEntity.STATUS_FALSE_ALARM }.sortedByDescending { it.createdAtEpochMillis }
    val missed = reminders.filter { it.status == ReminderEntity.STATUS_MISSED_PROMISE }.sortedByDescending { it.createdAtEpochMillis }
    // Opens on To review when there's something to review, until the user picks a tab themselves.
    var tab by remember { mutableStateOf(HomeTab.ACTIVE) }
    var tabChosen by remember { mutableStateOf(false) }
    LaunchedEffect(toReview.isNotEmpty()) { if (!tabChosen && toReview.isNotEmpty()) tab = HomeTab.REVIEW }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Promise Keeper", style = MaterialTheme.typography.headlineSmall, maxLines = 1, color = Pinky.Ink, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = openPlaces) { Icon(PinkyIcons.Pin, contentDescription = "Places", tint = Pinky.Ink) }
            IconButton(onClick = openSettings) { Icon(PinkyIcons.Sliders, contentDescription = "Settings", tint = Pinky.Ink) }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)) {
            HomeTab.entries.forEach { entry ->
                val count = when (entry) { HomeTab.REVIEW -> toReview.size; HomeTab.ACTIVE -> active.size; HomeTab.FALSE_ALARMS -> falseAlarms.size + missed.size }
                TabPill(if (count == 0) entry.label else "${entry.label} $count", tab == entry) { tab = entry; tabChosen = true }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SetupBanner(setupStatus, openSetup)
            if (!locationReady && active.any { it.status == ReminderEntity.STATUS_WAITING_FOR_PLACE }) {
                ActionBanner("A reminder is waiting for a place, but Promise Keeper can't check your location.", "Fix", openPlaces)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                HomeTab.REVIEW -> ReviewTab(toReview, places, confirm, editTime, { skipping = it }, { pendingDelete = it }) { deleteReminders(toReview) }
                HomeTab.ACTIVE -> ActiveTab(active, places, { openId = it.id }) { deleteReminders(active) }
                HomeTab.FALSE_ALARMS -> FalseAlarmsTab(falseAlarms, missed, restoreFalseAlarm, { pendingDelete = it }, deleteAllExamples, exportExamples, contributeExamples) { addingMissed = true }
            }
        }
        if (tab != HomeTab.FALSE_ALARMS) NewReminderButton { creating = true } else Spacer(Modifier.navigationBarsPadding())
    }

    active.firstOrNull { it.id == openId }?.let { reminder ->
        ReminderSheet(
            reminder, places, close = { openId = null }, toggleAlarm, switchRepeating,
            edit = { openId = null; editTime(reminder) }, delete = { openId = null; pendingDelete = reminder }
        )
    }
    // The pasted promise goes to To review, so that's where the user is taken to see it.
    if (addingMissed) MissedPromiseDialog({ message, contact -> addMissed(message, contact); tab = HomeTab.REVIEW; tabChosen = true }) { addingMissed = false }
    pendingDelete?.let { reminder ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (reminder.status == ReminderEntity.STATUS_MISSED_PROMISE) "Delete example?" else "Delete reminder?") },
            text = {
                Text(
                    if (reminder.status == ReminderEntity.STATUS_MISSED_PROMISE) "This removes it from the missed promises. Its reminder stays."
                    else "This cancels the alarm and permanently removes the reminder and its message from your phone."
                )
            },
            confirmButton = { TextButton(onClick = { delete(reminder); pendingDelete = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
    // Same choice as the notification's Skip: only "Not a promise" counts as a false alarm.
    skipping?.let { reminder ->
        AlertDialog(
            onDismissRequest = { skipping = null },
            title = { Text("Why skip it?") },
            text = { Text("Was this a promise? Your answer helps Promise Keeper learn.") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { notPromise(reminder); skipping = null }) { Text("Not a promise") }
                    TextButton(onClick = { noReminderNeeded(reminder); skipping = null }) { Text("It was, but no reminder needed") }
                    TextButton(onClick = { skipping = null }) { Text("Cancel") }
                }
            }
        )
    }
    // Every reminder is edited in the full form, so any of them can be made repeating.
    timeEditing?.let { reminder -> ReminderEditor(reminder, places, { cancelTimeEdit(); openPlaces() }, saveReminder, cancelTimeEdit) }
    if (creating && timeEditing == null) ReminderEditor(
        null, places, { creating = false; openPlaces() },
        { existing, title, first, repeat, alarm, place -> creating = false; saveReminder(existing, title, first, repeat, alarm, place) },
        { creating = false }
    )
}

@Composable
private fun TabPill(label: String, selected: Boolean, onClick: () -> Unit) = Box(
    modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(if (selected) Pinky.Ink else Color.Transparent)
        .selectable(selected = selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp),
    contentAlignment = Alignment.Center
) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else Pinky.Ink, maxLines = 1) }

@Composable
private fun NewReminderButton(onClick: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)
        .clip(RoundedCornerShape(28.dp)).background(Pinky.Ink).clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically
) {
    Icon(PinkyIcons.Plus, contentDescription = null, tint = Color.White)
    Text("New reminder", style = MaterialTheme.typography.titleMedium, color = Color.White)
}

/** Detected promises, each waiting for Set, Edit or Skip, like the notification. */
@Composable
private fun ReviewTab(
    items: List<ReminderEntity>, places: List<PlaceEntity>, confirm: (ReminderEntity) -> Unit, edit: (ReminderEntity) -> Unit,
    skip: (ReminderEntity) -> Unit, delete: (ReminderEntity) -> Unit, deleteAll: () -> Unit
) = LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
    if (items.isEmpty()) item { Empty("Nothing to review", "When you promise something on WhatsApp, it shows up here. Then set it, or skip it.") }
    items(items, key = { it.id }) { reminder ->
        PinkyCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(reminder.icon(places), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(reminder.whenText(places), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            val asked = reminder.matchedPhrase == ManualReminder.MATCHED_PHRASE
            // Pasted in by the user, so it was a promise: there's no false alarm to learn from either.
            val added = asked || reminder.matchedPhrase == ReminderEntity.MISSED
            Text(if (asked) reminder.title else "\u201C${reminder.title}\u201D", style = MaterialTheme.typography.titleLarge, maxLines = 5, overflow = TextOverflow.Ellipsis)
            if (reminder.contact.isNotBlank()) Text("To ${reminder.contact}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                PinkButton("Set", { confirm(reminder) }, Modifier.weight(1f))
                SoftButton("Edit", { edit(reminder) })
                // The user asked for this one with the word "reminder", so there's no false alarm to learn from.
                if (added) SoftButton("Delete", { delete(reminder) }) else SoftButton("Skip", { skip(reminder) })
            }
        }
    }
    if (items.size > 1) item { DeleteAll("Delete all ${items.size} suggestions to review?", deleteAll) }
}

/** Reminders that are set, as tiles, soonest first. Yellow is next up; tap one for its details. */
/** Which Active tiles the user stretched across both columns. Kept on this phone only; gone reminders are dropped. */
private object TileSizes {
    private const val PREFS = "home_tiles"
    private const val KEY_WIDE = "wide"
    fun wide(context: Context): Set<Long> = prefs(context).getStringSet(KEY_WIDE, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    fun save(context: Context, wide: Set<Long>) = prefs(context).edit().putStringSet(KEY_WIDE, wide.map { it.toString() }.toSet()).apply()
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * Reminders that are set, as tiles on a two-column grid, soonest first. Yellow is next up; tap one for its details.
 * Like home screen widgets, holding a tile shows a frame: drag it sideways to make the tile one column or both, and
 * the others shift to fill the gaps.
 */
@Composable
private fun ActiveTab(items: List<ReminderEntity>, places: List<PlaceEntity>, open: (ReminderEntity) -> Unit, deleteAll: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val next = items.filter { it.status == ReminderEntity.STATUS_SCHEDULED || it.status == ReminderEntity.STATUS_SNOOZED }.minByOrNull { it.reminderAtEpochMillis }
    var wide by remember { mutableStateOf(TileSizes.wide(context)) }
    // The tile showing its resize frame, and how far it's been dragged: 0 is its size now, 1 the other size.
    var resizing by remember { mutableStateOf<Long?>(null) }
    var stretch by remember { mutableFloatStateOf(0f) }
    fun setWide(id: Long, on: Boolean) {
        wide = (if (on) wide + id else wide - id).intersect(items.map { it.id }.toSet())
        TileSizes.save(context, wide)
    }
    BackHandler(enabled = resizing != null) { resizing = null }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 12.dp
        val column = (maxWidth - 40.dp - gap) / 2
        // How far a tile's edge moves between one column and two.
        val span = with(LocalDensity.current) { (column + gap).toPx() }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxSize()) {
            if (items.isEmpty()) item { Empty("No promises to keep", "Reminders you set show up here, soonest first. Tap New reminder to make one yourself.") }
            items(TileGrid.rows(items) { it.id in wide }, key = { it.first().id }) { row ->
                Row(Modifier.animateItem().fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEachIndexed { index, reminder ->
                        val isWide = reminder.id in wide
                        val framed = resizing == reminder.id
                        // While one tile of a pair is dragged wider, its neighbour gives up the room.
                        val grow = if (framed) stretch else if (resizing == row.getOrNull(1 - index)?.id) -stretch else 0f
                        val size = when {
                            row.size == 2 -> Modifier.weight((1f + grow).coerceAtLeast(0.02f))
                            isWide -> Modifier.width(column * 2 + gap - (column + gap) * grow)
                            else -> Modifier.width(column + (column + gap) * grow)
                        }
                        if (row.size == 2 && 1f + grow < 0.1f) return@forEachIndexed
                        // A narrow tile grows away from its column: the left one to the right, the right one to the left.
                        val outward = if (index == 0) 1f else -1f
                        val resize = if (!framed) Modifier else Modifier.pointerInput(reminder.id, isWide, index) {
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = {
                                    if (stretch > 0.5f) { setWide(reminder.id, !isWide); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                                    stretch = 0f
                                },
                                onDragCancel = { stretch = 0f }
                            ) { change, amount ->
                                change.consume()
                                dx += amount
                                stretch = ((if (isWide) abs(dx) else outward * dx) / span).coerceIn(0f, 1f)
                            }
                        }
                        ReminderTile(
                            reminder, places, isNext = reminder.id == next?.id, framed = framed, wide = isWide,
                            modifier = size.fillMaxHeight().then(resize),
                            open = { if (resizing != null) resizing = null else open(reminder) },
                            startResize = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); stretch = 0f; resizing = reminder.id },
                            toggleWide = { setWide(reminder.id, !isWide) }
                        )
                    }
                }
            }
            if (items.isNotEmpty()) item {
                Text(
                    if (resizing != null) "Drag the frame sideways to resize. Tap a tile when you're done." else "Hold a tile to make it wider or narrower.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
            if (items.size > 1) item { DeleteAll("Delete all ${items.size} active reminders?", deleteAll) }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ReminderTile(
    reminder: ReminderEntity, places: List<PlaceEntity>, isNext: Boolean, framed: Boolean, wide: Boolean, modifier: Modifier,
    open: () -> Unit, startResize: () -> Unit, toggleWide: () -> Unit
) {
    val off = reminder.status == ReminderEntity.STATUS_PAUSED
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier.alpha(if (off) 0.65f else 1f).clip(shape)
            .background(if (isNext) Pinky.Sunny else if (reminder.repeat != null) Pinky.Rose else Color.White)
            .then(if (framed) Modifier.border(3.dp, Pinky.Ink, shape) else Modifier)
            .combinedClickable(role = Role.Button, onClickLabel = "Open", onClick = open, onLongClickLabel = "Resize", onLongClick = startResize)
            .semantics { customActions = listOf(CustomAccessibilityAction(if (wide) "Make narrow" else "Make wide") { toggleWide(); true }) }
            .heightIn(min = 150.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(reminder.icon(places), contentDescription = null, tint = Pinky.Ink, modifier = Modifier.size(18.dp))
                Text(reminder.shortWhen(places), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Pinky.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(reminder.title, style = MaterialTheme.typography.titleMedium, color = Pinky.Ink, maxLines = if (wide) 2 else 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            val about = when {
                off -> "Switched off"
                reminder.status == ReminderEntity.STATUS_SNOOZED -> "Snoozed"
                reminder.contact.isNotBlank() -> "To ${reminder.contact}"
                else -> "Just for you"
            }
            Text(about, style = MaterialTheme.typography.labelMedium, color = Pinky.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // The handles on the frame's sides, like a widget being resized.
        if (framed) listOf(Alignment.CenterStart, Alignment.CenterEnd).forEach { side ->
            Box(Modifier.align(side).padding(horizontal = 4.dp).size(width = 8.dp, height = 36.dp).clip(RoundedCornerShape(4.dp)).background(Pinky.Ink))
        }
    }
}

/** An active reminder's details: its original message, on/off for repeating ones, notification or alarm, Edit and Delete. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ReminderSheet(
    reminder: ReminderEntity, places: List<PlaceEntity>, close: () -> Unit, toggleAlarm: (ReminderEntity, Boolean) -> Unit,
    switchRepeating: (ReminderEntity, Boolean) -> Unit, edit: () -> Unit, delete: () -> Unit
) = ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(reminder.icon(places), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(reminder.whenText(places), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(reminder.title, style = MaterialTheme.typography.headlineSmall)
        if (reminder.contact.isNotBlank()) Text("To ${reminder.contact}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Only shown once it has been renamed; reminders made in the app have no WhatsApp message.
        if (reminder.title != reminder.message && reminder.matchedPhrase != ReminderEntity.MADE_IN_APP) {
            Text("You wrote: \u201C${reminder.message}\u201D", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (reminder.status == ReminderEntity.STATUS_WAITING_FOR_PLACE) {
            Text("If you're there now, it waits for your next visit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (reminder.repeat != null) {
            val off = reminder.status == ReminderEntity.STATUS_PAUSED
            SettingRow(
                if (off) "Switched off" else "Repeats",
                if (off) "Switch it on to be reminded again" else (if (reminder.status == ReminderEntity.STATUS_SNOOZED) "Snoozed until " else "Next: ") + formatReminderTime(reminder.reminderAtEpochMillis)
            ) { Switch(checked = !off, onCheckedChange = { switchRepeating(reminder, it) }) }
        }
        Choices(listOf(false to "Notification", true to "Alarm"), reminder.alarm, { if (it != reminder.alarm) toggleAlarm(reminder, it) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PinkButton("Edit", edit, Modifier.weight(1f))
            SoftButton("Delete", delete, Modifier.weight(1f), danger = true)
        }
    }
}

@Composable
private fun FalseAlarmsTab(
    items: List<ReminderEntity>,
    missed: List<ReminderEntity>,
    restore: (ReminderEntity) -> Unit,
    delete: (ReminderEntity) -> Unit,
    deleteAll: () -> Unit,
    export: (List<ReminderEntity>) -> Unit,
    contribute: (List<ReminderEntity>) -> Unit,
    addMissed: () -> Unit
) {
    var confirmExport by remember { mutableStateOf(false) }
    val all = items + missed
    val summary = listOf(items.size to "false alarm", missed.size to "missed promise").filter { it.first > 0 }
        .joinToString(" and ") { (count, name) -> if (count == 1) "1 $name" else "$count ${name}s" }
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
        // The opposite mistake first, with its button: promises it didn't catch.
        item { SectionTitle("Missed promises", if (missed.isEmpty()) "Did it miss one? Paste the message: you get the reminder, and it's kept here as an example." else "Promises it didn't catch. The reminders are on the other tabs; deleting one here doesn't remove its reminder.") }
        item { SoftButton("Paste a missed promise", addMissed, Modifier.fillMaxWidth(), color = Color.White) }
        items(missed, key = { it.id }) { example ->
            PinkyCard(spacing = 4) {
                Text("\u201C${example.message}\u201D", style = MaterialTheme.typography.titleMedium)
                if (example.contact.isNotBlank()) Text("To ${example.contact}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SoftButton("Delete", { delete(example) }, Modifier.padding(top = 6.dp))
            }
        }
        item { SectionTitle("False alarms", if (items.isEmpty()) "" else "Messages you said weren't promises.") }
        if (items.isEmpty()) {
            item { Empty("No false alarms", "When a suggestion isn't really a promise, tap Skip, then Not a promise. It moves here.") }
        }
        items(items, key = { it.id }) { reminder ->
            PinkyCard(spacing = 4) {
                Text("\u201C${reminder.message}\u201D", style = MaterialTheme.typography.titleMedium)
                val to = if (reminder.contact.isBlank()) "" else "To ${reminder.contact}. "
                Text(
                    to + "Flagged by " + if (reminder.matchedPhrase.startsWith("semantic AI")) "the AI model, ${reminder.matchedPhrase.substringAfter("semantic AI").trim()}" else "the phrase \"${reminder.matchedPhrase}\"",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    SoftButton("It was a promise", { restore(reminder) })
                    SoftButton("Delete", { delete(reminder) })
                }
            }
        }
        if (all.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Both lists stay on this phone unless you export them, which helps improve detection for everyone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PinkButton("Export", { confirmExport = true }, Modifier.fillMaxWidth())
                DeleteAll("Delete $summary?", deleteAll)
            }
        }
    }
    if (confirmExport) {
        AlertDialog(
            onDismissRequest = { confirmExport = false },
            title = { Text("Share $summary?") },
            text = {
                Text(
                    "Only the text of these messages is shared, never contact names. Check them for anything private " +
                        "(names, numbers, addresses) and delete those first: what you post on GitHub is public.\n\n" +
                        "Easiest: tap Copy & open GitHub form. Your browser opens a form; long-press the box, tap Paste, " +
                        "then Submit. You need a free GitHub account.\n\nOr tap Share file to send the file some other way."
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { confirmExport = false; contribute(all) }) { Text("Copy & open GitHub form") }
                    TextButton(onClick = { confirmExport = false; export(all) }) { Text("Share file") }
                    TextButton(onClick = { confirmExport = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String, text: String) = Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Empty(title: String, text: String) = PinkyCard(spacing = 4) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A quiet "Delete all" at the end of a list, which always asks first. */
@Composable
private fun DeleteAll(question: String, deleteAll: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = { asking = true }) { Text("Delete all", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(question) },
        text = { Text("This permanently removes them and their messages from your phone, and cancels any alarms.") },
        confirmButton = { TextButton(onClick = { asking = false; deleteAll() }) { Text("Delete all", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } }
    )
}

private val ReminderEntity.waitsForPlace get() =
    placeId != 0L && (status == ReminderEntity.STATUS_PENDING_CONFIRMATION || status == ReminderEntity.STATUS_WAITING_FOR_PLACE)

private fun ReminderEntity.placeName(places: List<PlaceEntity>): String? = if (waitsForPlace) places.firstOrNull { it.id == placeId }?.name else null

private fun ReminderEntity.icon(places: List<PlaceEntity>): ImageVector {
    val place = placeName(places)
    return when {
        place != null -> PinkyIcons.forPlace(place)
        waitsForPlace && placeId == ReminderEntity.HERE -> PinkyIcons.Pin
        repeat != null -> PinkyIcons.Repeat
        alarm -> PinkyIcons.Bell
        else -> PinkyIcons.Clock
    }
}

/** "When you reach Home", "When you leave here", "Every day at 9:00 PM", "Tomorrow at 10 AM". */
private fun ReminderEntity.whenText(places: List<PlaceEntity>): String {
    val place = if (waitsForPlace) placeWhen(placeName(places)) else null
    // A later start ("kal office pahunch ke") is stored as that day's midnight.
    if (place != null) return place.replaceFirstChar { it.uppercase() } + if (reminderAtEpochMillis > System.currentTimeMillis()) ", from " + day(reminderAtEpochMillis).replaceFirstChar { it.lowercase() } else ""
    return repeat?.describe() ?: (day(reminderAtEpochMillis) + " at " + clock(reminderAtEpochMillis))
}

/** The same, short enough for a tile: "Home", "Tomorrow, 10 AM". */
private fun ReminderEntity.shortWhen(places: List<PlaceEntity>): String = (if (waitsForPlace) placeShort(placeName(places)) else null) ?: "${day(reminderAtEpochMillis)}, ${clock(reminderAtEpochMillis)}"

/** "Today", "Tomorrow", "Fri" within a week, "22 Dec", or "7 Dec 2027". */
private fun day(epochMillis: Long): String {
    val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> "Today"
        date == today.plusDays(1) -> "Tomorrow"
        date == today.minusDays(1) -> "Yesterday"
        date.isAfter(today) && date.isBefore(today.plusDays(7)) -> DateTimeFormatter.ofPattern("EEE", Locale.getDefault()).format(date)
        else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yyyy", Locale.getDefault()).format(date)
    }
}

private fun clock(epochMillis: Long): String {
    val time = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    return DateTimeFormatter.ofPattern(if (time.minute == 0) "h a" else "h:mm a", Locale.getDefault()).format(time)
}

private fun formatReminderTime(epochMillis: Long): String = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
