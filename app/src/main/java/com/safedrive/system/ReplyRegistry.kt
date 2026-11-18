package com.safedrive.system

import com.safedrive.contract.SourceApp
import java.util.UUID

/**
 * In-memory map from message id to the notification's reply action. Never persisted.
 * Ids are random UUIDs so the notification key never leaves this class.
 */
class ReplyRegistry<T>(
    private val ttlMillis: Long = 10 * 60 * 1000L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Entry<T>(
        val id: String,
        val notificationKey: String,
        val sender: String,
        val app: SourceApp,
        val isGroup: Boolean,
        val receivedAt: Long,
        val target: T,
    )

    private val entries = LinkedHashMap<String, Entry<T>>()

    @Synchronized
    fun put(notificationKey: String, sender: String, app: SourceApp, isGroup: Boolean, target: T): String {
        purgeExpired()
        // A newer message in the same conversation replaces the older reply target.
        entries.values.removeAll { it.notificationKey == notificationKey }
        val id = UUID.randomUUID().toString()
        entries[id] = Entry(id, notificationKey, sender, app, isGroup, now(), target)
        return id
    }

    @Synchronized
    fun get(id: String): Entry<T>? {
        purgeExpired()
        return entries[id]
    }

    @Synchronized
    fun remove(id: String) {
        entries.remove(id)
    }

    @Synchronized
    fun removeByKey(notificationKey: String) {
        entries.values.removeAll { it.notificationKey == notificationKey }
    }

    @Synchronized
    fun active(): List<Entry<T>> {
        purgeExpired()
        return entries.values.toList()
    }

    private fun purgeExpired() {
        val cutoff = now() - ttlMillis
        entries.values.removeAll { it.receivedAt < cutoff }
    }
}
