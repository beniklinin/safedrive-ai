package com.safedrive.brain.records

import com.safedrive.brain.NoteStore
import com.safedrive.brain.Record
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Records in one JSON file in app-private storage (Beni's decision on #28: JSON, not Room, for the
 * MVP). Tens of records, so the whole list is rewritten on each change, atomically: write a temp
 * file, then move it over the real one, so a crash mid-write never leaves a half file.
 *
 * A file that can't be read is set aside as `<name>.corrupt` and the app starts empty instead of
 * crashing. Nothing here is logged (the text is the driver's own words, but logs stay content-free).
 */
class JsonRecordRepository(
    private val file: File,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : RecordRepository, NoteStore {

    @Serializable
    private data class FileFormat(val version: Int = 1, val records: List<StoredRecord> = emptyList())

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val state = MutableStateFlow(load())

    override val records: StateFlow<List<StoredRecord>> = state.asStateFlow()

    /** The voice flow saves through the NoteStore port. */
    override fun save(record: Record) {
        add(record)
    }

    override fun savedOn(day: java.time.LocalDate): List<Record> {
        val zone = java.time.ZoneId.systemDefault()
        return state.value
            .filter { java.time.Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() == day }
            .map { Record(it.type, it.text, it.time) }
    }

    @Synchronized
    override fun add(record: Record): StoredRecord {
        val stored = StoredRecord(newId(), record.type, record.text, record.time, now())
        write(listOf(stored) + state.value)
        return stored
    }

    @Synchronized
    override fun update(record: StoredRecord) {
        if (state.value.none { it.id == record.id }) return
        write(state.value.map { if (it.id == record.id) record else it })
    }

    @Synchronized
    override fun delete(id: String) {
        if (state.value.none { it.id == id }) return
        write(state.value.filterNot { it.id == id })
    }

    private fun load(): List<StoredRecord> {
        if (!file.exists()) return emptyList()
        return try {
            json.decodeFromString(FileFormat.serializer(), file.readText(Charsets.UTF_8)).records
                .sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            // Keep the bad file for inspection, start clean: never crash the app over it.
            file.renameTo(File(file.parentFile, file.name + ".corrupt"))
            emptyList()
        }
    }

    private fun write(list: List<StoredRecord>) {
        val sorted = list.sortedByDescending { it.createdAt }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(FileFormat.serializer(), FileFormat(records = sorted)), Charsets.UTF_8)
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        state.value = sorted
    }
}
