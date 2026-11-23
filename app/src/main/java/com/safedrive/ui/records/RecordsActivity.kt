package com.safedrive.ui.records

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.brain.RecordType
import com.safedrive.brain.records.RecordSection
import com.safedrive.brain.records.Records
import com.safedrive.brain.records.RecordsView
import com.safedrive.brain.records.StoredRecord
import com.safedrive.system.DriveModeController
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * "הרשומות שלי" (SPEC 2.7, #28 step 3): the driver's dictated notes, reminders, tasks and trip log.
 * Shown only when Drive Mode is off ("מוצגים רק כשהרכב עומד"); if it turns on while open, the list
 * is hidden. Edit, delete, tick tasks off, export a reminder to the calendar, share a list.
 * Nothing here is logged (it is the driver's own text).
 */
class RecordsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DriveModeController.init(this)
        val repo = Records.repository(applicationContext.filesDir)
        setContent {
            val drive by DriveModeController.state.collectAsState()
            val records by repo.records.collectAsState()
            var editing by remember { mutableStateOf<StoredRecord?>(null) }
            var deleting by remember { mutableStateOf<StoredRecord?>(null) }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                if (drive.on) {
                    DrivingBlock()
                } else {
                    RecordsContent(
                        sections = RecordsView.sections(records),
                        today = LocalDate.now(),
                        onToggleDone = { repo.update(it.copy(done = !it.done)) },
                        onEdit = { editing = it },
                        onDelete = { deleting = it },
                        onCalendar = ::addToCalendar,
                        onShare = ::share,
                    )
                }
                editing?.let { r ->
                    EditRecordDialog(
                        record = r,
                        onSave = { text, time -> repo.update(r.copy(text = text, time = time)); editing = null },
                        onDismiss = { editing = null },
                    )
                }
                deleting?.let { r ->
                    AlertDialog(
                        onDismissRequest = { deleting = null },
                        title = { Text("למחוק את הרשומה?") },
                        text = { Text(r.text, fontSize = 18.sp) },
                        confirmButton = {
                            TextButton(onClick = { repo.delete(r.id); deleting = null }, modifier = Modifier.testTag("confirmDelete")) {
                                Text("למחוק", fontSize = 18.sp, color = Color(0xFFE57373))
                            }
                        },
                        dismissButton = { TextButton(onClick = { deleting = null }) { Text("ביטול", fontSize = 18.sp) } },
                    )
                }
            }
        }
    }

    /** Opens the user's calendar app with the reminder filled in (no calendar permission needed). */
    private fun addToCalendar(r: StoredRecord) {
        val start = RecordsView.parse(r.time)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, r.text)
        if (start != null) {
            intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 15 * 60_000L)
        }
        open(intent, "לא נמצאה אפליקציית יומן.")
    }

    /** Share sheet with the whole section as text (e.g. a shopping list to WhatsApp or Keep). */
    private fun share(section: RecordSection) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, RecordsView.shareText(section, LocalDate.now()))
        open(Intent.createChooser(send, section.title), "אין אפליקציה לשיתוף.")
    }

    private fun open(intent: Intent, failure: String) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, failure, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun DrivingBlock() {
    Box(Modifier.fillMaxSize().background(Color(0xFF121212)).padding(24.dp).testTag("recordsDrivingBlock"), contentAlignment = Alignment.Center) {
        Text("הרשומות זמינות כשהרכב עומד.", color = Color.White, fontSize = 22.sp)
    }
}

@Composable
fun RecordsContent(
    sections: List<RecordSection>,
    today: LocalDate,
    onToggleDone: (StoredRecord) -> Unit,
    onEdit: (StoredRecord) -> Unit,
    onDelete: (StoredRecord) -> Unit,
    onCalendar: (StoredRecord) -> Unit,
    onShare: (RecordSection) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF121212)).padding(16.dp).testTag("recordsList"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("הרשומות שלי", color = Color.White, fontSize = 28.sp) }
        if (sections.isEmpty()) {
            item { Text("עוד אין רשומות. אפשר לומר \"תרשום\" בזמן נסיעה.", color = Color(0xFFB0BEC5), fontSize = 18.sp) }
        }
        sections.forEach { section ->
            item(key = "h-${section.type}") {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(section.title, color = Color(0xFF90CAF9), fontSize = 20.sp)
                    TextButton(onClick = { onShare(section) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("שיתוף", fontSize = 16.sp) }
                }
            }
            items(section.items, key = { it.id }) { r -> RecordRow(r, today, onToggleDone, onEdit, onDelete, onCalendar) }
        }
    }
}

@Composable
private fun RecordRow(
    r: StoredRecord,
    today: LocalDate,
    onToggleDone: (StoredRecord) -> Unit,
    onEdit: (StoredRecord) -> Unit,
    onDelete: (StoredRecord) -> Unit,
    onCalendar: (StoredRecord) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF1E1E1E)).padding(12.dp).testTag("record-${r.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.type == RecordType.TASK) {
                Checkbox(checked = r.done, onCheckedChange = { onToggleDone(r) }, modifier = Modifier.testTag("done-${r.id}"))
            }
            Column(Modifier.weight(1f)) {
                Text(r.text, color = if (r.done) Color(0xFF78909C) else Color.White, fontSize = 18.sp)
                RecordsView.timeLabel(r.time, today).takeIf { it.isNotEmpty() }?.let {
                    Text(it, color = Color(0xFFB0BEC5), fontSize = 16.sp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { onEdit(r) }, modifier = Modifier.heightIn(min = 48.dp).testTag("edit-${r.id}")) { Text("עריכה", fontSize = 16.sp) }
            TextButton(onClick = { onDelete(r) }, modifier = Modifier.heightIn(min = 48.dp).testTag("delete-${r.id}")) { Text("מחיקה", fontSize = 16.sp) }
            if (r.type == RecordType.REMINDER && r.time != null) {
                TextButton(onClick = { onCalendar(r) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("ליומן", fontSize = 16.sp) }
            }
        }
    }
}

/** Edit the text; for a reminder also its date and time (platform pickers). */
@Composable
fun EditRecordDialog(record: StoredRecord, onSave: (text: String, time: String?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(record.text) }
    var time by remember { mutableStateOf(record.time) }
    val context = LocalContext.current
    val today = LocalDate.now()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("עריכה") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth().testTag("editText"))
                if (record.type == RecordType.REMINDER) {
                    TextButton(onClick = {
                        val start = RecordsView.parse(time) ?: LocalDateTime.now().plusHours(1).withMinute(0)
                        DatePickerDialog(context, { _, y, m, d ->
                            TimePickerDialog(context, { _, h, min ->
                                time = RecordsView.iso(LocalDateTime.of(y, m + 1, d, h, min))
                            }, start.hour, start.minute, true).show()
                        }, start.year, start.monthValue - 1, start.dayOfMonth).show()
                    }) {
                        Text(RecordsView.timeLabel(time, today).ifEmpty { "בחירת זמן" }, fontSize = 18.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onSave(text.trim(), time) }, modifier = Modifier.testTag("saveEdit")) {
                Text("שמירה", fontSize = 18.sp)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול", fontSize = 18.sp) } },
    )
}
