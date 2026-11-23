package com.safedrive.brain.records

import com.safedrive.brain.Record
import com.safedrive.brain.RecordType
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The JSON records file (#28, Beni's choice over Room). Real files in a temp dir, no Android. */
class JsonRecordRepositoryTest {
    private lateinit var dir: File
    private lateinit var file: File
    private var t = 1_000L
    private var n = 0

    private fun repo() = JsonRecordRepository(file, now = { t }, newId = { "id${++n}" })

    @Before fun setUp() {
        dir = Files.createTempDirectory("records").toFile()
        file = File(dir, "records.json")
    }

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    @Test fun addsNewestFirstAndKeepsHebrew() {
        val r = repo()
        r.add(Record(RecordType.NOTE, "רעיון למשחק: שלב עם ברקים", null)); t = 2_000
        r.add(Record(RecordType.REMINDER, "להתקשר לחשמלאי", "2026-11-23T08:00"))
        assertEquals(listOf("להתקשר לחשמלאי", "רעיון למשחק: שלב עם ברקים"), r.records.value.map { it.text })
        assertEquals("2026-11-23T08:00", r.records.value.first().time)
    }

    @Test fun survivesAProcessRestart() {
        repo().apply {
            add(Record(RecordType.TASK, "חלב, לחם", null)); t = 2_000
            add(Record(RecordType.TRIP_LOG, "נסיעה ללקוח ברחובות", null))
        }
        val reloaded = repo()
        assertEquals(listOf("נסיעה ללקוח ברחובות", "חלב, לחם"), reloaded.records.value.map { it.text })
        assertEquals(RecordType.TASK, reloaded.records.value.last().type)
    }

    @Test fun updateAndDeleteArePersisted() {
        val r = repo()
        val task = r.add(Record(RecordType.TASK, "חלב", null))
        r.update(task.copy(text = "חלב ולחם", done = true))
        val other = r.add(Record(RecordType.NOTE, "פתק", null))
        r.delete(other.id)
        val reloaded = repo().records.value
        assertEquals(1, reloaded.size)
        assertEquals("חלב ולחם", reloaded.single().text)
        assertTrue(reloaded.single().done)
    }

    @Test fun unknownIdsAreIgnored() {
        val r = repo()
        r.add(Record(RecordType.NOTE, "פתק", null))
        r.update(StoredRecord("nope", RecordType.NOTE, "x", null, 0))
        r.delete("nope")
        assertEquals(listOf("פתק"), r.records.value.map { it.text })
    }

    @Test fun aCorruptFileIsSetAsideInsteadOfCrashing() {
        file.writeText("{ not json")
        val r = repo()
        assertTrue(r.records.value.isEmpty())
        assertTrue(File(dir, "records.json.corrupt").exists())
        r.add(Record(RecordType.NOTE, "מתחילים מחדש", null))
        assertEquals(listOf("מתחילים מחדש"), repo().records.value.map { it.text })
    }

    @Test fun writesAtomicallyAndLeavesNoTempFile() {
        val r = repo()
        repeat(5) { r.add(Record(RecordType.NOTE, "פתק $it", null)); t++ }
        assertFalse(File(dir, "records.json.tmp").exists())
        assertEquals(5, repo().records.value.size)
    }

    @Test fun theVoiceFlowSavesThroughTheNoteStorePort() {
        val r = repo()
        r.save(Record(RecordType.NOTE, "דרך הקול", null))
        assertEquals("דרך הקול", r.records.value.single().text)
    }

    @Test fun savedOnKeepsOnlyThatLocalDayNewestFirst() {
        val zone = java.time.ZoneId.systemDefault()
        fun at(iso: String) = java.time.LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli()
        val r = repo()
        t = at("2026-11-22T23:59"); r.add(Record(RecordType.NOTE, "אתמול", null))
        t = at("2026-11-23T08:00"); r.add(Record(RecordType.NOTE, "בוקר", null))
        t = at("2026-11-23T18:00"); r.add(Record(RecordType.TASK, "ערב", null))
        t = at("2026-11-24T00:01"); r.add(Record(RecordType.NOTE, "מחר", null))
        assertEquals(listOf("ערב", "בוקר"), r.savedOn(java.time.LocalDate.of(2026, 11, 23)).map { it.text })
    }

    @Test fun observersSeeEveryChange() {
        val r = repo()
        val seen = mutableListOf<Int>()
        seen += r.records.value.size
        r.add(Record(RecordType.NOTE, "א", null)); seen += r.records.value.size
        r.delete(r.records.value.single().id); seen += r.records.value.size
        assertEquals(listOf(0, 1, 0), seen)
    }
}
