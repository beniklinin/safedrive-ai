package com.safedrive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.safedrive.system.Feature
import com.safedrive.system.PermissionState
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.StatusRow
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightIcons

/** Main screen (SPEC 5): logo, Drive Mode card, status, "my records" and settings. Stateless, so it can be tested. */
@Composable
fun MainScreen(
    driveOn: Boolean,
    carName: String?,
    perms: PermissionState,
    onToggle: (Boolean) -> Unit,
    onOpenDrive: () -> Unit,
    onChooseCar: () -> Unit,
    onFix: (Feature) -> Unit,
    onSettings: () -> Unit,
    onRecords: () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppLogo()
        DriveModeCard(on = driveOn, onToggle = onToggle, onOpenDrive = onOpenDrive)

        NightCard(Modifier.testTag("statusCard")) {
            Text("סטטוס", style = MaterialTheme.typography.titleLarge, color = Night.Text)
            StatusRow(
                icon = NightIcons.Car,
                title = "רכב",
                value = carName ?: "לא נבחר רכב",
                ok = carName != null,
                actionLabel = if (carName == null) "בחירת רכב" else "החלפה",
                onAction = onChooseCar,
            )
            PermissionStatus(NightIcons.Mic, Feature.LISTEN, perms.mic, onFix)
            PermissionStatus(Icons.Filled.Notifications, Feature.READ_MESSAGES, perms.notificationAccess, onFix)
            // Shown only when missing, so the card stays short but nothing that is off goes unnoticed.
            if (!perms.bluetooth) PermissionStatus(Icons.Filled.Warning, Feature.CAR_DETECTION, false, onFix)
            if (!perms.postNotifications) PermissionStatus(Icons.Filled.Warning, Feature.ONGOING_NOTIFICATION, false, onFix)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // "My records" (ui/records/, #28 step 3): only when the car is stopped (SPEC 2.7).
            NavCard(
                Icons.AutoMirrored.Filled.List,
                "הרשומות שלי",
                if (driveOn) "כשהרכב עומד" else "פתקים, תזכורות, משימות",
                onClick = if (driveOn) null else onRecords,
                modifier = Modifier.weight(1f),
            )
            NavCard(Icons.Filled.Settings, "הגדרות", "רכב, אפליקציות, פרטיות", onClick = onSettings, modifier = Modifier.weight(1f))
        }

        Text(
            "שום הודעה לא נשלחת בלי אישור שלך",
            style = MaterialTheme.typography.bodyMedium,
            color = Night.TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun PermissionStatus(icon: androidx.compose.ui.graphics.vector.ImageVector, feature: Feature, granted: Boolean, onFix: (Feature) -> Unit) {
    val text = featureText(feature)
    StatusRow(
        icon = icon,
        title = text.title,
        value = if (granted) "מאושר" else text.whenOff,
        ok = granted,
        actionLabel = if (granted) null else "לתקן",
        onAction = if (granted) null else ({ onFix(feature) }),
    )
}

/** A square-ish card that opens a screen; [onClick] null = not available yet (shown dimmed, not clickable). */
@Composable
private fun NavCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    NightCard(
        modifier
            .heightIn(min = 120.dp)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = title, onClick = onClick) else Modifier),
    ) {
        val color = if (onClick != null) Night.Accent else Night.TextMuted
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (onClick != null) Night.Text else Night.TextMuted)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Night.TextMuted, textAlign = TextAlign.Start)
    }
}
