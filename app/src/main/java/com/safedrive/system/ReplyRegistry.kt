package com.safedrive.system

import com.safedrive.contract.SourceApp
import java.util.UUID

/**
 * In-memory map from message id to the notification's reply action. Never persisted.
 * Ids are random UUIDs so the notification key never leaves this class.
 *
 * One entry per conversation (notification key): a newer message replaces the reply action, but
 * the ids of older messages in the same conversation stay valid as aliases to it, so the driver can
 * still answer a message read later from the queue. Same key = same chat, so an alias can never
 * reach a different person.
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

    private class IdRef(val notificationKey: String, val receivedAt: Long)

    /** Newest entry per notification key. */
    private val entries = LinkedHashMap<String, Entry<T>>()

    /** Every live id (newest and older ones) → its conversation. */
    private val ids = LinkedHashMap<String, IdRef>()

    @Synchronized
    fun put(notificationKey: String, sender: String, app: SourceApp, isGroup: Boolean, target: T): String {
        purgeExpired()
        val id = UUID.randomUUID().toString()
        val at = now()
        entries[notificationKey] = Entry(id, notificationKey, sender, app, isGroup, at, target)
        ids[id] = IdRef(notificationKey, at)
        return id
    }

    /** The conversation's current reply action for [id], also when [id] is an older message's id. */
    @Synchronized
    fun get(id: String): Entry<T>? {
        purgeExpired()
        val ref = ids[id] ?: return null
        return entries[ref.notificationKey]
    }

    /** When the reply action is no longer valid: drops the conversation's reply action and all its ids. */
    @Synchronized
    fun remove(id: String) {
        val key = ids[id]?.notificationKey ?: return
        removeByKey(key)
    }

    @Synchronized
    fun removeByKey(notificationKey: String) {
        entries.remove(notificationKey)
        ids.values.removeAll { it.notificationKey == notificationKey }
    }

    @Synchronized
    fun active(): List<Entry<T>> {
        purgeExpired()
        return entries.values.toList()
    }

    private fun purgeExpired() {
        val cutoff = now() - ttlMillis
        ids.values.removeAll { it.receivedAt < cutoff }
        entries.values.removeAll { it.receivedAt < cutoff }
    }
}
