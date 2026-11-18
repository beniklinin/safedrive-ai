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
        val old = put("k1")
        val new = put("k1")
        assertNull(registry.get(old))
        assertEquals("target-k1", registry.get(new)?.target)
        assertEquals(1, registry.active().size)
    }
}
