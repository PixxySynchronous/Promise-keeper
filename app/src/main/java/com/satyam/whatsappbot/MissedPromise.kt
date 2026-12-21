package com.satyam.whatsappbot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp

/**
 * For a promise Promise Keeper didn't catch: the user pastes the message, and it's read like a sent one (time, repeat,
 * place) into To review. It's also kept as an example of a missed promise, like false alarms are, to improve detection.
 */
@Composable
fun MissedPromiseDialog(add: (message: String, contact: String) -> Unit, close: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    // The clipboard is only read when the user taps Paste, never on its own.
    var message by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add a missed promise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Copy the message in WhatsApp (long-press it, then Copy) and paste it here. It goes to To review, with the time or place it mentions, and stays on False alarms as an example.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = message, onValueChange = { message = it.take(MAX_LENGTH) }, label = { Text("Message") }, minLines = 2, maxLines = 5,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)
                )
                if (message.isBlank()) SoftButton("Paste", { message = clipboard.getText()?.text?.trim().orEmpty().take(MAX_LENGTH) })
                OutlinedTextField(
                    value = contact, onValueChange = { contact = it.take(80) }, label = { Text("Sent to (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)
                )
            }
        },
        confirmButton = { TextButton(onClick = { add(message.trim(), contact.trim()); close() }, enabled = message.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } }
    )
}

private const val MAX_LENGTH = 1000
