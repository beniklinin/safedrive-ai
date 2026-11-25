package com.safedrive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.safedrive.ui.theme.Night

private val CardShape = RoundedCornerShape(24.dp)

/** Surface card: 24dp corners, subtle border, 20dp padding. */
@Composable
fun NightCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Night.Surface, CardShape)
            .border(1.dp, Night.Border, CardShape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Turquoise button with dark text. 56dp tall by default (64dp on the drive screen). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 56.dp,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CardShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Night.Accent,
            contentColor = Night.OnAccent,
            disabledContainerColor = Night.Border,
            disabledContentColor = Night.TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier.heightIn(min = height),
    ) { ButtonContent(text, icon) }
}

/** Surface button with a border, for the less important action. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 56.dp,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CardShape,
        border = BorderStroke(1.dp, if (enabled) Night.TextMuted else Night.Border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Night.Surface,
            contentColor = Night.Text,
            disabledContainerColor = Night.Surface,
            disabledContentColor = Night.TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier.heightIn(min = height),
    ) { ButtonContent(text, icon) }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge)
}

/** Pill chip with a turquoise dot, e.g. "מחובר לרכב". */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(Night.Surface, CircleShape)
            .border(1.dp, Night.Border, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(Night.Accent, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Night.Text)
    }
}

/**
 * One status line: icon, title and value. [ok] shows a turquoise check; otherwise the value is red
 * and [actionLabel] (e.g. "לתקן") is offered. [actionLabel] can also be shown when ok (e.g. "החלפה").
 */
@Composable
fun StatusRow(
    icon: ImageVector,
    title: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (ok) Night.Accent else Night.Danger, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Night.Text)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = if (ok) Night.TextMuted else Night.Danger)
        }
        if (actionLabel != null && onAction != null) {
            SecondaryButton(actionLabel, onAction, height = 48.dp)
        } else if (ok) {
            Icon(Icons.Filled.Check, contentDescription = "תקין", tint = Night.Accent, modifier = Modifier.size(24.dp))
        }
    }
}

/** A labelled switch, the whole row is the touch target. */
@Composable
fun NightSwitchRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Night.Text, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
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
}

@Composable
fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Night.Accent, modifier = Modifier.padding(top = 8.dp))

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Night.Text, modifier = modifier)

@Composable
fun HintText(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Night.TextMuted, modifier = modifier)
