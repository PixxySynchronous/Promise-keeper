package com.satyam.whatsappbot

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Every app with an icon, with a tick on the ones Promise Keeper switches itself off for. Ticking a bank app it didn't
 * find adds it; unticking one that works fine next to Promise Keeper removes it. [changed] gets the new payment names.
 */
@Composable
fun PaymentAppsDialog(dismiss: () -> Unit, changed: (List<String>) -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<PaymentApps.App>?>(null) }
    var search by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { PaymentApps.launchableApps(context) } }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Payment apps") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Promise Keeper switches itself off when you open a ticked app. Tick a bank or UPI app it missed.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search apps") }, singleLine = true)
                val list = apps
                if (list == null) {
                    Text("Finding your apps…", style = MaterialTheme.typography.bodySmall)
                } else {
                    val shown = list.filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(shown, key = { it.packageName }) { app ->
                            fun toggle() {
                                PaymentApps.setPayment(context, app.packageName, !app.payment)
                                apps = list.map { if (it.packageName == app.packageName) it.copy(payment = !it.payment) else it }
                                changed(apps!!.filter { it.payment }.map { it.name })
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = app.payment, onCheckedChange = { toggle() })
                                Text(app.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } }
    )
}
