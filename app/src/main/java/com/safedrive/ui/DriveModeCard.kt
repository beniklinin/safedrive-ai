package com.safedrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.safedrive.system.Car
import com.safedrive.ui.components.HintText
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.PrimaryButton
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightIcons

/** Main-screen Drive Mode card: one big switch and "open the drive screen". Stateless, so it is easy to test. */
@Composable
fun DriveModeCard(on: Boolean, onToggle: (Boolean) -> Unit, onOpenDrive: () -> Unit) {
    NightCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .toggleable(value = on, role = Role.Switch, onValueChange = onToggle)
                .testTag("driveModeSwitch"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (on) "מצב נהיגה פעיל" else "מצב נהיגה", style = MaterialTheme.typography.titleLarge, color = Night.Text)
                HintText(if (on) "ההודעות יוקראו לך בקול" else "נדלק לבד כשהרכב מתחבר")
            }
            Switch(
                checked = on,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Night.OnAccent,
                    checkedTrackColor = Night.Accent,
                    checkedBorderColor = Night.Accent,
                    uncheckedThumbColor = Night.TextMuted,
                    uncheckedTrackColor = Night.Bg,
                    uncheckedBorderColor = Night.TextMuted,
                ),
            )
        }
        PrimaryButton("פתח מסך נהיגה", onOpenDrive, icon = NightIcons.Car, modifier = Modifier.fillMaxWidth())
    }
}

/** Logo: a rounded turquoise square with sound waves. */
@Composable
fun AppLogo() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(56.dp).background(Night.Accent, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(NightIcons.Waves, contentDescription = null, tint = Night.OnAccent, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("SafeDrive", style = MaterialTheme.typography.headlineLarge, color = Night.Text)
            HintText("העוזר הקולי שלך לנהיגה")
        }
    }
}

/** Explanation shown before a system permission prompt (security rule 6). Colors and corners come from NightTheme. */
@Composable
fun PermissionExplainDialog(text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(confirm, style = MaterialTheme.typography.labelLarge, color = Night.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("לא עכשיו", style = MaterialTheme.typography.labelLarge, color = Night.TextMuted)
            }
        },
    )
}

/** Paired Bluetooth devices; the user taps the one that is their car. */
@Composable
fun CarPickerDialog(devices: List<Car>, onPick: (Car) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("איזה מכשיר הוא הרכב שלך?", style = MaterialTheme.typography.titleLarge) },
        text = {
            if (devices.isEmpty()) {
                Text("אין מכשירים מותאמים. חברו את הטלפון לרכב בהגדרות ה-Bluetooth ונסו שוב.", style = MaterialTheme.typography.bodyLarge)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(devices, key = { it.address }) { car ->
                        TextButton(
                            onClick = { onPick(car) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) { Text(car.name, style = MaterialTheme.typography.bodyLarge, color = Night.Text) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("סגור", style = MaterialTheme.typography.labelLarge, color = Night.Accent)
            }
        },
    )
}
