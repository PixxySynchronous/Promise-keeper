package com.satyam.whatsappbot

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.net.Uri
import android.os.CancellationSignal
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.satyam.whatsappbot.data.PlaceEntity
import com.satyam.whatsappbot.domain.Coordinates
import kotlin.math.roundToInt

/** Location permissions, read again whenever the app comes back to the front. */
data class LocationStatus(val allowed: Boolean, val allTheTime: Boolean, val switchedOn: Boolean) {
    val ready get() = allTheTime && switchedOn
}

fun readLocationStatus(context: Context) = LocationStatus(
    allowed = PlaceWatcher.hasLocation(context),
    allTheTime = PlaceWatcher.hasBackgroundLocation(context),
    switchedOn = context.getSystemService(LocationManager::class.java).isLocationEnabled
)

/** Saved places (Gym, Home, Office…) for "once I reach gym" reminders, and the location permission they need. */
@Composable
fun PlacesScreen(
    places: List<PlaceEntity>,
    /** Reminders waiting for each place, by its id. */
    waiting: Map<Long, Int>,
    status: LocationStatus,
    refreshStatus: () -> Unit,
    save: (PlaceEntity) -> Unit,
    delete: (PlaceEntity) -> Unit,
    back: () -> Unit
) {
    var editing by remember { mutableStateOf<PlaceEntity?>(null) }
    var deleting by remember { mutableStateOf<PlaceEntity?>(null) }
    Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
        ScreenTitle("Places", back)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Save a place, then write \"I'll do it once I reach gym\" or \"ghar pahunch ke karunga\". You're reminded when you get there. Leaving works too: \"I'll call when I leave office\".",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!status.ready) LocationCard(status, refreshStatus)
            places.forEach { place ->
                PinkyCard(onClick = { editing = place }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Pinky.Petal), contentAlignment = Alignment.Center) {
                            Icon(PinkyIcons.forPlace(place.name), contentDescription = null, tint = Pinky.Ink)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(place.name, style = MaterialTheme.typography.titleMedium)
                            val count = when (val n = waiting[place.id] ?: 0) { 0 -> "Within"; 1 -> "1 reminder, within"; else -> "$n reminders, within" }
                            Text("$count ${place.radiusMeters}\u00A0m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SoftButton("Edit", { editing = place })
                    }
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Your places and location stay on this phone. Location is checked only while a reminder is waiting for a place, and a notification shows when that's happening.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PinkButton("Add a place", { editing = PlaceEntity(name = "", latitude = Double.NaN, longitude = Double.NaN) }, Modifier.fillMaxWidth(), big = true)
        }
    }
    editing?.let { place ->
        PlaceDialog(place, places, status, refreshStatus, save = { save(it); editing = null }, delete = { deleting = place; editing = null }, cancel = { editing = null })
    }
    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${place.name}?") },
            text = { Text("Reminders waiting for ${place.name} move to To review, so you can give them a time.") },
            confirmButton = { TextButton(onClick = { delete(place); deleting = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

/** One step at a time, because Android only offers "Allow all the time" after location itself is allowed. */
@Composable
private fun LocationCard(status: LocationStatus, refreshStatus: () -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refused = it[Manifest.permission.ACCESS_FINE_LOCATION] != true
        refreshStatus()
    }
    val askAllTheTime = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        refreshStatus()
    }
    val (title, text) = when {
        !status.allowed -> "Allow location" to "Choose Precise and While using the app."
        !status.allTheTime -> "Allow all the time" to "You usually arrive with the app closed, so Android needs you to choose Allow all the time. It's still only used while a reminder is waiting for a place."
        else -> "Location is off" to "Turn on your phone's Location so reminders can tell when you arrive."
    }
    PinkyCard(color = Pinky.Sunny, spacing = 10) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                when {
                    status.allTheTime -> context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    // After refusals Android stops asking, so go to the app's settings instead.
                    refused -> context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                    !status.allowed -> askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    else -> askAllTheTime.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }) { Text(if (refused && !status.allTheTime) "Open app info → Permissions → Location" else title.replace("Location is off", "Open location settings")) }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PlaceDialog(place: PlaceEntity, others: List<PlaceEntity>, status: LocationStatus, refreshStatus: () -> Unit, save: (PlaceEntity) -> Unit, delete: () -> Unit, cancel: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(place.name) }
    var spot by remember { mutableStateOf(if (place.latitude.isNaN()) null else place.latitude to place.longitude) }
    var message by remember { mutableStateOf(if (place.latitude.isNaN()) "" else "Location saved.") }
    var pasted by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf(place.radiusMeters) }
    var search by remember { mutableStateOf<CancellationSignal?>(null) }
    DisposableEffect(Unit) { onDispose { search?.cancel() } }

    fun useCurrentLocation() {
        message = "Finding where you are…"
        search?.cancel()
        search = currentLocation(context) { found ->
            search = null
            if (found == null) {
                message = "Couldn't find your location. Check that Location is on, and try near a window."
            } else {
                spot = found.latitude to found.longitude
                message = "Got it, accurate to about ${found.accuracy.roundToInt()} m."
                if (found.accuracy > radius) message += " That's rough: try again near a window or outside."
            }
        }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshStatus()
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) useCurrentLocation() else message = "Allow precise location, or paste the location below."
    }
    val taken = others.any { it.id != place.id && it.name.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(if (place.id == 0L) "Add a place" else "Edit place") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name, as you'd write it in a message") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Home", "Office", "Gym", "College").filter { option -> others.none { it.name.equals(option, ignoreCase = true) } }
                        .forEach { option -> FilterChip(selected = name == option, onClick = { name = option }, label = { Text(option) }) }
                }
                if (taken) Text("You already have a place with this name.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Text("Where is it?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = {
                    if (status.allowed) useCurrentLocation()
                    else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, modifier = Modifier.fillMaxWidth()) { Text("I'm there now: use my location") }
                TextField(
                    value = pasted,
                    onValueChange = {
                        pasted = it
                        Coordinates.parse(it)?.let { found -> spot = found; message = "Location read from what you pasted." }
                    },
                    singleLine = true, label = { Text("Or paste its coordinates") }, placeholder = { Text("12.9716, 77.5946") }, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "In Google Maps, press and hold on the place. Copy the two numbers shown in the search bar and paste them here.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text("Remind me within", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100, 150, 300, 500).forEach { FilterChip(selected = radius == it, onClick = { radius = it }, label = { Text("$it m") }) }
                }
                if (place.id != 0L) SoftButton("Delete this place", delete, Modifier.fillMaxWidth(), danger = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { spot?.let { save(place.copy(name = name.trim(), latitude = it.first, longitude = it.second, radiusMeters = radius)) } },
                enabled = name.isNotBlank() && !taken && spot != null
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } }
    )
}

/** One precise fix from Android's own location service, or null if none arrives in time. Needs location permission. */
@SuppressLint("MissingPermission")
private fun currentLocation(context: Context, found: (Location?) -> Unit): CancellationSignal {
    val manager = context.getSystemService(LocationManager::class.java)
    val provider = if (LocationManager.FUSED_PROVIDER in manager.allProviders) LocationManager.FUSED_PROVIDER else LocationManager.GPS_PROVIDER
    val request = LocationRequest.Builder(0).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).setDurationMillis(30_000).build()
    return CancellationSignal().also { manager.getCurrentLocation(provider, request, it, context.mainExecutor, found) }
}
