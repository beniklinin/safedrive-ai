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
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.safedrive.brain.RecordType
import com.safedrive.brain.records.RecordSection
import com.safedrive.brain.records.Records
import com.safedrive.brain.records.RecordsView
import com.safedrive.brain.records.StoredRecord
import com.safedrive.system.DriveModeController
import com.safedrive.ui.components.HintText
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.SectionTitle
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * "הרשומות שלי" (SPEC 2.7, #28 step 3): the driver's dictated notes, reminders, tasks and trip log.
 * Shown only when Drive Mode is off ("מוצגים רק כשהרכב עומד"); if it turns on while open, the list
 * is hidden. Edit, delete, tick tasks off, export a reminder to the calendar, share a list.
 * Night design (ui/theme, ui/components). Nothing here is logged (it is the driver's own text).
 */
class RecordsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DriveModeController.init(this)
        val repo = Records.repository(applicationContext.filesDir)
        setContent {
            val drive by DriveModeController.state.collectAsState()
            val records by repo.records.collectAsState()
            NightTheme { // Night colors and type, RTL, clear of the system bars
                RecordsScreen(
                    driving = drive.on,
                    sections = RecordsView.sections(records),
                    today = LocalDate.now(),
                    onToggleDone = { repo.update(it.copy(done = !it.done)) },
                    onSave = { r, text, time -> repo.update(r.copy(text = text, time = time)) },
                    onDelete = { repo.delete(it.id) },
                    onCalendar = ::addToCalendar,
                    onShare = ::share,
                )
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

/**
 * The whole screen, stateless apart from which dialog is open. While [driving] nothing of a record
 * is shown: the list gives way to [DrivingBlock], and an open edit / delete dialog (which shows the
 * record's text) is closed, not just hidden, so it doesn't pop back when the car stops (Beni, #38).
 */
@Composable
fun RecordsScreen(
    driving: Boolean,
    sections: List<RecordSection>,
    today: LocalDate,
    onToggleDone: (StoredRecord) -> Unit,
    onSave: (record: StoredRecord, text: String, time: String?) -> Unit,
    onDelete: (StoredRecord) -> Unit,
    onCalendar: (StoredRecord) -> Unit,
    onShare: (RecordSection) -> Unit,
) {
    var editing by remember { mutableStateOf<StoredRecord?>(null) }
    var deleting by remember { mutableStateOf<StoredRecord?>(null) }
    // Driving: close any open dialog for good (not on screen meanwhile: the return below skips them).
    LaunchedEffect(driving) {
        if (driving) {
            editing = null
            deleting = null
        }
    }
    if (driving) {
        DrivingBlock()
        return
    }
    RecordsContent(
        sections = sections,
        today = today,
        onToggleDone = onToggleDone,
        onEdit = { editing = it },
        onDelete = { deleting = it },
        onCalendar = onCalendar,
        onShare = onShare,
    )
    editing?.let { r ->
        EditRecordDialog(
            record = r,
            onSave = { text, time -> onSave(r, text, time); editing = null },
            onDismiss = { editing = null },
        )
    }
    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("למחוק את הרשומה?") },
            text = { Text(r.text, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(
                    onClick = { onDelete(r); deleting = null },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirmDelete"),
                ) { ButtonLabel("למחוק", Night.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    ButtonLabel("ביטול", Night.TextMuted)
                }
            },
        )
    }
}

@Composable
fun DrivingBlock() {
    Box(Modifier.fillMaxSize().padding(20.dp).testTag("recordsDrivingBlock"), contentAlignment = Alignment.Center) {
        Text("הרשומות זמינות כשהרכב עומד.", style = MaterialTheme.typography.titleLarge, color = Night.Text)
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
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("recordsList"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                "הרשומות שלי",
                style = MaterialTheme.typography.headlineLarge,
                color = Night.Text,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
        if (sections.isEmpty()) {
            item { HintText("עוד אין רשומות. אפשר לומר \"תרשום\" בזמן נסיעה.") }
        }
        sections.forEach { section ->
            item(key = "h-${section.type}") {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionTitle(section.title)
                    ActionText("שיתוף", Night.Accent) { onShare(section) }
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
    NightCard(Modifier.fillMaxWidth().testTag("record-${r.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.type == RecordType.TASK) {
                Checkbox(
                    checked = r.done,
                    onCheckedChange = { onToggleDone(r) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = Night.Accent,
                        checkmarkColor = Night.OnAccent,
                        uncheckedColor = Night.TextMuted,
                    ),
                    modifier = Modifier.testTag("done-${r.id}"),
                )
            }
            Column(Modifier.weight(1f)) {
                // A done task is muted but still readable (TextMuted on Surface: 7.0).
                Text(r.text, style = MaterialTheme.typography.bodyLarge, color = if (r.done) Night.TextMuted else Night.Text)
                RecordsView.timeLabel(r.time, today).takeIf { it.isNotEmpty() }?.let { HintText(it) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ActionText("עריכה", Night.Accent, Modifier.testTag("edit-${r.id}")) { onEdit(r) }
            ActionText("מחיקה", Night.Danger, Modifier.testTag("delete-${r.id}")) { onDelete(r) }
            if (r.type == RecordType.REMINDER && r.time != null) {
                ActionText("ליומן", Night.Accent) { onCalendar(r) }
            }
        }
    }
}

/** A text action: 48dp touch target, Night colors. */
@Composable
private fun ActionText(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { ButtonLabel(text, color) }
}

@Composable
private fun ButtonLabel(text: String, color: Color) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = color)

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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().testTag("editText"),
                )
                if (record.type == RecordType.REMINDER) {
                    ActionText(RecordsView.timeLabel(time, today).ifEmpty { "בחירת זמן" }, Night.Accent) {
                        val start = RecordsView.parse(time) ?: LocalDateTime.now().plusHours(1).withMinute(0)
                        DatePickerDialog(context, { _, y, m, d ->
                            TimePickerDialog(context, { _, h, min ->
                                time = RecordsView.iso(LocalDateTime.of(y, m + 1, d, h, min))
                            }, start.hour, start.minute, true).show()
                        }, start.year, start.monthValue - 1, start.dayOfMonth).show()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onSave(text.trim(), time) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("saveEdit"),
            ) { ButtonLabel("שמירה", Night.Accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { ButtonLabel("ביטול", Night.TextMuted) }
        },
    )
}
