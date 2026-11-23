package com.safedrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.system.Feature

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

/** Main screen: what is off because a permission is missing, in red, with a fix button each (SPEC 5). */
@Composable
fun MissingPermissionsBar(missing: List<Feature>, onFix: (Feature) -> Unit) {
    if (missing.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF4A1C1C)).padding(12.dp).testTag("missingPermissions"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (feature in missing) {
            val text = featureText(feature)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${text.whenOff} (${text.title})", color = Color(0xFFFFCDD2), fontSize = 18.sp, modifier = Modifier.weight(1f))
                Button(onClick = { onFix(feature) }, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text("לתקן", fontSize = 18.sp)
                }
            }
        }
    }
}

/** Wizard: one permission with its reason, and a grant button or a check mark. */
@Composable
fun PermissionRow(feature: Feature, granted: Boolean, onGrant: () -> Unit) {
    val text = featureText(feature)
    Column(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF1E272C)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text.title + if (granted) "  ✓" else "", color = Color.White, fontSize = 22.sp)
        Text(text.why, color = Color(0xFFB0BEC5), fontSize = 18.sp)
        if (!granted) {
            Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
                Text("לאשר", fontSize = 20.sp)
            }
        }
    }
}
