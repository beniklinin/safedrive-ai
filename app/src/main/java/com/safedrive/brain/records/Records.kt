package com.safedrive.brain.records

import java.io.File

/** One records repository per process, shared by the voice flow and the "הרשומות שלי" screen. */
object Records {
    private const val FILE_NAME = "records.json"

    @Volatile private var instance: JsonRecordRepository? = null

    /** [filesDir] = Context.filesDir (app-private storage, removed with the app). */
    fun repository(filesDir: File): JsonRecordRepository =
        instance ?: synchronized(this) {
            instance ?: JsonRecordRepository(File(filesDir, FILE_NAME)).also { instance = it }
        }
}
