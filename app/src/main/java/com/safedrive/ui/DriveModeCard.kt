package com.safedrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.system.Car

/** Main-screen Drive Mode control: one big switch plus the chosen car. Stateless, so it is easy to test. */
@Composable
fun DriveModeCard(on: Boolean, carName: String?, onToggle: (Boolean) -> Unit, onChooseCar: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF1E272C)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .toggleable(value = on, role = Role.Switch, onValueChange = onToggle)
                .testTag("driveModeSwitch"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(if (on) "מצב נהיגה פעיל" else "מצב נהיגה", color = Color.White, fontSize = 24.sp)
            Switch(checked = on, onCheckedChange = null)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(carName?.let { "הרכב: $it" } ?: "לא נבחר רכב", color = Color(0xFFB0BEC5), fontSize = 18.sp)
            OutlinedButton(onClick = onChooseCar, modifier = Modifier.heightIn(min = 56.dp)) {
                Text("בחירת רכב", fontSize = 18.sp)
            }
        }
    }
}

/** Explanation shown before a system permission prompt (security rule 6). */
@Composable
fun PermissionExplainDialog(text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, fontSize = 18.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, fontSize = 18.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("לא עכשיו", fontSize = 18.sp) } },
    )
}

/** Paired Bluetooth devices; the user taps the one that is their car. */
@Composable
fun CarPickerDialog(devices: List<Car>, onPick: (Car) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("איזה מכשיר הוא הרכב שלך?") },
        text = {
            if (devices.isEmpty()) {
                Text("אין מכשירים מותאמים. חברו את הטלפון לרכב בהגדרות ה-Bluetooth ונסו שוב.", fontSize = 18.sp)
            } else {
                LazyColumn {
                    items(devices, key = { it.address }) { car ->
                        TextButton(
                            onClick = { onPick(car) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) { Text(car.name, fontSize = 18.sp) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגור") } },
    )
}
