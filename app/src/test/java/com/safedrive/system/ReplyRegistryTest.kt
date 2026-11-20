package com.safedrive.system

import com.safedrive.contract.SourceApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReplyRegistryTest {
    private var now = 0L
    private val registry = ReplyRegistry<String>(ttlMillis = 10 * 60 * 1000L, now = { now })

    private fun put(key: String = "k1") = registry.put(key, "Dana", SourceApp.WHATSAPP, false, "target-$key")

    @Test
    fun idIsNotTheNotificationKey() {
        assertNotEquals("k1", put("k1"))
    }

    @Test
    fun expiresAfterTenMinutes() {
        val id = put()
        now = 10 * 60 * 1000L
        assertNotNull(registry.get(id))
        now += 1
        assertNull(registry.get(id))
    }

    @Test
    fun removeAndRemoveByKey() {
        val a = put("a")
        val b = put("b")
        registry.remove(a)
        assertNull(registry.get(a))
        registry.removeByKey("b")
        assertNull(registry.get(b))
    }

    @Test
    fun newerMessageReplacesOlderInSameConversation() {
        val old = registry.put("k1", "Dana", SourceApp.WHATSAPP, false, "target-old")
        val new = registry.put("k1", "Dana", SourceApp.WHATSAPP, false, "target-new")
        // The older message's id still works and uses the conversation's current reply action
        // (phone test 2026-11-20: replying to a queued message failed with "unknown or expired").
        assertEquals("target-new", registry.get(old)?.target)
        assertEquals("target-new", registry.get(new)?.target)
        assertEquals(1, registry.active().size)
    }

    @Test
    fun oldIdExpiresByItsOwnTime() {
        val old = put("k1")
        now = 5 * 60 * 1000L
        val new = put("k1")
        now = 10 * 60 * 1000L + 1
        assertNull(registry.get(old))
        assertNotNull(registry.get(new))
    }

    @Test
    fun removeByKeyDropsAliases() {
        val old = put("k1")
        val new = put("k1")
        registry.removeByKey("k1")
        assertNull(registry.get(old))
        assertNull(registry.get(new))
    }

    @Test
    fun removeAfterSendDropsTheConversation() {
        val old = put("k1")
        val new = put("k1")
        registry.remove(old)
        assertNull(registry.get(new))
    }

    @Test
    fun otherConversationIsNotAffected() {
        val a = put("a")
        val b = put("b")
        assertEquals("target-a", registry.get(a)?.target)
        assertEquals("target-b", registry.get(b)?.target)
        registry.removeByKey("a")
        assertEquals("target-b", registry.get(b)?.target)
    }
}
