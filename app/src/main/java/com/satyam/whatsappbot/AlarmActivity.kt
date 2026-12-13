package com.satyam.whatsappbot

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.satyam.whatsappbot.data.ReminderEntity
import com.satyam.whatsappbot.data.ReminderRepository
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Full-screen alarm shown over the lock screen when a reminder set to "Alarm" goes off. The sound comes from the
 * insistent alarm notification; The buttons send the same actions as the notifications' own, which silence it.
 */
class AlarmActivity : ComponentActivity() {
    private var reminder by mutableStateOf<ReminderEntity?>(null)
    private var arrivedAt by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        MainActivity.alarmOpened()
        load(intent)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            PromiseKeeperTheme {
                val pinkies = remember { Animatable(HOOKED) }
                var kept by remember { mutableStateOf(false) }
                // Kept: the pinkies shake once, then the screen closes.
                LaunchedEffect(kept) {
                    if (!kept) return@LaunchedEffect
                    pinkies.animateTo(SHAKEN, tween(650, easing = LinearEasing))
                    finish()
                }
                Column(
                    modifier = Modifier.fillMaxSize().background(Pinky.Pink).systemBarsPadding().padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        arrivedAt?.let { "You're at $it!" } ?: LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())),
                        style = MaterialTheme.typography.displayMedium, color = Color.White
                    )
                    val to = reminder?.contact.orEmpty()
                    Text(if (to.isBlank()) "You promised yourself:" else "You promised $to:", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    PinkyCard {
                        Text(reminder?.title.orEmpty(), style = MaterialTheme.typography.headlineMedium, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        reminder?.takeIf { it.title != it.message }?.let {
                            Text("\u201C${it.message}\u201D", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { PinkyPromise({ pinkies.value }, Modifier.size(200.dp).offset(y = 24.dp)) }
                    Button(
                        onClick = { if (!kept) { send(ReminderNotifications.ACTION_DONE); kept = true } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp), shape = RoundedCornerShape(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Pinky.Sunny, contentColor = Pinky.Ink)
                    ) { Text("Kept it", style = MaterialTheme.typography.headlineSmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SoftButton("In 10 min", { send(ReminderNotifications.ACTION_SNOOZE_SHORT); finish() }, Modifier.weight(1f).heightIn(min = 56.dp), color = Color.White)
                        SoftButton("In 1 hour", { send(ReminderNotifications.ACTION_SNOOZE); finish() }, Modifier.weight(1f).heightIn(min = 56.dp), color = Color.White)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        load(intent)
    }

    private fun load(intent: Intent) {
        val id = intent.getLongExtra(ReminderNotifications.EXTRA_REMINDER_ID, 0L)
        if (id == 0L) return finish()
        arrivedAt = intent.getStringExtra(ReminderNotifications.EXTRA_ARRIVED_AT)
        ReminderRepository(this).get(id) { found -> runOnUiThread { if (found == null) finish() else reminder = found } }
    }

    private fun send(action: String) {
        reminder?.let {
            sendBroadcast(Intent(this, ReminderActionReceiver::class.java).setAction(action).putExtra(ReminderNotifications.EXTRA_REMINDER_ID, it.id))
        }
    }
}
