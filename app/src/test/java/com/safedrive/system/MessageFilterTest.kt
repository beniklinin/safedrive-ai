package com.safedrive.system

import com.safedrive.contract.SourceApp.SMS
import com.safedrive.contract.SourceApp.TELEGRAM
import com.safedrive.contract.SourceApp.WHATSAPP
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageFilterTest {
    private val default = MessageSettings.DEFAULT

    @Test fun defaultsAcceptPrivateAndGroupFromBothApps() {
        assertTrue(MessageFilter.accept(WHATSAPP, isGroup = false, default))
        assertTrue(MessageFilter.accept(WHATSAPP, isGroup = true, default))
        assertTrue(MessageFilter.accept(SMS, isGroup = false, default))
    }

    @Test fun disabledAppIsDropped() {
        val noSms = default.copy(enabledApps = setOf(WHATSAPP))
        assertFalse(MessageFilter.accept(SMS, isGroup = false, noSms))
        assertTrue(MessageFilter.accept(WHATSAPP, isGroup = false, noSms))
    }

    @Test fun mutedGroupsDropOnlyGroups() {
        val muted = default.copy(muteGroups = true)
        assertFalse(MessageFilter.accept(WHATSAPP, isGroup = true, muted))
        assertTrue(MessageFilter.accept(WHATSAPP, isGroup = false, muted))
    }

    @Test fun unsupportedAppIsDropped() = assertFalse(MessageFilter.accept(TELEGRAM, isGroup = false, default))
}
