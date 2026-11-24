package com.safedrive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.safedrive.system.Feature
import com.safedrive.ui.components.HintText
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.PrimaryButton
import com.safedrive.ui.components.SecondaryButton
import com.safedrive.ui.theme.Night

/** Short name and one-sentence reason for each permission (security rule 6: explain before asking). */
data class FeatureText(val title: String, val why: String, val whenOff: String)

fun featureText(feature: Feature): FeatureText = when (feature) {
    Feature.LISTEN -> FeatureText(
        "מיקרופון",
        "כדי לשמוע \"כן\", \"שלח\" והכתבה. SafeDrive מקשיבה רק אחרי צפצוף או לחיצה, והקול לא נשמר.",
        "אין הקשבה",
    )
    Feature.READ_MESSAGES -> FeatureText(
        "גישה להתראות",
        "כדי לקרוא לך הודעות WhatsApp ו-SMS בזמן נהיגה. תוכן ההודעות לא נשמר.",
        "הודעות לא מוקראות",
    )
    Feature.CAR_DETECTION -> FeatureText(
        "Bluetooth",
        "כדי להפעיל את מצב הנהיגה לבד כשהרכב מתחבר. בלי זה מפעילים ידנית.",
        "אין זיהוי רכב",
    )
    Feature.ONGOING_NOTIFICATION -> FeatureText(
        "התראה קבועה",
        "כדי שתמיד תראה שמצב הנהיגה פעיל ותוכל לכבות אותו מההתראה.",
        "אין התראה קבועה",
    )
}

/** What is off because a permission is missing, in red, with a fix button each (settings screen). */
@Composable
fun MissingPermissionsBar(missing: List<Feature>, onFix: (Feature) -> Unit) {
    if (missing.isEmpty()) return
    NightCard(Modifier.testTag("missingPermissions")) {
        for (feature in missing) {
            val text = featureText(feature)
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${text.whenOff} (${text.title})",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Night.Danger,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                SecondaryButton("לתקן", { onFix(feature) }, height = 48.dp)
            }
        }
    }
}

/** Wizard: one permission with its reason, and a grant button or a check mark. */
@Composable
fun PermissionRow(feature: Feature, granted: Boolean, onGrant: () -> Unit) {
    val text = featureText(feature)
    NightCard {
        Text(
            text.title + if (granted) "  ✓" else "",
            style = MaterialTheme.typography.titleLarge,
            color = if (granted) Night.Accent else Night.Text,
        )
        HintText(text.why)
        if (!granted) PrimaryButton("לאשר", onGrant, modifier = Modifier.fillMaxWidth())
    }
}
