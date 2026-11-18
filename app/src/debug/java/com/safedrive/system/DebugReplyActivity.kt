package com.safedrive.system

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.contract.SafeDrive

private const val TEST_REPLY = "תשובת בדיקה מ-SafeDrive"

/**
 * DEBUG BUILD ONLY. Lists messages that can be replied to (sender and app, never the text) and
 * sends a fixed test reply. The tap is the explicit confirmation; this is a temporary exception
 * until voice confirmation exists (docs/DECISIONS.md, 2026-11-18).
 */
class DebugReplyActivity : ComponentActivity() {
    private var entries by mutableStateOf(emptyList<ReplyRegistry.Entry<ReplyTarget>>())
    private var status by mutableStateOf("")
    private var hasAccess by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SafeDrive.init(this)
        setContent {
            Column(
                Modifier.fillMaxSize().background(Color(0xFF121212)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("פאנל בדיקה (debug בלבד)", color = Color.White, fontSize = 22.sp)
                if (!hasAccess) {
                    Text("אין גישה להתראות. אשרו אותה מהאפליקציה הראשית.", color = Color(0xFFFF8A80))
                }
                OutlinedButton(onClick = ::refresh, modifier = Modifier.fillMaxWidth()) { Text("רענן") }
                if (status.isNotEmpty()) Text(status, color = Color(0xFFB2FF59), fontSize = 18.sp)
                if (entries.isEmpty()) {
                    Text("אין הודעות פעילות. שלחו הודעה מטלפון אחר ולחצו רענן.", color = Color.Gray)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(entries, key = { it.id }) { entry ->
                        Column(Modifier.fillMaxWidth().background(Color(0xFF263238)).padding(12.dp)) {
                            val kind = if (entry.isGroup) "קבוצה" else "פרטי"
                            Text("${entry.sender} · ${entry.app} · $kind", color = Color.White, fontSize = 18.sp)
                            Button(
                                onClick = { send(entry) },
                                enabled = !entry.isGroup,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
                            ) { Text("שלח תשובת בדיקה") }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        hasAccess = NotificationAccess.isGranted(this)
        entries = replyRegistry.active()
    }

    private fun send(entry: ReplyRegistry.Entry<ReplyTarget>) {
        val ok = SafeDrive.sender.sendReply(entry.id, TEST_REPLY)
        status = if (ok) "נשלח ל-${entry.sender}" else "השליחה נכשלה (פג תוקף או שההתראה נמחקה)"
        refresh()
    }
}
